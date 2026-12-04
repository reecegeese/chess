package client.websocket;

import chess.*;
import com.google.gson.Gson;
import client.exceptions.*;
import websocket.Action;
import websocket.Notification;

import jakarta.websocket.*;
import websocket.commands.UserGameCommand;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

public class WebSocketFacade extends Endpoint {
    Session session;
    NotificationObserver notificationObserver;

    public WebSocketFacade(String url, NotificationObserver notificationObserver) throws ResponseException {
        try {
            url = url.replace("http", "ws");
            URI socketURI = new URI(url + "/ws");
            this.notificationObserver = notificationObserver;

            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, socketURI);

            // Set incoming message handler
            this.session.addMessageHandler(String.class, message -> {
                Notification notification = new Gson().fromJson(message, Notification.class);
                notificationObserver.notify(notification);
            });
        } catch (DeploymentException | IOException | URISyntaxException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }

    public void enter(String visitorName) throws ResponseException {
        try {
            var action = new Action(Action.Type.ENTER, visitorName);
            this.session.getBasicRemote().sendText(new Gson().toJson(action));
            notificationObserver.notify(new Notification(Notification.Type.ARRIVAL, visitorName + " has joined the game"));
        } catch (IOException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }

    public void exit(String visitorName) throws ResponseException {
        try {
            var action = new Action(Action.Type.EXIT, visitorName);
            this.session.getBasicRemote().sendText(new Gson().toJson(action));
            notificationObserver.notify(new Notification(Notification.Type.DEPARTURE, visitorName + " has left the game"));
        } catch (IOException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }


    public void makeMove(String visitorName, int gameID, String authToken, ChessMove move) throws ResponseException {
        try {
            var command = new UserGameCommand(UserGameCommand.CommandType.MAKE_MOVE, authToken, gameID);
            this.session.getBasicRemote().sendText(new Gson().toJson(command));
            String startCol = numberToLetter(move.getStartPosition().getColumn());
            int startRow = move.getStartPosition().getRow();
            String EndCol = numberToLetter(move.getEndPosition().getColumn());
            int EndRow = move.getEndPosition().getRow();
            String message = String.format("%s has made the move (%s, %s) to (%s, %s)", visitorName, startCol, startRow, EndCol, EndRow);
            notificationObserver.notify(new Notification(Notification.Type.INFO, message));
        } catch (IOException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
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

    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) {
    }
}