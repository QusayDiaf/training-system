package client.controller;

public class AppException extends Exception {
    public final String title;
    public final boolean sessionExpired;
    public AppException(String title, String message) { this(title, message, false); }
    public AppException(String title, String message, boolean sessionExpired) {
        super(message);
        this.title = title;
        this.sessionExpired = sessionExpired;
    }
}
