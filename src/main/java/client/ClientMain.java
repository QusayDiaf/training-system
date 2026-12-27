package client;

import client.network.ServerConnection;
import java.io.IOException;

public class ClientMain {

    public static void main(String[] args) {

        System.out.println("Starting client...");

        try (ServerConnection connection =
                     new ServerConnection()) {

            connection.connect();

            System.out.println("Sending: PING");

            String response =
                    connection.sendMessage("PING");

            System.out.println("Server response: "
                    + response);

            System.out.println("Sending: EXIT");

            String exitResponse =
                    connection.sendMessage("EXIT");

            System.out.println("Server response: "
                    + exitResponse);

        } catch (IOException e) {

            System.err.println("Connection error: "
                    + e.getMessage());
        }
    }
}