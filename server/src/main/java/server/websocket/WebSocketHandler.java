package server.websocket;

import com.google.gson.Gson;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsCloseHandler;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsConnectHandler;
import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsMessageHandler;
import websocket.commands.UserGameCommand;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;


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
        UserGameCommand command = new Gson().fromJson(ctx.message(), UserGameCommand.class);
        var connection = new SessionConnection(ctx.session);
        switch (command.getCommandType()) {
            case CONNECT -> connect(command.getGameID(), command.getAuthToken(), connection);
//            case MAKE_MOVE -> makeMove(connection);
            case LEAVE -> leave(connection, command.getGameID());
//            case RESIGN -> resign();
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
//        leave(new SessionConnection(ctx.session));
    }

    private void connect(int gameID, String username, Connection connection) {
        connections.add(gameID, connection, username);
        var message = String.format("%s is in the shop", username);
        var notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
        connections.broadcastAll(gameID, connection, notification);
    }

    /**
     * Used by both an explicit EXIT and a dropped socket. The name comes from the
     * recorded ENTER rather than the client, and nothing is announced for a
     * connection that never entered or has already left.
     */
    private void leave(Connection connection, int gameID) {
        String username = connections.remove(gameID, connection);
        if (username != null) {
            var message = String.format("left the shop");
            var notification = new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, message);
            connections.broadcastAll(gameID, notification);
        }
    }

//    @Override
//    public void petRescued(Pet pet) {
//        makeNoise(String.format("%s was rescued and says %s", pet.name(), pet.sound()));
//    }
//
//    @Override
//    public void petAdopted(Pet pet) {
//        makeNoise(String.format("%s was adopted and says %s", pet.name(), pet.sound()));
//    }

//    private void makeNoise(String message) {
//        connections.broadcastAll(new Notification(Notification.Type.NOISE, message));
//    }
}