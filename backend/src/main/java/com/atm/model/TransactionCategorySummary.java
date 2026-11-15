package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Encapsulates aggregate statistics for a specific transaction category
 * (Deposits, Withdrawals, Transfers Sent, Transfers Received).
 * Used for Chart 3 (Transaction Breakdown Doughnut).
 */
public class TransactionCategorySummary implements Serializable {
    private static final long serialVersionUID = 1L;

    private String categoryKey;     // "DEPOSIT", "WITHDRAWAL", "TRANSFER_SENT", "TRANSFER_RECEIVED"
    private String categoryLabel;   // "Deposits", "Withdrawals", "Transfers Sent", "Transfers Received"
    private long count;
    private BigDecimal totalAmount;
    private double percentage;      // e.g. 45.5%

    public TransactionCategorySummary() {
        this.totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public TransactionCategorySummary(String categoryKey, String categoryLabel, long count, BigDecimal totalAmount, double percentage) {
        this.categoryKey = categoryKey;
        this.categoryLabel = categoryLabel;
        this.count = count;
        this.totalAmount = (totalAmount != null) ? totalAmount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.percentage = percentage;
    }

    public String getCategoryKey() {
        return categoryKey;
    }

    public void setCategoryKey(String categoryKey) {
        this.categoryKey = categoryKey;
    }

    public String getCategoryLabel() {
        return categoryLabel;
    }

    public void setCategoryLabel(String categoryLabel) {
        this.categoryLabel = categoryLabel;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = (totalAmount != null) ? totalAmount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public double getPercentage() {
        return percentage;
    }

    public void setPercentage(double percentage) {
        this.percentage = percentage;
    }
}

