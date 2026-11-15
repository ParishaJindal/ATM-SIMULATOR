package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Model class representing a single point along the account balance chronological trend.
 * Used for Chart 4 (Account Balance Trend Line/Area Chart).
 */
public class BalanceTrendPoint implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long transactionId;
    private LocalDateTime timestamp;
    private String dateLabel;       // e.g. "05 Nov 14:30"
    private BigDecimal balance;     // Running balance at this point
    private BigDecimal amount;      // Transaction amount
    private String transactionType; // "DEPOSIT", "WITHDRAWAL", etc.
    private String description;

    public BalanceTrendPoint() {
        this.balance = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.amount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BalanceTrendPoint(Long transactionId, LocalDateTime timestamp, String dateLabel,
                             BigDecimal balance, BigDecimal amount, String transactionType, String description) {
        this.transactionId = transactionId;
        this.timestamp = timestamp;
        this.dateLabel = dateLabel;
        this.balance = (balance != null) ? balance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.amount = (amount != null) ? amount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transactionType = transactionType;
        this.description = description;
    }

    public Long getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(Long transactionId) {
        this.transactionId = transactionId;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    public String getDateLabel() {
        return dateLabel;
    }

    public void setDateLabel(String dateLabel) {
        this.dateLabel = dateLabel;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = (balance != null) ? balance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = (amount != null) ? amount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public String getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(String transactionType) {
        this.transactionType = transactionType;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}

