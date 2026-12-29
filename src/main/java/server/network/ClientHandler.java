package server.network;

import shared.protocol.*;
import java.io.*;
import java.net.*;
import java.util.logging.Logger;

/** The server hands ownership of a socket to exactly one handler. */
public final class ClientHandler implements Runnable {
    private static final Logger LOG = Logger.getLogger("training.network");
    private final Socket socket;
    private final Services services;

    public ClientHandler(Socket socket, Services services) {
        this.socket = socket;
        this.services = services;
    }

    @Override public void run() {
        String connection = Thread.currentThread().getName();
        LOG.info(connection + " connected");
        try (socket; var handler = new RequestHandler(services)) {
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(30 * 60 * 1000);
            var in = new BufferedInputStream(socket.getInputStream());
            var out = new BufferedOutputStream(socket.getOutputStream());
            while (true) {
                Request request = Wire.read(in, Request.class);
                String action = connection + " action=" + request.action();
                Response response;
                try {
                    response = handler.handle(request);
                } catch (RuntimeException unexpected) {
                    LOG.severe(action + " exception=" + unexpected.getClass().getSimpleName());
                    response = Response.failure("SERVER_ERROR", "تعذرت العملية على الخادم.");
                }
                if (response.isSuccess()) LOG.info(action + " OK");
                else if ("DATABASE_ERROR".equals(response.getErrorCode())) LOG.severe(action + " DATABASE_ERROR");
                else LOG.warning(action + " " + response.getErrorCode());
                Wire.write(out, response);
                if (request.action() == Action.LOGOUT) break;
            }
        } catch (EOFException | SocketTimeoutException end) {
            LOG.info(connection + " " + end.getClass().getSimpleName());
        } catch (SocketException end) {
            LOG.info(connection + " connection closed");
        } catch (IOException | RuntimeException failure) {
            LOG.warning(connection + " " + failure.getClass().getSimpleName());
        } finally {
            LOG.info(connection + " disconnected");
        }
    }
}
