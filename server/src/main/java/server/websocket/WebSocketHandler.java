package server.websocket;

import chess.ChessGame;
import chess.ChessMove;
import com.google.gson.Gson;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsCloseHandler;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsConnectHandler;
import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsMessageHandler;
import model.GameData;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;


public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final ConnectionManager connections;
    private final DataAccess dataAccess;

    public WebSocketHandler(ConnectionManager connections, DataAccess dataAccess) {
        this.connections = connections;
        this.dataAccess = dataAccess;
    }

    @Override
    public void handleConnect(WsConnectContext ctx) {
        System.out.println("Websocket connected");
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        UserGameCommand command = new Gson().fromJson(ctx.message(), UserGameCommand.class);
        var connection = new SessionConnection(ctx.session);

        String username;
        int gameID = command.getGameID();
        GameData gameData;
        try {
            username = dataAccess.getAuth(command.getAuthToken()).getUsername();
            gameData = dataAccess.getGame(gameID);
            if (dataAccess.getGame(gameID) == null) {
                throw new DataAccessException("Error: Invalid Game");
            }
        } catch (Exception e) {
            errorMessage(connection, e.getMessage());
            return;
        }

        switch (command.getCommandType()) {
            case CONNECT -> connect(gameID, username, gameData, connection);
            case MAKE_MOVE -> {
                MakeMoveCommand moveCommand = new Gson().fromJson(ctx.message(), MakeMoveCommand.class);
                makeMove(gameData, username, moveCommand.getMove(), connection);
            }
            case LEAVE -> leave(connection, gameData, username);
            case RESIGN -> resign(gameData, username, connection);
        }
    }

    private void resign(GameData gameData, String username, Connection connection) {
        ChessGame game = gameData.getGame();
        if (game.isGameOver()) {
            errorMessage(connection, "Error: game is over");
            return;
        }

        if (!username.equals(gameData.getWhiteUsername()) &&
                !username.equals(gameData.getBlackUsername())) {
            errorMessage(connection, "Error: observers can't resign");
            return;
        }

        try {
            game.setGameOver();
            dataAccess.updateGame(gameData);
        } catch (Exception e) {
            errorMessage(connection, e.getMessage());
        }

        var notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, "Resigned");
        connections.broadcastAll(gameData.getGameID(), notification);
    }

    private void makeMove(GameData gameData, String username, ChessMove move, Connection connection) {
        ChessGame game = gameData.getGame();
        var validMoves = game.validMoves(move.getStartPosition());
        if (!validMoves.contains(move)) {
            errorMessage(connection, "Error: Invalid Move");
            return;
        }

        // Check game is still available
        if (game.isGameOver()) {
            errorMessage(connection, "Error: game is over");
            return;
        }

        // Team Color
        ChessGame.TeamColor color;
        if (username.equals(gameData.getWhiteUsername())) {
            color = ChessGame.TeamColor.WHITE;
        } else if (username.equals(gameData.getBlackUsername())) {
            color = ChessGame.TeamColor.BLACK;
        } else {
            errorMessage(connection, "Error: observers can't move");
            return;
        }

        if (color != game.getTeamTurn()) {
            errorMessage(connection, "Error: not your turn");
            return;
        }
        if (game.getBoard().getPiece(move.getStartPosition()).getTeamColor() != color) {
            errorMessage(connection, "Error: not your piece");
            return;
        }

        try {
            game.makeMove(move);
        } catch (Exception e) {
            errorMessage(connection, e.getMessage());
            return;
        }

        var message = String.format("\n%s moved %s to %s", username, move.getStartPosition().toString(), move.getEndPosition().toString());
        var notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        var gameMessage = new LoadGameMessage(ServerMessage.ServerMessageType.LOAD_GAME, game.toFEN());
        connections.broadcastAll(gameData.getGameID(), gameMessage);
        connections.broadcastAll(gameData.getGameID(), connection, notification);

        if (game.isInCheckmate(game.getTeamTurn())) {
            game.setGameOver();
            notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, username + "is in Checkmate");
            connections.broadcastAll(gameData.getGameID(), notification);
        } else if (game.isInCheck(game.getTeamTurn())) {
            notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, username + "is in Check");
            connections.broadcastAll(gameData.getGameID(), notification);
        }

        if (game.isInStalemate(game.getTeamTurn())) {
            game.setGameOver();
            notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, username + "is in Stalemate");
            connections.broadcastAll(gameData.getGameID(), notification);
        }

        // Update game
        try {
            dataAccess.updateGame(gameData);
        } catch (Exception e) {
            errorMessage(connection, e.getMessage());
        }
    }

    private void errorMessage(Connection connection, String msg) {
        var errorMsg = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, msg);
        connections.broadcastTo(connection, errorMsg);
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
//        leave(new SessionConnection(ctx.session));
    }

    private void connect(int gameID, String username, GameData gameData, Connection connection) {
        connections.add(gameID, connection, username);
        String message;

        if (username.equals(gameData.getWhiteUsername())) {
            message = String.format("\n%s joined as White", username);
        } else if (username.equals(gameData.getBlackUsername())) {
            message = String.format("\n%s joined as Black", username);
        } else {
            message = String.format("\n%s is observing", username);
        }

        var notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        var gameMessage = new LoadGameMessage(ServerMessage.ServerMessageType.LOAD_GAME, gameData.getGame().toFEN());
        connections.broadcastAll(gameID, connection, notification);
        connections.broadcastTo(connection, gameMessage);
    }

    /**
     * Used by both an explicit EXIT and a dropped socket. The name comes from the
     * recorded ENTER rather than the client, and nothing is announced for a
     * connection that never entered or has already left.
     */
    private void leave(Connection connection, GameData gameData, String username) {
        if (username.equals(gameData.getWhiteUsername())) {
            gameData.setWhiteUsername(null);
        } else if (username.equals(gameData.getBlackUsername())) {
            gameData.setBlackUsername(null);
        }
        connections.remove(gameData.getGameID(), connection);

        try {
            dataAccess.updateGame(gameData);
        } catch (Exception e) {
            errorMessage(connection, e.getMessage());
        }

        var message = String.format("\n%s left the game", username);
        var notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        connections.broadcastAll(gameData.getGameID(), notification);
    }
}