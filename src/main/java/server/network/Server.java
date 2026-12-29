package server.network;

import server.database.DatabaseConnection;
import java.io.IOException;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.logging.*;

public final class Server {
    private static final Logger LOG = Logger.getLogger("training.network");

    public static void main(String[] args) throws IOException {
        configureLogging(Path.of(System.getProperty("user.home"), "training-system-logs"));
        try {
            start(new DatabaseConnection());
        } catch (IOException | RuntimeException error) {
            LOG.severe("Startup failed: " + error.getClass().getSimpleName()
                    + ". Check TRAINING_DB_* settings, schema and port.");
            throw error;
        }
    }

    public static void configureLogging(Path directory) throws IOException {
        Files.createDirectories(directory);
        var file = new FileHandler(directory.resolve("server-%g.log").toString(), 1_048_576, 4, true);
        file.setEncoding("UTF-8");
        file.setFormatter(new SimpleFormatter());
        LOG.setUseParentHandlers(false);
        LOG.addHandler(new ConsoleHandler());
        LOG.addHandler(file);
    }

    public static void start(DatabaseConnection db) throws IOException {
        var services = Services.start(db);
        try (var listener = new ServerSocket(shared.protocol.Endpoint.port(), 50, InetAddress.getByName("127.0.0.1"))) {
            serve(listener, services);
        }
    }

    public static void serve(ServerSocket listener, Services services) throws IOException {
        var slots = new Semaphore(64);
        var clients = ConcurrentHashMap.<Socket>newKeySet();
        var factory = Thread.ofVirtual().name("Client-", 1).factory();
        LOG.info("Listening on " + listener.getLocalSocketAddress());
        try (var workers = Executors.newThreadPerTaskExecutor(factory)) {
            try {
                while (!listener.isClosed()) {
                    Socket client;
                    try {
                        client = listener.accept();
                    } catch (SocketException ex) {
                        if (listener.isClosed()) break;
                        throw ex;
                    }
                    if (!slots.tryAcquire()) {
                        LOG.warning("Connection limit reached");
                        client.close();
                        continue;
                    }
                    clients.add(client);
                    workers.execute(() -> {
                        try { new ClientHandler(client, services).run(); }
                        finally { clients.remove(client); slots.release(); }
                    });
                }
            } finally {
                for (Socket s : clients) {
                    try { s.close(); } catch (IOException ex) { LOG.warning("Socket close failed"); }
                }
            }
        }
    }
}
