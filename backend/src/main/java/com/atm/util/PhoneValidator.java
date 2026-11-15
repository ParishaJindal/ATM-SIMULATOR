package com.atm.util;

import java.util.regex.Pattern;

/**
 * Utility for validating, normalizing, and masking Indian mobile numbers and account numbers.
 * Supports standard Indian mobile numbers with or without +91 / 91 / 0 prefix.
 */
public final class PhoneValidator {

    // 10 digits starting with 6, 7, 8, or 9, optionally prefixed by +91, 91, or 0
    private static final Pattern INDIAN_PHONE_PATTERN = Pattern.compile("^(?:\\+91|91|0)?[6-9]\\d{9}$");
    private static final Pattern CLEAN_DIGITS_PATTERN = Pattern.compile("[^0-9+]");

    private PhoneValidator() {}

    /**
     * Checks if the given phone string represents a valid Indian mobile number.
     *
     * @param phone Raw phone string
     * @return true if valid Indian mobile number, false otherwise
     */
    public static boolean isValidIndianMobile(String phone) {
        if (phone == null) return false;
        String clean = phone.trim().replaceAll("[\\s\\-\\(\\)]", "");
        return INDIAN_PHONE_PATTERN.matcher(clean).matches();
    }

    /**
     * Normalizes an Indian mobile number into canonical E.164 format: +91XXXXXXXXXX.
     *
     * @param phone Raw phone string
     * @return Normalized phone string e.g. +919876543210
     * @throws IllegalArgumentException if the phone number is invalid
     */
    public static String normalizeIndianMobile(String phone) {
        if (!isValidIndianMobile(phone)) {
            throw new IllegalArgumentException("Invalid Indian mobile number. Must be 10 digits starting with 6, 7, 8, or 9 (e.g. +91 98765 43210).");
        }

        String digitsOnly = phone.trim().replaceAll("[^0-9]", "");
        if (digitsOnly.length() == 10) {
            return "+91" + digitsOnly;
        } else if (digitsOnly.length() == 11 && digitsOnly.startsWith("0")) {
            return "+91" + digitsOnly.substring(1);
        } else if (digitsOnly.length() == 12 && digitsOnly.startsWith("91")) {
            return "+" + digitsOnly;
        } else if (digitsOnly.length() > 10) {
            // Take the last 10 digits
            return "+91" + digitsOnly.substring(digitsOnly.length() - 10);
        }
        return "+91" + digitsOnly;
    }

    /**
     * Masks an Indian mobile number for safe display: e.g. +91 ******4321.
     *
     * @param phone Raw or normalized phone number
     * @return Masked phone string e.g. +91 ******4321, or empty string if null
     */
    public static String maskMobile(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return "";
        }
        try {
            String normalized = normalizeIndianMobile(phone);
            // normalized is +91XXXXXXXXXX (length 13: "+91" + 10 digits)
            String last4 = normalized.substring(normalized.length() - 4);
            return "+91 ******" + last4;
        } catch (Exception e) {
            // Fallback for non-standard format
            String raw = phone.trim();
            if (raw.length() >= 4) {
                return "+91 ******" + raw.substring(raw.length() - 4);
            }
            return "+91 ******";
        }
    }

    /**
     * Formats an account number to short masked notation for SMS alerts: e.g. XX5655.
     *
     * @param accountNumber 12-digit account number
     * @return Masked string e.g. XX5655
     */
    public static String maskAccountShort(String accountNumber) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            return "XX0000";
        }
        String clean = accountNumber.trim().replaceAll("\\s+", "");
        if (clean.length() >= 4) {
            return "XX" + clean.substring(clean.length() - 4);
        }
        return "XX" + clean;
    }
}

