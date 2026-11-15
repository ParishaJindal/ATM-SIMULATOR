package com.atm.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Data Transfer Object encapsulating high-level account security posture
 * for the 5 summary cards in the VaultX Security Center.
 */
public class SecurityOverview implements Serializable {
    private static final long serialVersionUID = 1L;

    // Card 1: Account Status
    private String accountStatus;               // "ACTIVE", "LOCKED", "RESTRICTED"
    private boolean isLocked;
    private long lockoutRemainingSeconds;       // > 0 if temporarily locked

    // Card 2: Email Verification
    private boolean isEmailVerified;
    private String email;

    // Card 3: Last Successful Login
    private String lastLoginTime;               // ISO / formatted string
    private String lastLoginDevice;             // e.g. "Chrome 122 on macOS"

    // Card 4: Active Sessions
    private int activeSessionCount;

    // Card 5: Failed Login Attempts
    private int failedLoginAttempts30Days;
    private int recentFailedAttempts;           // Consecutive failures on account
    private String lastFailedAttemptTime;

    public SecurityOverview() {
    }

    public SecurityOverview(String accountStatus, boolean isLocked, long lockoutRemainingSeconds,
                            boolean isEmailVerified, String email, String lastLoginTime,
                            String lastLoginDevice, int activeSessionCount,
                            int failedLoginAttempts30Days, int recentFailedAttempts,
                            String lastFailedAttemptTime) {
        this.accountStatus = accountStatus;
        this.isLocked = isLocked;
        this.lockoutRemainingSeconds = lockoutRemainingSeconds;
        this.isEmailVerified = isEmailVerified;
        this.email = email;
        this.lastLoginTime = lastLoginTime;
        this.lastLoginDevice = lastLoginDevice;
        this.activeSessionCount = activeSessionCount;
        this.failedLoginAttempts30Days = failedLoginAttempts30Days;
        this.recentFailedAttempts = recentFailedAttempts;
        this.lastFailedAttemptTime = lastFailedAttemptTime;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public void setAccountStatus(String accountStatus) {
        this.accountStatus = accountStatus;
    }

    public boolean isLocked() {
        return isLocked;
    }

    public void setLocked(boolean locked) {
        isLocked = locked;
    }

    public long getLockoutRemainingSeconds() {
        return lockoutRemainingSeconds;
    }

    public void setLockoutRemainingSeconds(long lockoutRemainingSeconds) {
        this.lockoutRemainingSeconds = lockoutRemainingSeconds;
    }

    public boolean isEmailVerified() {
        return isEmailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        isEmailVerified = emailVerified;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getLastLoginTime() {
        return lastLoginTime;
    }

    public void setLastLoginTime(String lastLoginTime) {
        this.lastLoginTime = lastLoginTime;
    }

    public String getLastLoginDevice() {
        return lastLoginDevice;
    }

    public void setLastLoginDevice(String lastLoginDevice) {
        this.lastLoginDevice = lastLoginDevice;
    }

    public int getActiveSessionCount() {
        return activeSessionCount;
    }

    public void setActiveSessionCount(int activeSessionCount) {
        this.activeSessionCount = activeSessionCount;
    }

    public int getFailedLoginAttempts30Days() {
        return failedLoginAttempts30Days;
    }

    public void setFailedLoginAttempts30Days(int failedLoginAttempts30Days) {
        this.failedLoginAttempts30Days = failedLoginAttempts30Days;
    }

    public int getRecentFailedAttempts() {
        return recentFailedAttempts;
    }

    public void setRecentFailedAttempts(int recentFailedAttempts) {
        this.recentFailedAttempts = recentFailedAttempts;
    }

    public String getLastFailedAttemptTime() {
        return lastFailedAttemptTime;
    }

    public void setLastFailedAttemptTime(String lastFailedAttemptTime) {
        this.lastFailedAttemptTime = lastFailedAttemptTime;
    }
}

