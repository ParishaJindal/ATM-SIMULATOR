package com.atm.exception;

/**
 * Exception thrown when a transfer operation fails during validation or execution.
 */
public class TransferFailedException extends AtmException {
    private static final long serialVersionUID = 1L;

    public TransferFailedException(String message) {
        super(message, 400);
    }

    public TransferFailedException(String message, int statusCode) {
        super(message, statusCode);
    }

    public TransferFailedException(String message, Throwable cause) {
        super(message, cause, 500);
    }
}

