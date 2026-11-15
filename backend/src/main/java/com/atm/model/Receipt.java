package com.atm.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Encapsulates full receipt information for completed banking transactions
 * (Deposits, Withdrawals, and Account-to-Account Transfers).
 * Ensures sensitive data is masked and never exposes raw credentials, PINs, or unmasked numbers.
 */
public class Receipt {

    private String referenceNumber;
    private String transactionType; // DEPOSIT, WITHDRAWAL, TRANSFER
    private String status;          // SUCCESSFUL, COMPLETED
    private String transactionDate; // "05 November 2026"
    private String transactionTime; // "06:30 PM"
    private LocalDateTime rawTimestamp;

    // Account Holder details
    private String accountHolder;       // "A**** J******"
    private String maskedAccountNumber; // "•••• 6789"
    private BigDecimal amount;
    private String formattedAmount;     // "5,000.00"
    private BigDecimal balanceAfter;
    private String formattedBalanceAfter; // "25,500.00"
    private String currency = "INR";
    private String currencySymbol = "₹";

    // Transfer-specific fields
    private String senderMaskedAccount;
    private String senderMaskedName;
    private String recipientMaskedAccount;
    private String recipientMaskedName;
    private String transferNote;
    private Boolean isSender;

    // Bank Branding & Disclaimers
    private String bankName = "VaultX";
    private String systemName = "ATM Simulation System";
    private String footerMessage = "Thank you for using VaultX.";
    private String simulationNotice = "VaultX is an educational banking simulation. No real money is transferred.";

    public Receipt() {}

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public void setReferenceNumber(String referenceNumber) {
        this.referenceNumber = referenceNumber;
    }

    public String getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(String transactionType) {
        this.transactionType = transactionType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getTransactionDate() {
        return transactionDate;
    }

    public void setTransactionDate(String transactionDate) {
        this.transactionDate = transactionDate;
    }

    public String getTransactionTime() {
        return transactionTime;
    }

    public void setTransactionTime(String transactionTime) {
        this.transactionTime = transactionTime;
    }

    public LocalDateTime getRawTimestamp() {
        return rawTimestamp;
    }

    public void setRawTimestamp(LocalDateTime rawTimestamp) {
        this.rawTimestamp = rawTimestamp;
    }

    public String getAccountHolder() {
        return accountHolder;
    }

    public void setAccountHolder(String accountHolder) {
        this.accountHolder = accountHolder;
    }

    public String getMaskedAccountNumber() {
        return maskedAccountNumber;
    }

    public void setMaskedAccountNumber(String maskedAccountNumber) {
        this.maskedAccountNumber = maskedAccountNumber;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getFormattedAmount() {
        return formattedAmount;
    }

    public void setFormattedAmount(String formattedAmount) {
        this.formattedAmount = formattedAmount;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public void setBalanceAfter(BigDecimal balanceAfter) {
        this.balanceAfter = balanceAfter;
    }

    public String getFormattedBalanceAfter() {
        return formattedBalanceAfter;
    }

    public void setFormattedBalanceAfter(String formattedBalanceAfter) {
        this.formattedBalanceAfter = formattedBalanceAfter;
    }

    public String getSenderMaskedAccount() {
        return senderMaskedAccount;
    }

    public void setSenderMaskedAccount(String senderMaskedAccount) {
        this.senderMaskedAccount = senderMaskedAccount;
    }

    public String getSenderMaskedName() {
        return senderMaskedName;
    }

    public void setSenderMaskedName(String senderMaskedName) {
        this.senderMaskedName = senderMaskedName;
    }

    public String getRecipientMaskedAccount() {
        return recipientMaskedAccount;
    }

    public void setRecipientMaskedAccount(String recipientMaskedAccount) {
        this.recipientMaskedAccount = recipientMaskedAccount;
    }

    public String getRecipientMaskedName() {
        return recipientMaskedName;
    }

    public void setRecipientMaskedName(String recipientMaskedName) {
        this.recipientMaskedName = recipientMaskedName;
    }

    public String getTransferNote() {
        return transferNote;
    }

    public void setTransferNote(String transferNote) {
        this.transferNote = transferNote;
    }

    public Boolean getIsSender() {
        return isSender;
    }

    public void setIsSender(Boolean isSender) {
        this.isSender = isSender;
    }

    public String getBankName() {
        return bankName;
    }

    public void setBankName(String bankName) {
        this.bankName = bankName;
    }

    public String getSystemName() {
        return systemName;
    }

    public void setSystemName(String systemName) {
        this.systemName = systemName;
    }

    public String getFooterMessage() {
        return footerMessage;
    }

    public void setFooterMessage(String footerMessage) {
        this.footerMessage = footerMessage;
    }

    public String getCurrency() {
        return currency != null ? currency : "INR";
    }

    public void setCurrency(String currency) {
        this.currency = (currency != null && !currency.isBlank()) ? currency.toUpperCase() : "INR";
    }

    public String getCurrencySymbol() {
        return currencySymbol != null ? currencySymbol : "₹";
    }

    public void setCurrencySymbol(String currencySymbol) {
        this.currencySymbol = currencySymbol;
    }

    public String getSimulationNotice() {
        return simulationNotice;
    }

    public void setSimulationNotice(String simulationNotice) {
        this.simulationNotice = simulationNotice;
    }
}

