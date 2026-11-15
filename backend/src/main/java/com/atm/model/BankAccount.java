package com.atm.model;

import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Model class representing a Bank Account.
 * Demonstrates: Encapsulation, Constructors, 'this' and 'static' keywords,
 * BigDecimal for high-precision financial operations, business validation methods.
 */
public class BankAccount implements Serializable {
    private static final long serialVersionUID = 1L;

    // Static constants
    public static final BigDecimal MIN_BALANCE = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    public static final int MAX_FAILED_ATTEMPTS = 3;

    // Private fields (Encapsulation)
    private Long accountId;
    private Long userId;
    private String accountNumber;
    private String holderName;
    private String pinHash;
    private BigDecimal balance;
    private AccountStatus accountStatus;
    private int failedAttempts;
    private LocalDateTime lockedUntil;
    private LocalDateTime createdAt;
    private String baseCurrency = "INR";

    // Default Constructor
    public BankAccount() {
        this.balance = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.accountStatus = AccountStatus.ACTIVE;
        this.failedAttempts = 0;
        this.createdAt = LocalDateTime.now();
    }

    // Parameterized Constructor
    public BankAccount(Long accountId, String accountNumber, String holderName, String pinHash, BigDecimal balance) {
        this.accountId = accountId;
        this.accountNumber = accountNumber;
        this.holderName = holderName;
        this.pinHash = pinHash;
        this.balance = (balance != null) ? balance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.accountStatus = AccountStatus.ACTIVE;
        this.failedAttempts = 0;
        this.createdAt = LocalDateTime.now();
    }

    // Full Parameterized Constructor
    public BankAccount(Long accountId, String accountNumber, String holderName, String pinHash,
                       BigDecimal balance, AccountStatus accountStatus, int failedAttempts,
                       LocalDateTime lockedUntil, LocalDateTime createdAt) {
        this.accountId = accountId;
        this.accountNumber = accountNumber;
        this.holderName = holderName;
        this.pinHash = pinHash;
        this.balance = (balance != null) ? balance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.accountStatus = (accountStatus != null) ? accountStatus : AccountStatus.ACTIVE;
        this.failedAttempts = failedAttempts;
        this.lockedUntil = lockedUntil;
        this.createdAt = (createdAt != null) ? createdAt : LocalDateTime.now();
    }

    // Business Methods demonstrating Encapsulation and Validation
    public synchronized boolean canWithdraw(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        return this.balance.compareTo(amount) >= 0;
    }

    public synchronized BigDecimal deposit(BigDecimal amount) throws InvalidAmountException {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Deposit amount must be strictly greater than zero.");
        }
        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_EVEN);
        this.balance = this.balance.add(scaledAmount);
        return this.balance;
    }

    public synchronized BigDecimal withdraw(BigDecimal amount) throws InsufficientBalanceException, InvalidAmountException {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Withdrawal amount must be strictly greater than zero.");
        }
        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_EVEN);
        if (!canWithdraw(scaledAmount)) {
            throw new InsufficientBalanceException(
                    "Insufficient funds. Requested: ₹" + scaledAmount + ", Available: ₹" + this.balance);
        }
        this.balance = this.balance.subtract(scaledAmount);
        return this.balance;
    }

    public boolean isLocked() {
        if (this.accountStatus == AccountStatus.LOCKED) {
            if (this.lockedUntil != null && LocalDateTime.now().isAfter(this.lockedUntil)) {
                return false; // Lock expired
            }
            return true;
        }
        return false;
    }

    public String getMaskedAccountNumber() {
        if (accountNumber == null || accountNumber.length() < 4) {
            return "****";
        }
        int len = accountNumber.length();
        String lastFour = accountNumber.substring(len - 4);
        return "•••• •••• " + lastFour;
    }

    // Getters and Setters
    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public void setAccountNumber(String accountNumber) {
        this.accountNumber = accountNumber;
    }

    public String getHolderName() {
        return holderName;
    }

    public void setHolderName(String holderName) {
        this.holderName = holderName;
    }

    public String getPinHash() {
        return pinHash;
    }

    public void setPinHash(String pinHash) {
        this.pinHash = pinHash;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = (balance != null) ? balance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public void setAccountStatus(AccountStatus accountStatus) {
        this.accountStatus = accountStatus;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public void setFailedAttempts(int failedAttempts) {
        this.failedAttempts = failedAttempts;
    }

    public LocalDateTime getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(LocalDateTime lockedUntil) {
        this.lockedUntil = lockedUntil;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getBaseCurrency() {
        return baseCurrency != null ? baseCurrency : "INR";
    }

    public void setBaseCurrency(String baseCurrency) {
        this.baseCurrency = (baseCurrency != null && !baseCurrency.isBlank()) ? baseCurrency : "INR";
    }

    @Override
    public String toString() {
        return "BankAccount{" +
                "accountId=" + accountId +
                ", accountNumber='" + getMaskedAccountNumber() + '\'' +
                ", holderName='" + holderName + '\'' +
                ", balance=" + balance +
                ", accountStatus=" + accountStatus +
                '}';
    }
}

