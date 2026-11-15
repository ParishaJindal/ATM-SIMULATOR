package com.atm.exception;

/**
 * Exception thrown when a withdrawal amount exceeds the available account balance.
 * Maps to HTTP 400 Bad Request.
 */
public class InsufficientBalanceException extends AtmException {
    private static final long serialVersionUID = 1L;

    public InsufficientBalanceException(String message) {
        super(message, 400);
    }
}

