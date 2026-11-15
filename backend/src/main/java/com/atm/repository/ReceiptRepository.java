package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.DepositTransaction;
import com.atm.model.Transaction;
import com.atm.model.TransactionStatus;
import com.atm.model.TransactionType;
import com.atm.model.Transfer;
import com.atm.model.TransferTransaction;
import com.atm.model.WithdrawalTransaction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Repository responsible for reading committed transactions and transfers
 * for digital receipt rendering.
 * All queries are strictly read-only and use PreparedStatement parameter binding.
 */
public class ReceiptRepository {

    /**
     * Looks up a committed transaction by its unique reference number.
     */
    public Optional<Transaction> findTransactionByReference(String referenceNumber) throws SQLException {
        if (referenceNumber == null || referenceNumber.trim().isEmpty()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM transactions WHERE reference_number = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, referenceNumber.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransaction(rs));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Looks up an account-to-account transfer by its unique reference number.
     */
    public Optional<Transfer> findTransferByReference(String referenceNumber) throws SQLException {
        if (referenceNumber == null || referenceNumber.trim().isEmpty()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM transfers WHERE reference_number = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, referenceNumber.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransfer(rs));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Finds the corresponding transfer for a transfer transaction entry.
     */
    public Optional<Transfer> findTransferForTransaction(Transaction tx) throws SQLException {
        if (tx == null) return Optional.empty();

        // 1. First check if tx.referenceNumber matches a transfer directly or with suffix stripped
        String ref = tx.getReferenceNumber();
        if (ref != null) {
            String strippedRef = ref.replace("-S", "").replace("-R", "");
            Optional<Transfer> byRef = findTransferByReference(strippedRef);
            if (byRef.isPresent()) return byRef;
        }

        // 2. Fallback: match by account and amount ordered by closest created_at
        String sql = """
            SELECT * FROM transfers
            WHERE (sender_account_id = ? OR recipient_account_id = ?)
              AND amount = ?
            ORDER BY created_at DESC
            LIMIT 1
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tx.getAccountId());
            ps.setLong(2, tx.getAccountId());
            ps.setBigDecimal(3, tx.getAmount().setScale(2, RoundingMode.HALF_EVEN));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransfer(rs));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Finds historical transactions for an account that have valid reference numbers.
     */
    public List<Transaction> findRecentReceiptTransactionsByAccountId(Long accountId, int limit) throws SQLException {
        List<Transaction> list = new ArrayList<>();
        String sql = """
            SELECT * FROM transactions
            WHERE account_id = ? AND status = 'SUCCESS'
            ORDER BY created_at DESC, transaction_id DESC
            LIMIT ?
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, accountId);
            ps.setInt(2, limit > 0 ? limit : 20);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSetToTransaction(rs));
                }
            }
        }
        return list;
    }

    private Transaction mapResultSetToTransaction(ResultSet rs) throws SQLException {
        Long id = rs.getLong("transaction_id");
        Long accountId = rs.getLong("account_id");
        String typeStr = rs.getString("transaction_type");
        BigDecimal amount = rs.getBigDecimal("amount");
        BigDecimal balanceAfter = rs.getBigDecimal("balance_after");
        String statusStr = rs.getString("status");

        LocalDateTime createdAt = parseTimestamp(rs, "created_at");
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        TransactionType type = TransactionType.fromString(typeStr);
        TransactionStatus status = TransactionStatus.fromString(statusStr);

        Transaction tx;
        if (type == TransactionType.DEPOSIT) {
            tx = new DepositTransaction(id, accountId, amount, balanceAfter, status, createdAt);
        } else if (type == TransactionType.TRANSFER_SENT || type == TransactionType.TRANSFER_RECEIVED || type == TransactionType.TRANSFER) {
            tx = new TransferTransaction(id, accountId, type, amount, balanceAfter, status, createdAt);
        } else {
            tx = new WithdrawalTransaction(id, accountId, amount, balanceAfter, status, createdAt);
        }

        String ref = null;
        try {
            ref = rs.getString("reference_number");
        } catch (SQLException ignored) {}

        if (ref == null || ref.isBlank()) {
            String datePart = createdAt.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
            ref = String.format("VX-%s-%06d", datePart, id != null ? id : 1L);
        }
        tx.setReferenceNumber(ref);

        String curr = "INR";
        try {
            String c = rs.getString("currency");
            if (c != null && !c.isBlank()) curr = c;
        } catch (SQLException ignored) {}
        tx.setCurrency(curr);

        return tx;
    }

    private Transfer mapResultSetToTransfer(ResultSet rs) throws SQLException {
        Transfer t = new Transfer();
        t.setTransferId(rs.getLong("transfer_id"));
        t.setReferenceNumber(rs.getString("reference_number"));
        t.setSenderAccountId(rs.getLong("sender_account_id"));
        t.setRecipientAccountId(rs.getLong("recipient_account_id"));
        BigDecimal amt = rs.getBigDecimal("amount");
        t.setAmount(amt != null ? amt.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN));
        t.setTransferNote(rs.getString("transfer_note"));
        t.setStatus(rs.getString("status"));
        t.setIdempotencyKey(rs.getString("idempotency_key"));

        String curr = "INR";
        try {
            String c = rs.getString("currency");
            if (c != null && !c.isBlank()) curr = c;
        } catch (SQLException ignored) {}
        t.setCurrency(curr);

        LocalDateTime createdAt = parseTimestamp(rs, "created_at");
        t.setCreatedAt(createdAt != null ? createdAt : LocalDateTime.now());
        return t;
    }

    private LocalDateTime parseTimestamp(ResultSet rs, String colName) {
        try {
            String str = rs.getString(colName);
            if (str == null || str.trim().isEmpty() || "null".equalsIgnoreCase(str.trim())) {
                return null;
            }
            str = str.trim();
            if (str.matches("^\\d+$")) {
                long epoch = Long.parseLong(str);
                return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epoch), java.time.ZoneId.systemDefault());
            }
            if (str.contains("T")) {
                return LocalDateTime.parse(str.replace("Z", ""));
            }
            if (str.length() >= 19) {
                return LocalDateTime.parse(str.substring(0, 19).replace(" ", "T"));
            }
        } catch (Exception ignored) {}
        try {
            Timestamp ts = rs.getTimestamp(colName);
            if (ts != null) return ts.toLocalDateTime();
        } catch (Exception ignored) {}
        return null;
    }
}

