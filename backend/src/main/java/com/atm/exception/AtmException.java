package com.atm.exception;

/**
 * Base custom checked exception for ATM Simulation System.
 * Demonstrates: Custom Exception Hierarchy, Exception Handling, OOP Abstraction.
 */
public class AtmException extends Exception {
    private static final long serialVersionUID = 1L;
    private final int statusCode;

    public AtmException(String message) {
        super(message);
        this.statusCode = 400;
    }

    public AtmException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public AtmException(String message, Throwable cause, int statusCode) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}

