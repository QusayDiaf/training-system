package server.exception;

/** Validation messages safe to show to the account owner or administrator. */
public final class AccountException extends RuntimeException {
    public AccountException(String message) { super(message); }
}
