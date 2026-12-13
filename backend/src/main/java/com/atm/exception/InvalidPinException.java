package com.atm.exception;

/**
 * Exception thrown when a user inputs an incorrect PIN during authentication or protected banking operations.
 * Maps to HTTP 401 Unauthorized.
 */
public class InvalidPinException extends AtmException {
    private static final long serialVersionUID = 1L;
    private final int remainingAttempts;
    private final int failedAttempts;
    private final int maxAttempts;
    private final boolean loggedOut;

    public InvalidPinException(String message, int remainingAttempts) {
        this(message, remainingAttempts, Math.max(0, 3 - remainingAttempts), 3, false);
    }

    public InvalidPinException(String message) {
        this(message, 0, 0, 3, false);
    }

    public InvalidPinException(String message, int remainingAttempts, int failedAttempts, boolean loggedOut) {
        this(message, remainingAttempts, failedAttempts, 3, loggedOut);
    }

    public InvalidPinException(String message, int remainingAttempts, int failedAttempts, int maxAttempts, boolean loggedOut) {
        super(message, 401);
        this.remainingAttempts = remainingAttempts;
        this.failedAttempts = failedAttempts;
        this.maxAttempts = maxAttempts;
        this.loggedOut = loggedOut;
    }

    public int getRemainingAttempts() {
        return remainingAttempts;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public boolean isLoggedOut() {
        return loggedOut;
    }
}
