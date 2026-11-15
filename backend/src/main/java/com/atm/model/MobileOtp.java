package com.atm.model;

import java.time.LocalDateTime;

/**
 * Domain entity representing an SMS Mobile One-Time Password lifecycle record.
 * Tracks generation, salted cryptographic hash, expiration, attempt counting, and verification status.
 */
public class MobileOtp {

    public static final int EXPIRY_MINUTES = 5;
    public static final int RESEND_COOLDOWN_SECONDS = 60;
    public static final int DEFAULT_MAX_ATTEMPTS = 3;
    public static final int MAX_HOURLY_RESENDS = 5;

    public static final String PURPOSE_PHONE_VERIFY = "PHONE_VERIFY";
    public static final String PURPOSE_TRANSFER_AUTH = "TRANSFER_AUTH";

    private Long otpId;
    private Long userId;
    private String phoneNumber;
    private String otpHash;
    private String purpose;
    private String referenceId;
    private LocalDateTime expiresAt;
    private int attempts;
    private int maxAttempts = DEFAULT_MAX_ATTEMPTS;
    private int resendCount;
    private LocalDateTime lastSentAt;
    private LocalDateTime verifiedAt;
    private LocalDateTime createdAt;

    public MobileOtp() {
        this.createdAt = LocalDateTime.now();
        this.lastSentAt = LocalDateTime.now();
        this.expiresAt = LocalDateTime.now().plusMinutes(EXPIRY_MINUTES);
    }

    public boolean isExpired() {
        return expiresAt == null || LocalDateTime.now().isAfter(expiresAt);
    }

    public boolean isVerified() {
        return verifiedAt != null;
    }

    public boolean hasExceededAttempts() {
        return attempts >= maxAttempts;
    }

    public int getRemainingAttempts() {
        return Math.max(0, maxAttempts - attempts);
    }

    // Getters and Setters

    public Long getOtpId() {
        return otpId;
    }

    public void setOtpId(Long otpId) {
        this.otpId = otpId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public void setOtpHash(String otpHash) {
        this.otpHash = otpHash;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public void setReferenceId(String referenceId) {
        this.referenceId = referenceId;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public void setAttempts(int attempts) {
        this.attempts = attempts;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public int getResendCount() {
        return resendCount;
    }

    public void setResendCount(int resendCount) {
        this.resendCount = resendCount;
    }

    public LocalDateTime getLastSentAt() {
        return lastSentAt;
    }

    public void setLastSentAt(LocalDateTime lastSentAt) {
        this.lastSentAt = lastSentAt;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

