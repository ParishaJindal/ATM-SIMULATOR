package com.atm.exception;

/**
 * Exception thrown when an authenticated user attempts to access a receipt
 * or resource that they do not own or are not authorized to view.
 * Maps strictly to HTTP 403 Forbidden.
 */
public class ForbiddenException extends AtmException {
    private static final long serialVersionUID = 1L;

    public ForbiddenException(String message) {
        super(message, 403);
    }
}

