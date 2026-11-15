package com.atm.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Concrete transaction subclass representing a cash withdrawal.
 * Demonstrates: Inheritance (extends Transaction), Polymorphism (overriding applyToBalance), super keyword.
 */
public class WithdrawalTransaction extends Transaction {
    private static final long serialVersionUID = 1L;

    public WithdrawalTransaction() {
        super();
        this.transactionType = TransactionType.WITHDRAWAL;
    }

    public WithdrawalTransaction(Long transactionId, Long accountId, BigDecimal amount,
                                 BigDecimal balanceAfter, TransactionStatus status, LocalDateTime createdAt) {
        super(transactionId, accountId, TransactionType.WITHDRAWAL, amount, balanceAfter, status, createdAt);
    }

    public WithdrawalTransaction(Long transactionId, String referenceNumber, Long accountId, BigDecimal amount,
                                 BigDecimal balanceAfter, TransactionStatus status, LocalDateTime createdAt) {
        super(transactionId, referenceNumber, accountId, TransactionType.WITHDRAWAL, amount, balanceAfter, status, createdAt);
    }

    public WithdrawalTransaction(Long accountId, BigDecimal amount, BigDecimal balanceAfter) {
        super(null, accountId, TransactionType.WITHDRAWAL, amount, balanceAfter, TransactionStatus.SUCCESS, LocalDateTime.now());
    }

    /**
     * Polymorphic implementation: Withdrawals decrement the existing balance.
     */
    @Override
    public BigDecimal applyToBalance(BigDecimal currentBalance) {
        if (currentBalance == null) {
            currentBalance = BigDecimal.ZERO;
        }
        return currentBalance.subtract(this.amount).setScale(2, RoundingMode.HALF_EVEN);
    }
}
