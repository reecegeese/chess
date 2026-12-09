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
    private final Map<Connection, Integer> games = new ConcurrentHashMap<>();

    public void add(Connection connection, int gameID) {
        try {
            games.put(connection, gameID);
        } catch (NullPointerException _) {
        }
    }

    public void remove(Connection connection) {
        games.remove(connection);
    }

    public void broadcastAll(ServerMessage serverMessage, int gameID) {
        broadcastAll(null, serverMessage, gameID);
    }

    public void broadcastAll(Connection excludeConnection, ServerMessage serverMessage, int gameID) {
        //broadcast to all users in the list
        String msg = new Gson().toJson(serverMessage);
        for (Connection connection : games.keySet()) {
            if (connection.equals(excludeConnection)) {
                continue;
            }
            if (!connection.isOpen()) {
                games.remove(connection);
                continue;
            }
            try {
                if (games.get(connection) == gameID) {
                    connection.send(msg);
                }
            } catch (IOException ex) {
                games.remove(connection);
            }
        }
    }

    public void broadcastYou(Connection onlyConnection, ServerMessage serverMessage) {
        //broadcast to only you
        String msg = new Gson().toJson(serverMessage);
        for (Connection connection : games.keySet()) {
            if (!connection.equals(onlyConnection)) {
                continue;
            }
            if (!connection.isOpen()) {
                games.remove(connection);
                continue;
            }
            try {
                connection.send(msg);
            } catch (IOException ex) {
                games.remove(connection);
            }
        }
    }

    public void broadcastError(Connection onlyConnection, ErrorMessage errorMessage) {
        String msg = new Gson().toJson(errorMessage);
        for (Connection connection : games.keySet()) {
            if (!connection.equals(onlyConnection)) {
                continue;
            }
            try {
                connection.send(msg);
            } catch (IOException ex) {
                games.remove(connection);
            }
        }
    }
}