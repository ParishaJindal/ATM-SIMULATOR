package com.atm.exception;

/**
 * Exception thrown when authentication is attempted on an account that has been locked
 * due to excessive failed PIN attempts.
 * Maps to HTTP 403 Forbidden.
 */
public class AccountLockedException extends AtmException {
    private static final long serialVersionUID = 1L;

    public AccountLockedException(String message) {
        super(message, 403);
    }
}

