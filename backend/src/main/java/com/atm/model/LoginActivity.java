package com.atm.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Domain entity representing an individual authentication attempt event
 * (successful, failed, or rate-limited).
 *
 * Demonstrates: Encapsulation, Audit Logging, Immutability/POJO conventions.
 */
public class LoginActivity implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long activityId;
    private Long userId;
    private Long accountId;
    private String eventType;      // "LOGIN_SUCCESS", "LOGIN_FAILED", "TEMPORARILY_BLOCKED"
    private LocalDateTime eventTime;
    private String browserInfo;    // e.g. "Chrome 122"
    private String deviceInfo;     // e.g. "macOS"
    private String ipAddress;      // e.g. "127.0.0.1" (anonymized/appropriate)
    private String outcome;        // "SUCCESSFUL", "FAILED_CREDENTIALS", "ACCOUNT_LOCKED"

    public LoginActivity() {
        this.eventTime = LocalDateTime.now();
    }

    public LoginActivity(Long activityId, Long userId, Long accountId, String eventType,
                         LocalDateTime eventTime, String browserInfo, String deviceInfo,
                         String ipAddress, String outcome) {
        this.activityId = activityId;
        this.userId = userId;
        this.accountId = accountId;
        this.eventType = eventType;
        this.eventTime = (eventTime != null) ? eventTime : LocalDateTime.now();
        this.browserInfo = browserInfo;
        this.deviceInfo = deviceInfo;
        this.ipAddress = ipAddress;
        this.outcome = outcome;
    }

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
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

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public LocalDateTime getEventTime() {
        return eventTime;
    }

    public void setEventTime(LocalDateTime eventTime) {
        this.eventTime = eventTime;
    }

    public String getBrowserInfo() {
        return browserInfo;
    }

    public void setBrowserInfo(String browserInfo) {
        this.browserInfo = browserInfo;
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

    public String getOutcome() {
        return outcome;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }
}

