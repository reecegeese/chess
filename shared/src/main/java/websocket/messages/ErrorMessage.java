package websocket.messages;

public class ErrorMessage {
    ServerMessage.ServerMessageType serverMessageType;
    String errorMessage;

    public ErrorMessage(ServerMessage.ServerMessageType serverMessageType, String errorMessage) {
        this.serverMessageType = serverMessageType;
        this.errorMessage = errorMessage;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
