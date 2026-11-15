package com.atm.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Domain entity representing an account-to-account funds transfer.
 */
public class Transfer implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long transferId;
    private String referenceNumber;
    private Long senderAccountId;
    private Long recipientAccountId;
    private BigDecimal amount;
    private String transferNote;
    private String status;
    private String idempotencyKey;
    private String currency = "INR";
    private LocalDateTime createdAt;

    public Transfer() {
        this.status = "COMPLETED";
        this.createdAt = LocalDateTime.now();
    }

    public Transfer(Long transferId, String referenceNumber, Long senderAccountId, Long recipientAccountId,
                    BigDecimal amount, String transferNote, String status, String idempotencyKey, LocalDateTime createdAt) {
        this.transferId = transferId;
        this.referenceNumber = referenceNumber;
        this.senderAccountId = senderAccountId;
        this.recipientAccountId = recipientAccountId;
        this.amount = amount;
        this.transferNote = transferNote;
        this.status = status;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
    }

    public Long getTransferId() {
        return transferId;
    }

    public void setTransferId(Long transferId) {
        this.transferId = transferId;
    }

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public void setReferenceNumber(String referenceNumber) {
        this.referenceNumber = referenceNumber;
    }

    public Long getSenderAccountId() {
        return senderAccountId;
    }

    public void setSenderAccountId(Long senderAccountId) {
        this.senderAccountId = senderAccountId;
    }

    public Long getRecipientAccountId() {
        return recipientAccountId;
    }

    public void setRecipientAccountId(Long recipientAccountId) {
        this.recipientAccountId = recipientAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getTransferNote() {
        return transferNote;
    }

    public void setTransferNote(String transferNote) {
        this.transferNote = transferNote;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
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

    public java.util.Map<String, Object> toMap() {
        java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("transferId", transferId);
        map.put("referenceNumber", referenceNumber);
        map.put("senderAccountId", senderAccountId);
        map.put("recipientAccountId", recipientAccountId);
        map.put("amount", amount);
        map.put("currency", getCurrency());
        map.put("transferNote", transferNote);
        map.put("status", status);
        map.put("idempotencyKey", idempotencyKey);
        map.put("createdAt", createdAt != null ? createdAt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
        return map;
    }
}
