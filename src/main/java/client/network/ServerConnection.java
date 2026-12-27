package client.network;

import shared.protocol.Request;
import shared.protocol.Response;

import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

public class ServerConnection implements AutoCloseable {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 5000;

    private final Socket socket = new Socket();

    private ObjectOutputStream output;
    private ObjectInputStream input;

    // Connect to the server
    public void connect() throws IOException {

        socket.connect(
                new InetSocketAddress(HOST, PORT), 5000
        );

        socket.setSoTimeout(10000);

        output = new ObjectOutputStream(
                socket.getOutputStream()
        );

        output.flush();

        input = new ObjectInputStream(
                socket.getInputStream()
        );

        input.setObjectInputFilter(
                ObjectInputFilter.Config.createFilter(
                        "maxdepth=10;maxarray=1000;"
                        + "maxbytes=1048576;"
                        + "shared.protocol.Response;"
                        + "java.lang.String;"
                        + "!*"
                )
        );

        System.out.println(
                "Connected to server successfully!"
        );
    }

    // Send a request and receive a response
    public synchronized Response sendRequest(
            Request request) throws IOException {

        if (!isConnected()) {
            throw new IOException("Not connected to server");
        }

        if (request == null || request.getAction() == null) {
            throw new IllegalArgumentException(
                    "Request and action are required"
            );
        }

        try {

            output.writeObject(request);
            output.reset();
            output.flush();

            Object received = input.readObject();

            if (received instanceof Response response) {
                return response;
            }

            throw new IOException(
                    "Invalid response from server"
            );

        } catch (ClassNotFoundException e) {

            throw new IOException(
                    "Unknown response type", e
            );
        }
    }

    // Check connection state
    public boolean isConnected() {

        return socket.isConnected()
                && !socket.isClosed()
                && input != null
                && output != null;
    }

    // Close the connection
    @Override
    public void close() throws IOException {

        socket.close();

        System.out.println("Connection closed.");
    }
}