package client;

public class ClientMain {
    static void main(String[] args) {
        String serverUrl = "http://localhost:8080";
        if (args.length == 1) {
            serverUrl = args[0];
        }
        try {
            new ChessClient(serverUrl).run();
        } catch (Throwable ex) {
            System.out.printf("Unable to start server: %s%n", ex.getMessage());
        }
    }
}

//make chess print checkerboard
//Do not show game ID
//List game shows white and black player names
//Can create games of the same name
