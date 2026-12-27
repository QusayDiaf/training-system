package server.network;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

public class Server {

    private static final int PORT = 5000;

    public static void main(String[] args) {

        int clientNumber = 0;

        try (ServerSocket serverSocket = new ServerSocket(
                PORT, 50, InetAddress.getByName("127.0.0.1"))) {

            System.out.println("Server started on port " + PORT);
            System.out.println("Waiting for clients...");

            while (true) {

                Socket clientSocket = serverSocket.accept();

                clientNumber++;

                ClientHandler handler =
                        new ClientHandler(clientSocket);

                Thread thread = Thread.ofVirtual()
                        .name("Client-" + clientNumber)
                        .unstarted(handler);

                thread.start();

                System.out.println("Waiting for new clients...");
            }

        } catch (IOException e) {

            System.err.println("Server error: "
                    + e.getMessage());
        }
    }
}