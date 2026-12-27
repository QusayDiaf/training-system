package shared.protocol;

import java.io.Serializable;

public class Response implements Serializable {

    private static final long serialVersionUID = 1L;

    private final boolean success;
    private final boolean sessionExpired;

    public static Response expired() {
        return new Response(false, "انتهت الجلسة. سجّل الدخول مجدداً.", "UNAUTHORIZED_ACTION", null, true);
    }

    public boolean isSessionExpired() { return sessionExpired; }
    private final String message;
    private final String errorCode;
    private final Serializable data;

    // Constructor
    public Response(boolean success, String message,
                    String errorCode, Serializable data) {

        this(success,message,errorCode,data,false);
    }

    private Response(boolean success, String message, String errorCode, Serializable data, boolean expired) {
        this.sessionExpired = expired;
        this.success = success;
        this.message = message;
        this.errorCode = errorCode;
        this.data = data;
    }

    // Successful response
    public static Response success(String message,
                                   Serializable data) {

        return new Response(true, message, null, data);
    }

    // Failed response
    public static Response failure(String errorCode,
                                   String message) {

        return new Response(false, message, errorCode, null);
    }

    // Getters
    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Serializable getData() {
        return data;
    }
}