package server.websocket;

import com.google.gson.Gson;
import websocket.messages.LoadGameMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which visitor is on each connection and broadcasts notifications to them.
 * Broadcasting is best effort: a failed connection is dropped and never stops the others.
 */
public class ConnectionManager {
    private final Map<Integer, Map<Connection, String>> games = new ConcurrentHashMap<>();

    public void add(int gameID, Connection connection, String username) {
        games.computeIfAbsent(gameID, id -> new ConcurrentHashMap<>()).put(connection, username);
    }

    public String remove(int gameID, Connection connection) {
        Map<Connection, String> players = games.get(gameID);
        if (players == null) {
            return null;
        }
        String username = players.remove(connection);
        // is this needed???
        if (players.isEmpty()) {
            games.remove(gameID);
        }
        return username;
    }

    public void broadcastAll(int gameID, ServerMessage notification) {
        broadcastAll(gameID, null, notification);
    }

    public void broadcastAll(int gameID, Connection excludeConnection, ServerMessage notification) {
        String msg = new Gson().toJson(notification);
        Map<Connection, String> players = games.get(gameID);
        if (players == null) {
            return;
        }
        for (Connection connection : players.keySet()) {
            if (connection.equals(excludeConnection)) {
                continue;
            }
            if (!connection.isOpen()) {
                players.remove(connection);
                continue;
            }
            try {
                connection.send(msg);
            } catch (IOException ex) {
                players.remove(connection);
            }
        }
    }

    public void broadcastTo(Connection connection, ServerMessage notification) {
        String msg = new Gson().toJson(notification);
        try {
            connection.send(msg);
        } catch (IOException ignored) {
        }
    }
}