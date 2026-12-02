package server.websocket;

import io.javalin.Javalin;

public class ServerConnection {
    public static void main(String[] args) {
        Javalin.create()
                .get("/echo/{msg}", ctx -> ctx.result("HTTP response: " + ctx.pathParam("msg")))
                .ws("/ws", ws -> {
                    ws.onConnect(ctx -> {
                        ctx.enableAutomaticPings();
                        System.out.println("WebSocket connected");
                    });
                    ws.onMessage(ctx -> ctx.send("WebSocket response: " + ctx.message()));
                    ws.onClose(ctx -> System.out.println("WebSocket closed"));
                })
                .start(8080);
    }
}