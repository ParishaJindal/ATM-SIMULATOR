package com.atm.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Concrete transaction subclass representing a funds deposit.
 * Demonstrates: Inheritance (extends Transaction), Polymorphism (overriding applyToBalance), super keyword.
 */
public class DepositTransaction extends Transaction {
    private static final long serialVersionUID = 1L;

    public DepositTransaction() {
        super();
        this.transactionType = TransactionType.DEPOSIT;
    }

    public DepositTransaction(Long transactionId, Long accountId, BigDecimal amount,
                              BigDecimal balanceAfter, TransactionStatus status, LocalDateTime createdAt) {
        super(transactionId, accountId, TransactionType.DEPOSIT, amount, balanceAfter, status, createdAt);
    }

    public DepositTransaction(Long transactionId, String referenceNumber, Long accountId, BigDecimal amount,
                              BigDecimal balanceAfter, TransactionStatus status, LocalDateTime createdAt) {
        super(transactionId, referenceNumber, accountId, TransactionType.DEPOSIT, amount, balanceAfter, status, createdAt);
    }

    public DepositTransaction(Long accountId, BigDecimal amount, BigDecimal balanceAfter) {
        super(null, accountId, TransactionType.DEPOSIT, amount, balanceAfter, TransactionStatus.SUCCESS, LocalDateTime.now());
    }

    /**
     * Polymorphic implementation: Deposits increment the existing balance.
     */
    @Override
    public BigDecimal applyToBalance(BigDecimal currentBalance) {
        if (currentBalance == null) {
            currentBalance = BigDecimal.ZERO;
        }
        return currentBalance.add(this.amount).setScale(2, RoundingMode.HALF_EVEN);
    }
}

