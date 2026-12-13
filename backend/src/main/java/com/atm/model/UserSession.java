package com.atm.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Domain entity representing a persisted user session.
 * 
 * Strict Security Constraint:
 * The raw session token is NEVER stored in plaintext in the database or exposed to the client.
 * Instead, `sessionId` holds the cryptographic hash of the session token, and `publicId`
 * is an unguessable UUID used by frontend clients to reference and manage individual sessions.
 */
public class UserSession implements Serializable {
    private static final long serialVersionUID = 1L;

    private String sessionId;       // SHA-256 token hash (DB primary key)
    private String publicId;        // UUID for client-safe session management
    private Long userId;
    private Long accountId;
    private String deviceInfo;      // e.g. "Chrome 122 on macOS"
    private String ipAddress;       // e.g. "127.0.0.1"
    private LocalDateTime createdAt;
    private LocalDateTime lastActivityAt;
    private LocalDateTime expiresAt;
    private boolean isRevoked;
    private int pinFailedAttempts;
    private boolean isCurrentSession; // Contextual flag populated at query time

    public UserSession() {
        this.createdAt = LocalDateTime.now();
        this.lastActivityAt = LocalDateTime.now();
        this.isRevoked = false;
        this.isCurrentSession = false;
    }

    public UserSession(String sessionId, String publicId, Long userId, Long accountId,
                       String deviceInfo, String ipAddress, LocalDateTime createdAt,
                       LocalDateTime lastActivityAt, LocalDateTime expiresAt, boolean isRevoked) {
        this.sessionId = sessionId;
        this.publicId = publicId;
        this.userId = userId;
        this.accountId = accountId;
        this.deviceInfo = deviceInfo;
        this.ipAddress = ipAddress;
        this.createdAt = (createdAt != null) ? createdAt : LocalDateTime.now();
        this.lastActivityAt = (lastActivityAt != null) ? lastActivityAt : LocalDateTime.now();
        this.expiresAt = expiresAt;
        this.isRevoked = isRevoked;
        this.isCurrentSession = false;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getPublicId() {
        return publicId;
    }

    public void setPublicId(String publicId) {
        this.publicId = publicId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public String getDeviceInfo() {
        return deviceInfo;
    }

    public void setDeviceInfo(String deviceInfo) {
        this.deviceInfo = deviceInfo;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getLastActivityAt() {
        return lastActivityAt;
    }

    public void setLastActivityAt(LocalDateTime lastActivityAt) {
        this.lastActivityAt = lastActivityAt;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public boolean isRevoked() {
        return isRevoked;
    }

    public void setRevoked(boolean revoked) {
        isRevoked = revoked;
    }

    public boolean isCurrentSession() {
        return isCurrentSession;
    }

    public void setCurrentSession(boolean currentSession) {
        isCurrentSession = currentSession;
    }

    public int getPinFailedAttempts() {
        return pinFailedAttempts;
    }

    public void setPinFailedAttempts(int pinFailedAttempts) {
        this.pinFailedAttempts = pinFailedAttempts;
    }

    @Override
    public String toString() {
        return "UserSession{" +
                "publicId='" + publicId + '\'' +
                ", userId=" + userId +
                ", deviceInfo='" + deviceInfo + '\'' +
                ", ipAddress='" + ipAddress + '\'' +
                ", createdAt=" + createdAt +
                ", lastActivityAt=" + lastActivityAt +
                ", isRevoked=" + isRevoked +
                ", isCurrentSession=" + isCurrentSession +
                '}';
    }
}

