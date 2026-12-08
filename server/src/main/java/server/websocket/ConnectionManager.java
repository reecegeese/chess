package server.websocket;

import com.google.gson.Gson;
import websocket.messages.*;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which visitor is on each connection and broadcasts notifications to them.
 * Broadcasting is best effort: a failed connection is dropped and never stops the others.
 */
public class ConnectionManager {
    //Map of all users in a connection
    private final Map<Connection, String> visitors = new ConcurrentHashMap<>();

    public void add(Connection connection, String visitorName) {
        try {
            visitors.put(connection, visitorName);
        } catch (NullPointerException ex) {
            visitors.put(connection, "");
        }
    }

    public void remove(Connection connection) {
        visitors.remove(connection);
    }

    public void broadcastAll(ServerMessage serverMessage) {
        broadcastAll(null, serverMessage);
    }

    public void broadcastAll(Connection excludeConnection, ServerMessage serverMessage) {
        //broadcast to all users in the list
        String msg = new Gson().toJson(serverMessage);
        for (Connection connection : visitors.keySet()) {
            if (connection.equals(excludeConnection)) {
                continue;
            }
            if (!connection.isOpen()) {
                visitors.remove(connection);
                continue;
            }
            try {
                connection.send(msg);
            } catch (IOException ex) {
                visitors.remove(connection);
            }
        }
    }

    public void broadcastYou(Connection onlyConnection, ServerMessage serverMessage) {
        //broadcast to only you
        String msg = new Gson().toJson(serverMessage);
        for (Connection connection : visitors.keySet()) {
            if (!connection.equals(onlyConnection)) {
                continue;
            }
            if (!connection.isOpen()) {
                visitors.remove(connection);
                continue;
            }
            try {
                connection.send(msg);
            } catch (IOException ex) {
                visitors.remove(connection);
            }
        }
    }

    public void broadcastError(Connection onlyConnection, ErrorMessage errorMessage) {
        String msg = new Gson().toJson(errorMessage);
        for (Connection connection : visitors.keySet()) {
            if (!connection.equals(onlyConnection)) {
                continue;
            }
            try {
                connection.send(msg);
            } catch (IOException ex) {
                visitors.remove(connection);
            }
        }
    }
}