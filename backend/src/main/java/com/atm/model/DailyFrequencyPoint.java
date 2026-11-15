package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Model class representing activity count and volume for a single day.
 * Used for Chart 5 (Transaction Frequency).
 */
public class DailyFrequencyPoint implements Serializable {
    private static final long serialVersionUID = 1L;

    private LocalDate date;
    private String dateLabel;       // e.g. "05 Nov"
    private long totalCount;
    private long depositCount;
    private long withdrawalCount;
    private long transferCount;
    private BigDecimal volume;

    public DailyFrequencyPoint() {
        this.volume = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public DailyFrequencyPoint(LocalDate date, String dateLabel, long totalCount,
                               long depositCount, long withdrawalCount, long transferCount,
                               BigDecimal volume) {
        this.date = date;
        this.dateLabel = dateLabel;
        this.totalCount = totalCount;
        this.depositCount = depositCount;
        this.withdrawalCount = withdrawalCount;
        this.transferCount = transferCount;
        this.volume = (volume != null) ? volume.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public String getDateLabel() {
        return dateLabel;
    }

    public void setDateLabel(String dateLabel) {
        this.dateLabel = dateLabel;
    }

    public long getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(long totalCount) {
        this.totalCount = totalCount;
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

    public long getTransferCount() {
        return transferCount;
    }

    public void setTransferCount(long transferCount) {
        this.transferCount = transferCount;
    }

    public BigDecimal getVolume() {
        return volume;
    }

    public void setVolume(BigDecimal volume) {
        this.volume = (volume != null) ? volume.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }
}

