package server.websocket;

import chess.*;
import com.google.gson.*;
import io.javalin.websocket.*;
import websocket.commands.*;
import websocket.messages.*;
import model.*;

import java.io.IOException;

import static chess.ChessPiece.PieceType.*;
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
    public void handleMessage(WsMessageContext ctx) throws InvalidMoveException, IOException {
        var connection = new SessionConnection(ctx.session);
        UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
        switch (command.getCommandType()) {
            case CONNECT -> connect(connection, gson.fromJson(ctx.message(), ConnectCommand.class));
            case MAKE_MOVE -> move(connection, gson.fromJson(ctx.message(), MoveCommand.class));
            case LEAVE -> leave(connection, gson.fromJson(ctx.message(), LeaveCommand.class));
            case RESIGN -> leave(connection, gson.fromJson(ctx.message(), LeaveCommand.class));
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
        leave(new SessionConnection(ctx.session), new LeaveCommand("", "", 1));
    }

    private void connect(Connection connection, ConnectCommand command) {
        connections.add(connection, command.getVisitorName());
        String message;
        ChessGame game;
        if (command.getTeamColor() == null) {
            message = command.getVisitorName() + " is watching the game";
        } else {
            message = String.format("%s has joined the game as %s", command.getVisitorName(), command.getTeamColor());
        }
        if (!assertAuthExists(command.getAuthToken())) {
            var serverMessage = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Invalid auth token");
            connections.broadcastError(connection, serverMessage);
            return;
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
        connections.broadcastAll(connection, serverMessage);
    }

    private void leave(Connection connection, LeaveCommand command) {
        connections.remove(connection);
        String visitorName = command.getVisitorName();
        int gameID = command.getGameID();
        deleteUser(visitorName, gameID);
        String message;
        message = visitorName + " left the game";
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        connections.broadcastAll(connection, serverMessage);
    }

    private void move(Connection connection, MoveCommand command) throws InvalidMoveException, IOException {
        String message;
        ChessMove move;
        String[] params = command.getParams();
        int startRow = letterToNumber(params[0]);
        int endRow = letterToNumber(params[2]);
        ChessPosition startPos = new ChessPosition(Integer.parseInt(params[1]), startRow);
        ChessPosition endPos = new ChessPosition(Integer.parseInt(params[3]), endRow);
        ChessGame game = getGameData(command.getGameID()).game();
        if (params.length >= 5) {
            move = new ChessMove(startPos, endPos, promotePiece(params[5]));
        } else {
            move = new ChessMove(startPos, endPos, null);
        }
        try {
            game.makeMove(move);
        } catch (InvalidMoveException er) {
            var invalidMoveError = new ServerMessage(ServerMessage.ServerMessageType.ERROR, "Error: Invalid move");
            connections.broadcastYou(connection, invalidMoveError);
            return;
        }
        message = String.format("%s has made the move (%s, %s) to (%s, %s)", command.getTeamColor(),
                params[0], params[1], params[2], params[3]);
        String jsonString = gson.toJson(game);
        updateGameData(game, command.getGameID());
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message, jsonString);
        var gameMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, null, jsonString);
        connections.broadcastAll(connection, serverMessage);
        connections.broadcastAll(gameMessage);
    }

    public int letterToNumber(String letter) {
        return switch (letter) {
            case "a" -> 1;
            case "b" -> 2;
            case "c" -> 3;
            case "d" -> 4;
            case "e" -> 5;
            case "f" -> 6;
            case "g" -> 7;
            default -> 8;
        };
    }

    public ChessPiece.PieceType promotePiece(String piece) {
        return switch (piece.toLowerCase()) {
            case "rook" -> ROOK;
            case "knight" -> KNIGHT;
            case "bishop" -> BISHOP;
            default -> QUEEN;
        };
    }

    public boolean assertAuthExists(String authToken) {
        AuthData authData = getAuthData(authToken);
        if (authData != null) {
            return true;
        }
        return false;
    }
}