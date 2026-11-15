package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Value object representing a finalized transfer confirmation receipt.
 */
public class TransferReceipt implements Serializable {
    private static final long serialVersionUID = 1L;

    private String referenceNumber;
    private String timestamp;
    private String senderAccountNumber;
    private String senderName;
    private String recipientAccountNumber;
    private String recipientName;
    private BigDecimal amount;
    private BigDecimal fee;
    private BigDecimal totalDebit;
    private String note;
    private BigDecimal updatedBalance;
    private String status;

    public TransferReceipt() {
        this.fee = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.status = "SUCCESS";
    }

    public TransferReceipt(String referenceNumber, String timestamp, String senderAccountNumber,
                           String senderName, String recipientAccountNumber, String recipientName,
                           BigDecimal amount, BigDecimal fee, BigDecimal totalDebit,
                           String note, BigDecimal updatedBalance, String status) {
        this.referenceNumber = referenceNumber;
        this.timestamp = timestamp;
        this.senderAccountNumber = senderAccountNumber;
        this.senderName = senderName;
        this.recipientAccountNumber = recipientAccountNumber;
        this.recipientName = recipientName;
        this.amount = amount != null ? amount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.fee = fee != null ? fee.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.totalDebit = totalDebit != null ? totalDebit.setScale(2, RoundingMode.HALF_EVEN) : this.amount;
        this.note = note;
        this.updatedBalance = updatedBalance != null ? updatedBalance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        this.status = status != null ? status : "SUCCESS";
    }

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public void setReferenceNumber(String referenceNumber) {
        this.referenceNumber = referenceNumber;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }

    public String getSenderAccountNumber() {
        return senderAccountNumber;
    }

    public void setSenderAccountNumber(String senderAccountNumber) {
        this.senderAccountNumber = senderAccountNumber;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getRecipientAccountNumber() {
        return recipientAccountNumber;
    }

    public void setRecipientAccountNumber(String recipientAccountNumber) {
        this.recipientAccountNumber = recipientAccountNumber;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public void setRecipientName(String recipientName) {
        this.recipientName = recipientName;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount != null ? amount.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getFee() {
        return fee;
    }

    public void setFee(BigDecimal fee) {
        this.fee = fee != null ? fee.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getTotalDebit() {
        return totalDebit;
    }

    public void setTotalDebit(BigDecimal totalDebit) {
        this.totalDebit = totalDebit != null ? totalDebit.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public BigDecimal getUpdatedBalance() {
        return updatedBalance;
    }

    public void setUpdatedBalance(BigDecimal updatedBalance) {
        this.updatedBalance = updatedBalance != null ? updatedBalance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public java.util.Map<String, Object> toMap() {
        java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("referenceNumber", referenceNumber);
        map.put("timestamp", timestamp);
        map.put("senderAccountNumber", senderAccountNumber);
        map.put("senderName", senderName);
        map.put("recipientAccountNumber", recipientAccountNumber);
        map.put("recipientName", recipientName);
        map.put("amount", amount);
        map.put("fee", fee);
        map.put("totalDebit", totalDebit);
        map.put("note", note);
        map.put("updatedBalance", updatedBalance);
        map.put("status", status);
        return map;
    }
}
