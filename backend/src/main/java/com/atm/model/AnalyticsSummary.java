package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Domain entity / DTO encapsulating aggregated analytics metrics for an account
 * over a designated time interval.
 *
 * Demonstrates: Encapsulation, Immutability/Builders, BigDecimal precision,
 * and Java 21 Record/POJO conventions.
 */
public class AnalyticsSummary implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long accountId;
    private String accountNumber;
    private String holderName;
    private BigDecimal currentBalance;

    private LocalDate startDate;
    private LocalDate endDate;
    private String periodLabel;

    private BigDecimal totalDeposits;
    private BigDecimal totalWithdrawals;
    private BigDecimal transfersSent;
    private BigDecimal transfersReceived;
    private BigDecimal netFlow;

    private long totalTransactions;
    private long depositCount;
    private long withdrawalCount;
    private long transferSentCount;
    private long transferReceivedCount;

    public AnalyticsSummary() {
        this.totalDeposits = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.totalWithdrawals = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transfersSent = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.transfersReceived = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.netFlow = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.currentBalance = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    // Getters and Setters
    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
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

    public BigDecimal getCurrentBalance() {
        return currentBalance;
    }

    public void setCurrentBalance(BigDecimal currentBalance) {
        this.currentBalance = (currentBalance != null)
                ? currentBalance.setScale(2, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getPeriodLabel() {
        return periodLabel;
    }

    public void setPeriodLabel(String periodLabel) {
        this.periodLabel = periodLabel;
    }

    public BigDecimal getTotalDeposits() {
        return totalDeposits;
    }

    public void setTotalDeposits(BigDecimal totalDeposits) {
        this.totalDeposits = (totalDeposits != null)
                ? totalDeposits.setScale(2, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getTotalWithdrawals() {
        return totalWithdrawals;
    }

    public void setTotalWithdrawals(BigDecimal totalWithdrawals) {
        this.totalWithdrawals = (totalWithdrawals != null)
                ? totalWithdrawals.setScale(2, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getTransfersSent() {
        return transfersSent;
    }

    public void setTransfersSent(BigDecimal transfersSent) {
        this.transfersSent = (transfersSent != null)
                ? transfersSent.setScale(2, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getTransfersReceived() {
        return transfersReceived;
    }

    public void setTransfersReceived(BigDecimal transfersReceived) {
        this.transfersReceived = (transfersReceived != null)
                ? transfersReceived.setScale(2, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getNetFlow() {
        return netFlow;
    }

    public void setNetFlow(BigDecimal netFlow) {
        this.netFlow = (netFlow != null)
                ? netFlow.setScale(2, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public long getTotalTransactions() {
        return totalTransactions;
    }

    public void setTotalTransactions(long totalTransactions) {
        this.totalTransactions = totalTransactions;
    }

    public long getDepositCount() {
        return depositCount;
    }

    public void setDepositCount(long depositCount) {
        this.depositCount = depositCount;
    }

    public long getWithdrawalCount() {
        return withdrawalCount;
    }

    public void setWithdrawalCount(long withdrawalCount) {
        this.withdrawalCount = withdrawalCount;
    }

    public long getTransferSentCount() {
        return transferSentCount;
    }

    public void setTransferSentCount(long transferSentCount) {
        this.transferSentCount = transferSentCount;
    }

    public long getTransferReceivedCount() {
        return transferReceivedCount;
    }

    public void setTransferReceivedCount(long transferReceivedCount) {
        this.transferReceivedCount = transferReceivedCount;
    }
}

