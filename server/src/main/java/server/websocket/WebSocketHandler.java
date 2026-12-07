package server.websocket;

import com.google.gson.Gson;
import com.google.gson.*;
import io.javalin.websocket.*;
import websocket.commands.*;
import websocket.messages.*;
import model.*;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final ConnectionManager connections;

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
        UserGameCommand command = new Gson().fromJson(ctx.message(), UserGameCommand.class);
        switch (command.getCommandType()) {
            case CONNECT -> connect(connection, new Gson().fromJson(ctx.message(), ConnectCommand.class));
            case MAKE_MOVE -> move(connection, new Gson().fromJson(ctx.message(), MoveCommand.class));
            case LEAVE -> leave(connection, new Gson().fromJson(ctx.message(), LeaveCommand.class));
            case RESIGN -> leave(connection, new Gson().fromJson(ctx.message(), LeaveCommand.class));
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
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, message, command.getGameID());
        connections.broadcastAll(connection, serverMessage);
    }

    private void leave(Connection connection, LeaveCommand command) {
        connections.remove(connection);
        String message;
        message = command.getVisitorName() + " left the game";
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, message, command.getGameID());
        connections.broadcastAll(connection, serverMessage);
    }

    private void move(Connection connection, MoveCommand command) {
        String message;
        message = String.format("%s has made the move (%s, %s) to (%s, %s)", command.getTeamColor(),
                command.getParams()[0], command.getParams()[1], command.getParams()[2], command.getParams()[3]);
        var serverMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, message, command.getGameID());
        connections.broadcastAll(connection, serverMessage);
    }
}