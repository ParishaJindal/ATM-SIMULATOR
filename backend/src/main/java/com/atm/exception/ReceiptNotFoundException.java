package com.atm.exception;

/**
 * Exception thrown when a receipt reference number does not match any transaction in the database.
 * Maps to HTTP 404 Not Found.
 */
public class ReceiptNotFoundException extends AtmException {
    private static final long serialVersionUID = 1L;

    public ReceiptNotFoundException(String message) {
        super(message, 404);
    }
}

