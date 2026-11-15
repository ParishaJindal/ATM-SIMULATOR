package com.atm.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Domain entity recording critical security actions and state changes
 * (password changes, PIN updates, session revocations, logouts).
 */
public class SecurityEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long eventId;
    private Long userId;
    private String eventType;        // "PASSWORD_CHANGED", "PIN_CHANGED", "SESSION_REVOKED", "LOGOUT_ALL", etc.
    private String eventDescription;
    private String deviceInfo;
    private LocalDateTime createdAt;

    public SecurityEvent() {
        this.createdAt = LocalDateTime.now();
    }

    public SecurityEvent(Long eventId, Long userId, String eventType, String eventDescription, String deviceInfo, LocalDateTime createdAt) {
        this.eventId = eventId;
        this.userId = userId;
        this.eventType = eventType;
        this.eventDescription = eventDescription;
        this.deviceInfo = deviceInfo;
        this.createdAt = (createdAt != null) ? createdAt : LocalDateTime.now();
    }

    public Long getEventId() {
        return eventId;
    }

    public void setEventId(Long eventId) {
        this.eventId = eventId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getEventDescription() {
        return eventDescription;
    }

    public void setEventDescription(String eventDescription) {
        this.eventDescription = eventDescription;
    }

    public String getDeviceInfo() {
        return deviceInfo;
    }

    public void setDeviceInfo(String deviceInfo) {
        this.deviceInfo = deviceInfo;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

