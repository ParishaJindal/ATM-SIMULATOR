package com.atm.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Model class representing a Bank Customer.
 * Demonstrates: Encapsulation, Constructors, 'this' keyword, JavaBean conventions.
 */
public class Customer implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long customerId;
    private String fullName;
    private String email;
    private String phoneNumber;
    private LocalDateTime createdAt;

    // Default Constructor
    public Customer() {
        this.createdAt = LocalDateTime.now();
    }

    // Parameterized Constructor
    public Customer(Long customerId, String fullName, String email, String phoneNumber) {
        this.customerId = customerId;
        this.fullName = fullName;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.createdAt = LocalDateTime.now();
    }

    // Getters and Setters demonstrating Encapsulation
    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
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

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "Customer{" +
                "customerId=" + customerId +
                ", fullName='" + fullName + '\'' +
                ", email='" + email + '\'' +
                '}';
    }
}

