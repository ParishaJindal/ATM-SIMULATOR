package com.atm.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Concrete transaction subclass representing an account-to-account funds transfer.
 * Demonstrates: Inheritance (extends Transaction), Polymorphism (overriding applyToBalance), super keyword.
 */
public class TransferTransaction extends Transaction {
    private static final long serialVersionUID = 1L;

    public TransferTransaction() {
        super();
        this.transactionType = TransactionType.TRANSFER;
    }

    public TransferTransaction(Long transactionId, Long accountId, TransactionType type, BigDecimal amount,
                               BigDecimal balanceAfter, TransactionStatus status, LocalDateTime createdAt) {
        super(transactionId, accountId, type != null ? type : TransactionType.TRANSFER, amount, balanceAfter, status, createdAt);
    }

    public TransferTransaction(Long transactionId, String referenceNumber, Long accountId, TransactionType type, BigDecimal amount,
                               BigDecimal balanceAfter, TransactionStatus status, LocalDateTime createdAt) {
        super(transactionId, referenceNumber, accountId, type != null ? type : TransactionType.TRANSFER, amount, balanceAfter, status, createdAt);
    }

    public TransferTransaction(Long accountId, TransactionType type, BigDecimal amount, BigDecimal balanceAfter) {
        super(null, accountId, type != null ? type : TransactionType.TRANSFER, amount, balanceAfter, TransactionStatus.SUCCESS, LocalDateTime.now());
    }

    /**
     * Polymorphic implementation:
     * - TRANSFER_SENT or default TRANSFER decreases balance.
     * - TRANSFER_RECEIVED increases balance.
     */
    @Override
    public BigDecimal applyToBalance(BigDecimal currentBalance) {
        if (currentBalance == null) {
            currentBalance = BigDecimal.ZERO;
        }
        if (this.transactionType == TransactionType.TRANSFER_RECEIVED) {
            return currentBalance.add(this.amount).setScale(2, RoundingMode.HALF_EVEN);
        } else {
            return currentBalance.subtract(this.amount).setScale(2, RoundingMode.HALF_EVEN);
        }
    }
}
