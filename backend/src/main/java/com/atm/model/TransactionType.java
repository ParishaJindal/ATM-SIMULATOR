package com.atm.model;

/**
 * Enumeration representing the type of banking transaction.
 */
public enum TransactionType {
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER,
    TRANSFER_SENT,
    TRANSFER_RECEIVED;

    public static TransactionType fromString(String type) {
        if (type == null) return DEPOSIT;
        try {
            return TransactionType.valueOf(type.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return DEPOSIT;
        }
    }
}
