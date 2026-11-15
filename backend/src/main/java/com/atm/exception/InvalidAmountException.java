package com.atm.exception;

/**
 * Exception thrown when a deposit or withdrawal amount is zero, negative, or poorly formatted.
 * Maps to HTTP 400 Bad Request.
 */
public class InvalidAmountException extends AtmException {
    private static final long serialVersionUID = 1L;

    public InvalidAmountException(String message) {
        super(message, 400);
    }
}

