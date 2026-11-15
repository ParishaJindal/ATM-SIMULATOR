package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.DepositTransaction;
import com.atm.model.Transaction;
import com.atm.model.TransactionStatus;
import com.atm.model.TransactionType;
import com.atm.model.TransferTransaction;
import com.atm.model.WithdrawalTransaction;

import java.math.BigDecimal;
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
 * Repository providing strictly READ-ONLY data access for banking analytics.
 * Guarantees zero side-effects on account balances and ledger integrity.
 *
 * Demonstrates: JDBC PreparedStatement, Parameterized SQL Queries,
 * Date filtering, and Polymorphic Mapping.
 */
public class AnalyticsRepository {

    /**
     * Retrieves all completed transactions for an account within a date interval,
     * ordered chronologically ascending for analytical time-series computations.
     * Excludes failed, cancelled, or pending transactions.
     */
    public List<Transaction> findCompletedByAccountAndDateRange(Long accountId,
                                                               LocalDateTime startDateTime,
                                                               LocalDateTime endDateTime) throws SQLException {
        List<Transaction> list = new ArrayList<>();
        // Query completed transactions strictly belonging to this account within the window
        String sql = """
            SELECT * FROM transactions
            WHERE account_id = ?
              AND status = 'SUCCESS'
            ORDER BY created_at ASC, transaction_id ASC
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, accountId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Transaction tx = mapResultSetToTransaction(rs);
                    LocalDateTime txTime = tx.getCreatedAt();
                    if (txTime != null) {
                        // Apply in-memory interval boundary check for 100% database engine compatibility (MySQL/SQLite)
                        if (startDateTime != null && txTime.isBefore(startDateTime)) {
                            continue;
                        }
                        if (endDateTime != null && txTime.isAfter(endDateTime)) {
                            continue;
                        }
                    }
                    list.add(tx);
                }
            }
        }
        return list;
    }

    /**
     * Retrieves all historical completed transactions for an account ordered chronologically.
     */
    public List<Transaction> findAllCompletedChronological(Long accountId) throws SQLException {
        List<Transaction> list = new ArrayList<>();
        String sql = """
            SELECT * FROM transactions
            WHERE account_id = ?
              AND status = 'SUCCESS'
            ORDER BY created_at ASC, transaction_id ASC
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, accountId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSetToTransaction(rs));
                }
            }
        }
        return list;
    }

    /**
     * Finds the latest running balance before a given timestamp to determine opening balance.
     */
    public Optional<BigDecimal> findBalanceBefore(Long accountId, LocalDateTime dateTime) throws SQLException {
        String sql = """
            SELECT balance_after, created_at FROM transactions
            WHERE account_id = ?
              AND status = 'SUCCESS'
            ORDER BY created_at DESC, transaction_id DESC
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, accountId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDateTime created = parseTimestamp(rs, "created_at");
                    if (created != null && dateTime != null && created.isBefore(dateTime)) {
                        return Optional.ofNullable(rs.getBigDecimal("balance_after"));
                    }
                }
            }
        }
        return Optional.empty();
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

        if (type == TransactionType.DEPOSIT) {
            return new DepositTransaction(id, accountId, amount, balanceAfter, status, createdAt);
        } else if (type == TransactionType.TRANSFER_SENT || type == TransactionType.TRANSFER_RECEIVED || type == TransactionType.TRANSFER) {
            return new TransferTransaction(id, accountId, type, amount, balanceAfter, status, createdAt);
        } else {
            return new WithdrawalTransaction(id, accountId, amount, balanceAfter, status, createdAt);
        }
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

