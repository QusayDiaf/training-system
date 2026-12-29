package server;

import server.database.DatabaseConnection;
import server.network.Server;

/** Local provisioning is intentionally unavailable over the network. */
public final class ServerMain {
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "--setup".equals(args[0])) {
            Setup.initialize(new DatabaseConnection());
        } else if (args.length == 0) {
            Server.main(args);
        } else {
            throw new IllegalArgumentException("Usage: java -jar training-server.jar [--setup]");
        }
    }
}
