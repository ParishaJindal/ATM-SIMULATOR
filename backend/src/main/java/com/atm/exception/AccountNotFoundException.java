package com.atm.exception;

/**
 * Exception thrown when an account number does not exist in the database.
 * Maps to HTTP 404 Not Found.
 */
public class AccountNotFoundException extends AtmException {
    private static final long serialVersionUID = 1L;

    public AccountNotFoundException(String message) {
        super(message, 404);
    }
}

