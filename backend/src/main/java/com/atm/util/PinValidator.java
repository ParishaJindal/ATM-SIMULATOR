package com.atm.util;

import com.atm.exception.PinUpdateException;

import java.util.Set;

/**
 * Dedicated utility class for validating ATM PIN formats, complexity,
 * and security patterns. Demonstrates input sanitization, regular expressions,
 * and weak PIN rejection without altering numerical representation.
 */
public class PinValidator {

    // Common and predictable PINs frequently targeted in brute-force attacks
    private static final Set<String> COMMON_PINS = Set.of(
            "0000", "1111", "2222", "3333", "4444", "5555", "6666", "7777", "8888", "9999",
            "1234", "4321", "0123", "9876", "8765", "7654", "6543", "5432", "3210", "2345", "3456", "4567", "5678", "6789",
            "1122", "1212", "1313", "2424", "6969", "2580", "0852", "1004", "2000", "2020", "2024", "2025", "2026"
    );

    /**
     * Checks if a candidate PIN is non-null, exactly 4 characters, and consists only of digits.
     */
    public static boolean isValidPin(String pin) {
        if (pin == null) return false;
        String clean = pin.trim();
        return clean.matches("^\\d{4}$");
    }

    /**
     * Validates that a candidate PIN is non-null, exactly 4 characters, and consists only of digits.
     * Preserves leading zeros by strictly evaluating the String value.
     */
    public static void validatePinFormat(String pin, String fieldName) throws PinUpdateException {
        if (pin == null || pin.trim().isEmpty()) {
            throw new PinUpdateException(fieldName + " cannot be empty. Please enter a 4-digit PIN.");
        }
        String cleanPin = pin.trim();
        if (!cleanPin.matches("^\\d+$")) {
            throw new PinUpdateException(fieldName + " must contain numeric digits only. Letters and special symbols are not permitted.");
        }
        if (cleanPin.length() != 4) {
            throw new PinUpdateException(fieldName + " must be exactly 4 digits in length.");
        }
    }

    /**
     * Validates that the new PIN and confirmation PIN match exactly.
     */
    public static void validatePinMatch(String newPin, String confirmPin) throws PinUpdateException {
        if (newPin == null || !newPin.equals(confirmPin)) {
            throw new PinUpdateException("New ATM PIN and Confirmation PIN do not match.");
        }
    }

    /**
     * Ensures that the new PIN is different from the current PIN.
     */
    public static void validatePinDifference(String currentPin, String newPin) throws PinUpdateException {
        if (currentPin != null && currentPin.equals(newPin)) {
            throw new PinUpdateException("New ATM PIN cannot be identical to your current PIN. Please choose a different PIN.");
        }
    }

    /**
     * Checks if a candidate PIN is a known weak or common PIN.
     */
    public static boolean isCommonOrWeakPin(String pin) {
        if (pin == null || pin.length() != 4) {
            return true;
        }

        // Check if all 4 digits are identical (e.g. 0000, 1111, ..., 9999)
        if (pin.charAt(0) == pin.charAt(1) && pin.charAt(1) == pin.charAt(2) && pin.charAt(2) == pin.charAt(3)) {
            return true;
        }

        return COMMON_PINS.contains(pin);
    }

    /**
     * Validates that the new PIN meets all security and non-predictability standards.
     */
    public static void validateNewPinSecurity(String newPin) throws PinUpdateException {
        validatePinFormat(newPin, "New ATM PIN");
        if (isCommonOrWeakPin(newPin)) {
            throw new PinUpdateException("The chosen PIN is too simple, common, or predictable (e.g. 0000, 1234, 4321). Please select a more secure combination.");
        }
    }
}
