package server.network;

import shared.protocol.Action;
import shared.protocol.Request;
import shared.protocol.Response;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;

public class ClientHandler implements Runnable {

    private final Socket clientSocket;

    public ClientHandler(Socket clientSocket) {
        this.clientSocket = clientSocket;
    }

    @Override
    public void run() {

        String clientAddress =
                clientSocket.getRemoteSocketAddress().toString();

        System.out.println("Client connected: "
                + clientAddress);

        System.out.println("Thread: "
                + Thread.currentThread().getName());

        try (Socket socket = clientSocket;
             ObjectOutputStream output =
                     new ObjectOutputStream(
                             socket.getOutputStream())) {

            output.flush();

            try (ObjectInputStream input =
                         new ObjectInputStream(
                                 socket.getInputStream())) {

                input.setObjectInputFilter(
                        ObjectInputFilter.Config.createFilter(
                                "maxdepth=10;maxarray=1000;"
                                + "maxbytes=1048576;"
                                + "shared.protocol.Request;"
                                + "shared.protocol.Action;"
                                + "java.lang.Enum;"
                                + "java.lang.Long;"
                                + "java.lang.Number;"
                                + "java.lang.String;"
                                + "!*"
                        )
                );

                while (true) {

                    Object object = input.readObject();

                    if (!(object instanceof Request request)) {
                        break;
                    }

                    System.out.println("Received action: "
                            + request.getAction());

                    Response response = handleRequest(request);

                    output.writeObject(response);
                    output.reset();
                    output.flush();

                    if (request.getAction() == Action.LOGOUT) {
                        break;
                    }
                }
            }

        } catch (EOFException e) {

            System.out.println("Client closed connection.");

        } catch (IOException | ClassNotFoundException e) {

            System.err.println("Client error: "
                    + e.getMessage());

        } finally {

            System.out.println("Client disconnected: "
                    + clientAddress);
        }
    }

    private Response handleRequest(Request request) {

        if (request.getAction() == null) {

            return Response.failure(
                    "INVALID_REQUEST",
                    "Action is required"
            );
        }

        return switch (request.getAction()) {

            case GET_COURSES -> Response.success(
                    "Test request received successfully",
                    "GET_COURSES"
            );

            case LOGOUT -> Response.success(
                    "Connection closing",
                    null
            );

            default -> Response.failure(
                    "NOT_IMPLEMENTED",
                    "Action not implemented yet"
            );
        };
    }
}