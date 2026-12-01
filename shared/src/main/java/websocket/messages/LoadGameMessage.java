package websocket.messages;

public class LoadGameMessage extends ServerMessage {

    int gameID;

    public LoadGameMessage(ServerMessageType type, int gameID) {
        super(type);
        this.gameID = gameID;
    }
}
