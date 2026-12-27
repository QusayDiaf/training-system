package client;

import client.network.ServerConnection;
import shared.protocol.Action;
import shared.protocol.Request;
import shared.protocol.Response;

import java.io.IOException;

public class ClientMain {

    public static void main(String[] args) {

        System.out.println("Starting Java Client...");

        try (ServerConnection connection =
                     new ServerConnection()) {

            connection.connect();

            // Test 1: Get courses
            System.out.println("\n--- TEST 1: GET COURSES ---");

            Request request1 = new Request(
                    Action.GET_COURSES,
                    null,
                    null,
                    null
            );

            Response response1 =
                    connection.sendRequest(request1);

            printResponse(response1);

            // Test 2: Enrollment
            System.out.println("\n--- TEST 2: ENROLL ---");

            Request request2 = new Request(
                    Action.ENROLL,
                    null,
                    null,
                    5L
            );

            Response response2 =
                    connection.sendRequest(request2);

            printResponse(response2);

            // Test 3: Logout
            System.out.println("\n--- TEST 3: LOGOUT ---");

            Request request3 = new Request(
                    Action.LOGOUT,
                    null,
                    null,
                    null
            );

            Response response3 =
                    connection.sendRequest(request3);

            printResponse(response3);

        } catch (IOException e) {

            System.err.println("Connection error: "
                    + e.getMessage());
        }
    }

    // Display server response
    private static void printResponse(Response response) {

        System.out.println("Success: "
                + response.isSuccess());

        System.out.println("Message: "
                + response.getMessage());

        System.out.println("Error Code: "
                + response.getErrorCode());

        System.out.println("Data: "
                + response.getData());
    }
}