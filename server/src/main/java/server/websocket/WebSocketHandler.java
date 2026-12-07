package server.websocket;

import chess.ChessGame;
import com.google.gson.Gson;
import com.google.gson.*;
import io.javalin.websocket.*;
import websocket.commands.*;
import websocket.messages.*;
import model.*;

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
        if (command.getTeamColor() == null) {
            message = command.getVisitorName() + " is watching the game";
        } else {
            message = String.format("%s has joined the game as %s", command.getVisitorName(), command.getTeamColor());
        }
        ChessGame game = getGameData(command.getGameID()).game();
        String jsonString = gson.toJson(game);
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, message, jsonString);
        connections.broadcastAll(null, serverMessage);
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

    private void move(Connection connection, MoveCommand command) {
        String message;
        message = String.format("%s has made the move (%s, %s) to (%s, %s)", command.getTeamColor(),
                command.getParams()[0], command.getParams()[1], command.getParams()[2], command.getParams()[3]);
        ChessGame game = getGameData(command.getGameID()).game();
        String jsonString = gson.toJson(game);
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, message, jsonString);
        connections.broadcastAll(connection, serverMessage);
    }
}