package com.atm.model;

import java.time.LocalDateTime;

/**
 * Domain entity representing an SMS notification outbox item and delivery audit record.
 * Supports reliable asynchronous delivery, outbox retries, and duplicate prevention.
 */
public class SmsNotification {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_MOCK_DELIVERED = "MOCK_DELIVERED";

    public static final String TYPE_DEPOSIT = "DEPOSIT";
    public static final String TYPE_WITHDRAWAL = "WITHDRAWAL";
    public static final String TYPE_TRANSFER_SENT = "TRANSFER_SENT";
    public static final String TYPE_TRANSFER_RECEIVED = "TRANSFER_RECEIVED";
    public static final String TYPE_PHONE_VERIFY_OTP = "PHONE_VERIFY_OTP";
    public static final String TYPE_TRANSFER_OTP = "TRANSFER_OTP";
    public static final String TYPE_SECURITY_ALERT = "SECURITY_ALERT";

    private Long notificationId;
    private Long userId;
    private String phoneNumber;
    private String message;
    private String notificationType;
    private String referenceId;
    private String status = STATUS_PENDING;
    private String provider = "MOCK";
    private String providerMsgId;
    private String errorMessage;
    private int retryCount;
    private LocalDateTime createdAt;
    private LocalDateTime sentAt;

    public SmsNotification() {
        this.createdAt = LocalDateTime.now();
    }

    public SmsNotification(Long userId, String phoneNumber, String message, String notificationType, String referenceId) {
        this();
        this.userId = userId;
        this.phoneNumber = phoneNumber;
        this.message = message;
        this.notificationType = notificationType;
        this.referenceId = referenceId;
    }

    // Getters and Setters

    public Long getNotificationId() {
        return notificationId;
    }

    public void setNotificationId(Long notificationId) {
        this.notificationId = notificationId;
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

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getNotificationType() {
        return notificationType;
    }

    public void setNotificationType(String notificationType) {
        this.notificationType = notificationType;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public void setReferenceId(String referenceId) {
        this.referenceId = referenceId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getProviderMsgId() {
        return providerMsgId;
    }

    public void setProviderMsgId(String providerMsgId) {
        this.providerMsgId = providerMsgId;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDateTime sentAt) {
        this.sentAt = sentAt;
    }
}

