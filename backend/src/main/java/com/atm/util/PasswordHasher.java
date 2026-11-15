package com.atm.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.HexFormat;

/**
 * Enterprise Cryptographic Utility for Passwords, PINs, and OTPs.
 * Demonstrates: PBKDF2 (Slow Hashing), SHA-256 (Salted Hashes), Constant-time equality,
 * SecureRandom generation, and Zero-Knowledge password storage.
 */
public class PasswordHasher {

    private static final String PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int PBKDF2_ITERATIONS = 65536;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int SALT_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();

    // =========================================================================
    // 1. WEB LOGIN PASSWORD HASHING (PBKDF2-HMAC-SHA256)
    // =========================================================================

    /**
     * Hashes a user password using PBKDF2 with HMAC-SHA256 and a random 16-byte salt.
     *
     * @param password Plaintext user password.
     * @return Formatted string "pbkdf2:65536:saltHex:hashHex".
     */
    public static String hashPassword(String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Password cannot be null or empty.");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        String saltHex = HexFormat.of().formatHex(salt);

        byte[] hash = pbkdf2(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
        String hashHex = HexFormat.of().formatHex(hash);

        return "pbkdf2:" + PBKDF2_ITERATIONS + ":" + saltHex + ":" + hashHex;
    }

    /**
     * Verifies a candidate password against a stored PBKDF2 hash in constant time.
     */
    public static boolean verifyPassword(String candidatePassword, String storedHash) {
        if (candidatePassword == null || storedHash == null) {
            return false;
        }

        if (storedHash.startsWith("pbkdf2:")) {
            String[] parts = storedHash.split(":", 4);
            if (parts.length != 4) return false;
            try {
                int iterations = Integer.parseInt(parts[1]);
                byte[] salt = HexFormat.of().parseHex(parts[2]);
                byte[] expectedHash = HexFormat.of().parseHex(parts[3]);

                byte[] computedHash = pbkdf2(candidatePassword.toCharArray(), salt, iterations, expectedHash.length * 8);
                return MessageDigest.isEqual(expectedHash, computedHash);
            } catch (Exception e) {
                return false;
            }
        }

        // Backward compatibility fallback for legacy simple salted hashes
        return verifyPin(candidatePassword, storedHash);
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyLengthBits) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
            SecretKeyFactory skf = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM);
            return skf.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new RuntimeException("PBKDF2 hashing failure: " + e.getMessage(), e);
        }
    }

    // =========================================================================
    // 2. ATM PIN HASHING (Salted SHA-256 for physical ATM performance & compatibility)
    // =========================================================================

    /**
     * Hashes a raw 4-digit PIN with a newly generated cryptographically secure random salt.
     *
     * @param pin The 4-digit user PIN.
     * @return Formatted string "salt:hash" in hexadecimal.
     */
    public static String hashPin(String pin) {
        if (pin == null || pin.trim().isEmpty()) {
            throw new IllegalArgumentException("PIN cannot be null or empty.");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        String saltHex = HexFormat.of().formatHex(salt);
        return hashWithSalt(pin, saltHex);
    }

    /**
     * Hashes a raw PIN using an explicit hexadecimal salt.
     */
    public static String hashWithSalt(String pin, String saltHex) {
        try {
            byte[] saltBytes = HexFormat.of().parseHex(saltHex);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(saltBytes);
            byte[] hashBytes = md.digest(pin.getBytes(StandardCharsets.UTF_8));
            String hashHex = HexFormat.of().formatHex(hashBytes);
            return saltHex + ":" + hashHex;
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Cryptographic algorithm initialization error: SHA-256", e);
        }
    }

    /**
     * Verifies a raw candidate PIN against a stored "salt:hash" string in constant time.
     */
    public static boolean verifyPin(String rawPin, String storedPinHash) {
        if (rawPin == null || storedPinHash == null || !storedPinHash.contains(":")) {
            return false;
        }
        String[] parts = storedPinHash.split(":", 2);
        if (parts.length != 2) {
            return false;
        }
        String saltHex = parts[0];
        String expectedHashHex = parts[1];

        String computedCombined = hashWithSalt(rawPin, saltHex);
        String computedHashHex = computedCombined.split(":", 2)[1];

        return MessageDigest.isEqual(
                expectedHashHex.getBytes(StandardCharsets.UTF_8),
                computedHashHex.getBytes(StandardCharsets.UTF_8)
        );
    }

    // =========================================================================
    // 3. ONE-TIME PASSWORD (OTP) GENERATION & HASHING
    // =========================================================================

    /**
     * Generates a cryptographically secure 6-digit numeric OTP (100000 - 999999).
     */
    public static String generateOtp() {
        int code = 100000 + RANDOM.nextInt(900000);
        return String.valueOf(code);
    }

    /**
     * Hashes a 6-digit OTP using salted SHA-256. Plaintext OTP is never stored in DB.
     */
    public static String hashOtp(String otp) {
        return hashPin(otp);
    }

    /**
     * Verifies an entered OTP against its persisted hash in constant time.
     */
    public static boolean verifyOtp(String rawOtp, String storedOtpHash) {
        return verifyPin(rawOtp, storedOtpHash);
    }
}
