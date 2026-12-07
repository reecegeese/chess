package client.websocket;

import websocket.messages.*;

public interface NotificationObserver {
    void notify(ServerMessage serverMessage);
}