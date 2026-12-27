package client.network;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ServerConnection implements AutoCloseable {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 5000;

    private final Socket socket = new Socket();

    private BufferedReader input;
    private BufferedWriter output;

    // Connect to the server
    public void connect() throws IOException {

        socket.connect(
                new InetSocketAddress(HOST, PORT), 5000
        );

        socket.setSoTimeout(10000);

        input = new BufferedReader(
                new InputStreamReader(
                        socket.getInputStream(),
                        StandardCharsets.UTF_8
                )
        );

        output = new BufferedWriter(
                new OutputStreamWriter(
                        socket.getOutputStream(),
                        StandardCharsets.UTF_8
                )
        );

        System.out.println("Connected to server successfully!");
    }

    // Send a message and receive a response
    public String sendMessage(String message)
            throws IOException {

        if (!isConnected()) {
            throw new IOException("Not connected to server");
        }

        output.write(message);
        output.newLine();
        output.flush();

        String response = input.readLine();

        if (response == null) {
            throw new IOException("Server closed the connection");
        }

        return response;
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