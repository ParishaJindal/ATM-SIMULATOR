package com.atm.exception;

/**
 * Exception thrown when a request lacks valid authentication or session has expired.
 * Maps to HTTP 401 Unauthorized.
 */
public class UnauthorizedException extends AtmException {
    private static final long serialVersionUID = 1L;

    public UnauthorizedException(String message) {
        super(message, 401);
    }
}

