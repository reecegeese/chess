package server.websocket;

import jakarta.websocket.*;
import java.net.URI;
import java.util.Scanner;

public class ClientConnection extends Endpoint {

    static void main() throws Exception {
        var ws = new ClientConnection();
        Scanner scanner = new Scanner(System.in);
        while (true) { ws.send(scanner.nextLine());  }
    }

    public Session session;
    public ClientConnection() throws Exception {
        URI uri = new URI("ws://localhost:8080/ws");
        WebSocketContainer container = ContainerProvider.getWebSocketContainer();
        this.session = container.connectToServer(this, uri);
    }

    public void send(String msg) throws Exception {
        this.session.getBasicRemote().sendText(msg);
    }

    public void onOpen(Session session, EndpointConfig endpointConfig) { }
}