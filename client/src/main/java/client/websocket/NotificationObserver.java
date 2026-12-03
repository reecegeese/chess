package client.websocket;

import websocket.Notification;

public interface NotificationObserver {
    void notify(Notification notification);
}