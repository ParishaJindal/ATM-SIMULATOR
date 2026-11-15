package com.atm.exception;

/**
 * Exception thrown when an ATM PIN update fails validation, mismatch, or persistence rules.
 * Maps to HTTP 400 Bad Request by default.
 */
public class PinUpdateException extends AtmException {
    private static final long serialVersionUID = 1L;

    public PinUpdateException(String message) {
        super(message, 400);
    }

    public PinUpdateException(String message, int statusCode) {
        super(message, statusCode);
    }

    public PinUpdateException(String message, Throwable cause) {
        super(message, cause, 500);
    }
}

