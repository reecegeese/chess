package server.websocket;

import chess.*;
import com.google.gson.*;
import io.javalin.websocket.*;
import websocket.commands.*;
import websocket.messages.*;
import model.*;

import java.util.Objects;

import static chess.ChessGame.TeamColor.*;
import static dataaccess.sql.SQLAuthDataAccess.*;
import static dataaccess.sql.SQLGameDataAccess.*;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final ConnectionManager connections;
    private final Gson gson = new Gson();

    public WebSocketHandler(ConnectionManager connections) {
        this.connections = connections;
    }

    @Override
    public void handleConnect(WsConnectContext ctx) {
        System.out.println("Websocket connected");
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        var connection = new SessionConnection(ctx.session);
        UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
        switch (command.getCommandType()) {
            case CONNECT -> connect(connection, gson.fromJson(ctx.message(), ConnectCommand.class));
            case MAKE_MOVE -> move(connection, gson.fromJson(ctx.message(), MoveCommand.class));
            case LEAVE -> leave(connection, gson.fromJson(ctx.message(), LeaveCommand.class));
            case RESIGN -> resign(connection, gson.fromJson(ctx.message(), ResignCommand.class));
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
        leave(new SessionConnection(ctx.session), new LeaveCommand("", "", 1));
    }

    private void connect(Connection connection, ConnectCommand command) {
        connections.add(connection, command.getGameID());
        if (!assertAuthExists(command.getAuthToken())) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Invalid auth token");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        ChessGame game;
        String message;
        if (command.getTeamColor() == WATCH) {
            message = command.getVisitorName() + " is watching the game";
        } else {
            message = String.format("%s has joined the game as %s", command.getVisitorName(), command.getTeamColor());
        }
        try {
            game = getGameData(command.getGameID()).game();
        } catch (NullPointerException er) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Invalid game ID");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        String jsonString = gson.toJson(game);
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        var localMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, null, jsonString);
        connections.broadcastYou(connection, localMessage);
        connections.broadcastAll(connection, serverMessage, command.getGameID());
    }

    private void leave(Connection connection, LeaveCommand command) {
        connections.remove(connection);
        String visitorName = command.getVisitorName();
        int gameID = command.getGameID();
        GameData gameData = getGameData(command.getGameID());
        try {
            String username = getAuthData(command.getAuthToken()).username();
            if (Objects.equals(username, gameData.whiteUsername())) {
                deleteUser(gameData.whiteUsername(), gameID);
            } else if (Objects.equals(username, gameData.blackUsername())) {
                deleteUser(gameData.blackUsername(), gameID);
            }
        } catch (NullPointerException er) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Cannot leave because user or game does not exist");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        String message = visitorName + " left the game";
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        connections.broadcastAll(connection, serverMessage, command.getGameID());
    }

    private void resign(Connection connection, ResignCommand command) {
        String visitorName = command.getVisitorName();
        GameData gameData = getGameData(command.getGameID());
        String username = getAuthData(command.getAuthToken()).username();
        try {
            if (!Objects.equals(username, gameData.whiteUsername())
                    && !Objects.equals(username, gameData.blackUsername())) {
                var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Cannot move opponent pieces");
                connections.broadcastError(connection, serverMessage);
                return;
            }
        } catch (NullPointerException er) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Cannot move opponent pieces");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        String message = visitorName + " has resigned, " + gameData.game().getTeamTurn() + " has won";
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        connections.broadcastAll(serverMessage, command.getGameID());
        deleteGameByID(command.getGameID());
    }

    private void move(Connection connection, MoveCommand command) {
        if (!assertAuthExists(command.getAuthToken())) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Invalid auth token");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        String message;
        GameData gameData = getGameData(command.getGameID());
        ChessGame game;
        try {
            game = gameData.game();
        } catch (NullPointerException er) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: This game has ended or does not exist");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        ChessMove move = command.getMove();
        String username = getAuthData(command.getAuthToken()).username();
        if (game.getTeamTurn() == WHITE && !Objects.equals(username, gameData.whiteUsername())) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Cannot move opponent pieces");
            connections.broadcastError(connection, serverMessage);
            return;
        } else if (game.getTeamTurn() == BLACK && !Objects.equals(username, gameData.blackUsername())) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Cannot move opponent pieces");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        if (Objects.equals(username, gameData.whiteUsername()) && game.isInCheckmate(WHITE)) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Cannot move because of checkmate");
            connections.broadcastError(connection, serverMessage);
            deleteGameByID(command.getGameID());
            return;
        } else if (Objects.equals(username, gameData.blackUsername()) && game.isInCheckmate(BLACK)){
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Cannot move because of checkmate");
            connections.broadcastError(connection, serverMessage);
            deleteGameByID(command.getGameID());
            return;
        }
        try {
            game.makeMove(move);
        } catch (InvalidMoveException er) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Invalid move");
            connections.broadcastError(connection, serverMessage);
            return;
        }
        String startCol = numberToLetter(move.getStartPosition().getColumn());
        String endCol = numberToLetter(move.getEndPosition().getColumn());
        message = String.format("%s has made the move (%s, %s) to (%s, %s)", command.getTeamColor(),
                startCol, move.getStartPosition().getRow(),
                endCol, move.getEndPosition().getRow());
        String jsonString = gson.toJson(game);
        updateGameData(game, command.getGameID());
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        var gameMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, null, jsonString);
        connections.broadcastAll(connection, serverMessage, command.getGameID());
        connections.broadcastAll(gameMessage, command.getGameID());
        if (game.isInCheck(game.getTeamTurn())) {
            if (command.getTeamColor() == WHITE) {
                message = "Check! " + gameData.blackUsername() + " is in check!";
            } else {
                message = "Check! " + gameData.whiteUsername() + " is in check!";
            }
            var checkmateMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
            connections.broadcastAll(checkmateMessage, command.getGameID());
        } else if (game.isInCheckmate(game.getTeamTurn())) {
            message = "Checkmate! " + username + " has won!";
            var checkmateMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
            connections.broadcastAll(checkmateMessage, command.getGameID());
        }
    }

    public boolean assertAuthExists(String authToken) {
        AuthData authData = getAuthData(authToken);
        return authData != null;
    }

    public String numberToLetter(int number) {
        return switch (number) {
            case 1 -> "a";
            case 2 -> "b";
            case 3 -> "c";
            case 4 -> "d";
            case 5 -> "e";
            case 6 -> "f";
            case 7 -> "g";
            default -> "h";
        };
    }
}