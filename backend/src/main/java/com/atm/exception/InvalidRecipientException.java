package com.atm.exception;

/**
 * Exception thrown when the specified transfer recipient account is invalid,
 * suspended, non-existent, or belongs to the sender.
 */
public class InvalidRecipientException extends AtmException {
    private static final long serialVersionUID = 1L;

    public InvalidRecipientException(String message) {
        super(message, 400);
    }
}

