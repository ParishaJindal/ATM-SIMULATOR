package com.atm.model;

/**
 * Enumeration representing the operational status of a bank account.
 * Demonstrates: Java Enums, Type Safety.
 */
public enum AccountStatus {
    ACTIVE,
    LOCKED,
    SUSPENDED;

    public static AccountStatus fromString(String status) {
        if (status == null) return ACTIVE;
        try {
            return AccountStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ACTIVE;
        }
    }
}

