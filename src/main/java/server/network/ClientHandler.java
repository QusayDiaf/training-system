package server.network;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ClientHandler implements Runnable {

    private final Socket clientSocket;

    // Constructor
    public ClientHandler(Socket clientSocket) {
        this.clientSocket = clientSocket;
    }

    @Override
    public void run() {

        String clientAddress =
                clientSocket.getRemoteSocketAddress().toString();

        try (Socket socket = clientSocket;

             BufferedReader input = new BufferedReader(
                     new InputStreamReader(
                             socket.getInputStream(),
                             StandardCharsets.UTF_8));

             PrintWriter output = new PrintWriter(
                     socket.getOutputStream(),
                     true,
                     StandardCharsets.UTF_8)) {

            System.out.println("Client connected: "
                    + clientAddress);

            System.out.println("Thread: "
                    + Thread.currentThread().getName());

            String message;

            while ((message = input.readLine()) != null) {

                if (message.equalsIgnoreCase("PING")) {

                    output.println("PONG");

                } else if (message.equalsIgnoreCase("EXIT")) {

                    output.println("Goodbye");
                    break;

                } else {

                    output.println("Unknown command");
                }
            }

        } catch (IOException e) {

            System.err.println("Client error: "
                    + e.getMessage());

        } finally {

            System.out.println("Client disconnected: "
                    + clientAddress);
        }
    }
}