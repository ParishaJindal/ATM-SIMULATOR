package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Encapsulates financial activity aggregated for a specific calendar month.
 * Used for Chart 1 (Deposits vs Withdrawals) and Chart 2 (Monthly Account Activity).
 */
public class MonthlyTransactionSummary implements Serializable {
    private static final long serialVersionUID = 1L;

    private String yearMonth;   // "2026-10"
    private String monthLabel;  // "Oct 2026"
    private BigDecimal deposits;
    private BigDecimal withdrawals;
    private BigDecimal transfersSent;
    private BigDecimal transfersReceived;
    private BigDecimal netSavings;
    private long transactionCount;

    public MonthlyTransactionSummary() {
        this.deposits = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.withdrawals = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transfersSent = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transfersReceived = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.netSavings = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public MonthlyTransactionSummary(String yearMonth, String monthLabel,
                                    BigDecimal deposits, BigDecimal withdrawals,
                                    BigDecimal transfersSent, BigDecimal transfersReceived,
                                    long transactionCount) {
        this.yearMonth = yearMonth;
        this.monthLabel = monthLabel;
        this.deposits = (deposits != null) ? deposits.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.withdrawals = (withdrawals != null) ? withdrawals.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transfersSent = (transfersSent != null) ? transfersSent.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transfersReceived = (transfersReceived != null) ? transfersReceived.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transactionCount = transactionCount;

        // netSavings = (deposits + transfersReceived) - (withdrawals + transfersSent)
        BigDecimal inflow = this.deposits.add(this.transfersReceived);
        BigDecimal outflow = this.withdrawals.add(this.transfersSent);
        this.netSavings = inflow.subtract(outflow).setScale(2, RoundingMode.HALF_EVEN);
    }

    public String getYearMonth() {
        return yearMonth;
    }

    public void setYearMonth(String yearMonth) {
        this.yearMonth = yearMonth;
    }

    public String getMonthLabel() {
        return monthLabel;
    }

    public void setMonthLabel(String monthLabel) {
        this.monthLabel = monthLabel;
    }

    public BigDecimal getDeposits() {
        return deposits;
    }

    public void setDeposits(BigDecimal deposits) {
        this.deposits = (deposits != null) ? deposits.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getWithdrawals() {
        return withdrawals;
    }

    public void setWithdrawals(BigDecimal withdrawals) {
        this.withdrawals = (withdrawals != null) ? withdrawals.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getTransfersSent() {
        return transfersSent;
    }

    public void setTransfersSent(BigDecimal transfersSent) {
        this.transfersSent = (transfersSent != null) ? transfersSent.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getTransfersReceived() {
        return transfersReceived;
    }

    public void setTransfersReceived(BigDecimal transfersReceived) {
        this.transfersReceived = (transfersReceived != null) ? transfersReceived.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getNetSavings() {
        return netSavings;
    }

    public void setNetSavings(BigDecimal netSavings) {
        this.netSavings = (netSavings != null) ? netSavings.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public long getTransactionCount() {
        return transactionCount;
    }

    public void setTransactionCount(long transactionCount) {
        this.transactionCount = transactionCount;
    }
}

