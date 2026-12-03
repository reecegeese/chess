package server.websocket;

import com.google.gson.Gson;
import io.javalin.websocket.*;
import websocket.*;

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
        Action action = new Gson().fromJson(ctx.message(), Action.class);
        var connection = new SessionConnection(ctx.session);
        switch (action.type()) {
            case ENTER -> enter(action.visitorName(), connection);
            case EXIT -> leave(connection);
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
        leave(new SessionConnection(ctx.session));
    }

    private void enter(String visitorName, Connection connection) {
        connections.add(connection, visitorName);
        var message = String.format("%s joined the game", visitorName);
        var notification = new Notification(Notification.Type.ARRIVAL, message);
        connections.broadcastAll(connection, notification);
    }

    private void leave(Connection connection) {
        String visitorName = connections.remove(connection);
        if (visitorName != null) {
            var message = String.format("%s left the game", visitorName);
            var notification = new Notification(Notification.Type.DEPARTURE, message);
            connections.broadcastAll(notification);
        }
    }
/*
    @Override
    public void petRescued(Pet pet) {
        makeNoise(String.format("%s was rescued and says %s", pet.name(), pet.sound()));
    }
*/
    private void makeNoise(String message) {
        connections.broadcastAll(new Notification(Notification.Type.NOISE, message));
    }
}