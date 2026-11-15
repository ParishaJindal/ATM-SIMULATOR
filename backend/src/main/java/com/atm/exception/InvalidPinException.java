package com.atm.exception;

/**
 * Exception thrown when a user inputs an incorrect PIN during authentication.
 * Maps to HTTP 401 Unauthorized.
 */
public class InvalidPinException extends AtmException {
    private static final long serialVersionUID = 1L;
    private final int remainingAttempts;

    public InvalidPinException(String message, int remainingAttempts) {
        super(message, 401);
        this.remainingAttempts = remainingAttempts;
    }

    public InvalidPinException(String message) {
        super(message, 401);
        this.remainingAttempts = 0;
    }

    public int getRemainingAttempts() {
        return remainingAttempts;
    }
}

