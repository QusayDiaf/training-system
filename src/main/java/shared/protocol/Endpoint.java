package shared.protocol;

public final class Endpoint {
    private Endpoint() {}

    public static int port() {
        int port = Integer.parseInt(System.getenv().getOrDefault("TRAINING_PORT", "15050"));
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid TRAINING_PORT");
        return port;
    }
}
