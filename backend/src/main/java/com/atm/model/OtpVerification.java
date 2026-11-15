package com.atm.model;

import java.time.LocalDateTime;

/**
 * Domain entity representing an Email OTP Verification record.
 */
public class OtpVerification {

    public static final int MAX_ATTEMPTS = 5;
    public static final int EXPIRY_MINUTES = 5;
    public static final int RESEND_COOLDOWN_SECONDS = 60;

    private Long verificationId;
    private Long userId;
    private String email;
    private String otpHash;
    private String purpose; // "REGISTRATION", "PASSWORD_RESET"
    private LocalDateTime expiresAt;
    private int attempts;
    private int resendCount;
    private LocalDateTime lastSentAt;
    private LocalDateTime usedAt;
    private LocalDateTime createdAt;

    public OtpVerification() {}

    public OtpVerification(Long verificationId, Long userId, String email, String otpHash, String purpose,
                           LocalDateTime expiresAt, int attempts, int resendCount,
                           LocalDateTime lastSentAt, LocalDateTime usedAt, LocalDateTime createdAt) {
        this.verificationId = verificationId;
        this.userId = userId;
        this.email = email;
        this.otpHash = otpHash;
        this.purpose = purpose;
        this.expiresAt = expiresAt;
        this.attempts = attempts;
        this.resendCount = resendCount;
        this.lastSentAt = lastSentAt;
        this.usedAt = usedAt;
        this.createdAt = createdAt;
    }

    public boolean isExpired() {
        return expiresAt != null && LocalDateTime.now().isAfter(expiresAt);
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public boolean hasExceededAttempts() {
        return attempts >= MAX_ATTEMPTS;
    }

    public int getRemainingAttempts() {
        return Math.max(0, MAX_ATTEMPTS - attempts);
    }

    public Long getVerificationId() {
        return verificationId;
    }

    public void setVerificationId(Long verificationId) {
        this.verificationId = verificationId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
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

    public LocalDateTime getUsedAt() {
        return usedAt;
    }

    public void setUsedAt(LocalDateTime usedAt) {
        this.usedAt = usedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

