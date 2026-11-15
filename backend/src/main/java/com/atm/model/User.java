package com.atm.model;

import java.time.LocalDateTime;

/**
 * Domain entity representing a registered customer user in the VaultX system.
 */
public class User {

    private Long userId;
    private String fullName;
    private String email;
    private String passwordHash;
    private boolean emailVerified;
    private String phone;
    private String address;
    private String preferredCurrency = "INR";
    private boolean phoneVerified = false;
    private boolean smsAlertsEnabled = true;
    private boolean smsDepositAlerts = true;
    private boolean smsWithdrawalAlerts = true;
    private boolean smsTransferAlerts = true;
    private boolean smsTransferOtpRequired = false;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public User() {}

    public User(Long userId, String fullName, String email, String passwordHash, boolean emailVerified, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(userId, fullName, email, passwordHash, emailVerified, null, null, createdAt, updatedAt);
    }

    public User(Long userId, String fullName, String email, String passwordHash, boolean emailVerified, String phone, String address, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.emailVerified = emailVerified;
        this.phone = phone;
        this.address = address;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getPreferredCurrency() {
        return preferredCurrency != null ? preferredCurrency : "INR";
    }

    public void setPreferredCurrency(String preferredCurrency) {
        this.preferredCurrency = (preferredCurrency != null && !preferredCurrency.isBlank()) ? preferredCurrency.toUpperCase() : "INR";
    }

    public boolean isPhoneVerified() {
        return phoneVerified;
    }

    public void setPhoneVerified(boolean phoneVerified) {
        this.phoneVerified = phoneVerified;
    }

    public boolean isSmsAlertsEnabled() {
        return smsAlertsEnabled;
    }

    public void setSmsAlertsEnabled(boolean smsAlertsEnabled) {
        this.smsAlertsEnabled = smsAlertsEnabled;
    }

    public boolean isSmsDepositAlerts() {
        return smsDepositAlerts;
    }

    public void setSmsDepositAlerts(boolean smsDepositAlerts) {
        this.smsDepositAlerts = smsDepositAlerts;
    }

    public boolean isSmsWithdrawalAlerts() {
        return smsWithdrawalAlerts;
    }

    public void setSmsWithdrawalAlerts(boolean smsWithdrawalAlerts) {
        this.smsWithdrawalAlerts = smsWithdrawalAlerts;
    }

    public boolean isSmsTransferAlerts() {
        return smsTransferAlerts;
    }

    public void setSmsTransferAlerts(boolean smsTransferAlerts) {
        this.smsTransferAlerts = smsTransferAlerts;
    }

    public boolean isSmsTransferOtpRequired() {
        return smsTransferOtpRequired;
    }

    public void setSmsTransferOtpRequired(boolean smsTransferOtpRequired) {
        this.smsTransferOtpRequired = smsTransferOtpRequired;
    }

    public String getMaskedPhone() {
        return com.atm.util.PhoneValidator.maskMobile(this.phone);
    }

    @Override
    public String toString() {
        return "User{" +
                "userId=" + userId +
                ", fullName='" + fullName + '\'' +
                ", email='" + email + '\'' +
                ", emailVerified=" + emailVerified +
                '}';
    }
}

