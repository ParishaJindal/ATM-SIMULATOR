package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Abstract base class for all ATM transactions.
 * Demonstrates: Abstraction, Inheritance, Polymorphism, Constructors, 'this' keyword.
 */
public abstract class Transaction implements Serializable {
    private static final long serialVersionUID = 1L;

    // Protected fields accessible to derived classes
    protected Long transactionId;
    protected String referenceNumber;
    protected Long accountId;
    protected TransactionType transactionType;
    protected BigDecimal amount;
    protected BigDecimal balanceAfter;
    protected TransactionStatus status;
    protected String currency = "INR";
    protected LocalDateTime createdAt;

    // Default Constructor
    public Transaction() {
        this.status = TransactionStatus.SUCCESS;
        this.createdAt = LocalDateTime.now();
    }

    // Parameterized Constructor
    public Transaction(Long transactionId, Long accountId, TransactionType transactionType,
                       BigDecimal amount, BigDecimal balanceAfter, TransactionStatus status,
                       LocalDateTime createdAt) {
        this(transactionId, null, accountId, transactionType, amount, balanceAfter, status, createdAt);
    }

    public Transaction(Long transactionId, String referenceNumber, Long accountId, TransactionType transactionType,
                       BigDecimal amount, BigDecimal balanceAfter, TransactionStatus status,
                       LocalDateTime createdAt) {
        this.transactionId = transactionId;
        this.referenceNumber = referenceNumber;
        this.accountId = accountId;
        this.transactionType = transactionType;
        this.amount = (amount != null) ? amount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.balanceAfter = (balanceAfter != null) ? balanceAfter.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.status = (status != null) ? status : TransactionStatus.SUCCESS;
        this.createdAt = (createdAt != null) ? createdAt : LocalDateTime.now();
    }

    /**
     * Polymorphic abstract method: Subclasses define how they mathematically alter the account balance.
     * Demonstrates Polymorphism and Dynamic Binding.
     *
     * @param currentBalance The account balance prior to transaction.
     * @return The updated balance after applying the transaction.
     */
    public abstract BigDecimal applyToBalance(BigDecimal currentBalance);

    // Getters and Setters (Encapsulation)
    public Long getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(Long transactionId) {
        this.transactionId = transactionId;
    }

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public void setReferenceNumber(String referenceNumber) {
        this.referenceNumber = referenceNumber;
    }

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(TransactionType transactionType) {
        this.transactionType = transactionType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = (amount != null) ? amount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public void setBalanceAfter(BigDecimal balanceAfter) {
        this.balanceAfter = (balanceAfter != null) ? balanceAfter.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public void setStatus(TransactionStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getCurrency() {
        return currency != null ? currency : "INR";
    }

    public void setCurrency(String currency) {
        this.currency = (currency != null && !currency.isBlank()) ? currency.toUpperCase() : "INR";
    }

    @Override
    public String toString() {
        return "Transaction{" +
                "transactionId=" + transactionId +
                ", accountId=" + accountId +
                ", type=" + transactionType +
                ", amount=" + amount +
                ", balanceAfter=" + balanceAfter +
                ", status=" + status +
                ", createdAt=" + createdAt +
                '}';
    }
}

