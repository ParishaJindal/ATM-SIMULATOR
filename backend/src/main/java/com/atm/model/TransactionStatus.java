package com.atm.model;

/**
 * Enumeration representing the execution outcome of a transaction.
 */
public enum TransactionStatus {
    SUCCESS,
    FAILED,
    REVERSED;

    public static TransactionStatus fromString(String status) {
        if (status == null) return SUCCESS;
        try {
            return TransactionStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return SUCCESS;
        }
    }
}

