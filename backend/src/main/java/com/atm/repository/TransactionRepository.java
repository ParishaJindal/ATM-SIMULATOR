package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.DepositTransaction;
import com.atm.model.Transaction;
import com.atm.model.TransactionStatus;
import com.atm.model.TransactionType;
import com.atm.model.TransferTransaction;
import com.atm.model.WithdrawalTransaction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Transaction Repository implementation handling audit persistence.
 * Demonstrates: Generic Repository implementation, Polymorphic Entity Instantiation,
 * JDBC PreparedStatements, Transaction Support.
 */
public class TransactionRepository implements Repository<Transaction, Long> {

    @Override
    public Transaction save(Transaction transaction) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return saveWithConnection(conn, transaction);
        }
    }

    /**
     * Saves a transaction record within an active database transaction.
     */
    public Transaction saveWithConnection(Connection conn, Transaction tx) throws SQLException {
        LocalDateTime now = (tx.getCreatedAt() != null) ? tx.getCreatedAt() : LocalDateTime.now();
        String timestampStr = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));

        String ref = tx.getReferenceNumber();
        if (ref == null || ref.isBlank()) {
            // Temporary unique placeholder before auto-generated ID is obtained
            ref = "TMP-" + System.currentTimeMillis() + "-" + java.util.concurrent.ThreadLocalRandom.current().nextInt(10000, 99999);
        }

        String sql = """
            INSERT INTO transactions (account_id, transaction_type, amount, balance_after, status, created_at, reference_number, currency)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, tx.getAccountId());
            ps.setString(2, tx.getTransactionType().name());
            ps.setBigDecimal(3, tx.getAmount().setScale(2, RoundingMode.HALF_EVEN));
            ps.setBigDecimal(4, tx.getBalanceAfter().setScale(2, RoundingMode.HALF_EVEN));
            ps.setString(5, tx.getStatus().name());
            ps.setString(6, timestampStr);
            ps.setString(7, ref);
            ps.setString(8, tx.getCurrency() != null ? tx.getCurrency() : "INR");

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    tx.setTransactionId(rs.getLong(1));
                }
            }
        }

        // Standardize reference number to VX-YYYYMMDD-XXXXXX if it was a temporary placeholder
        if (ref.startsWith("TMP-") && tx.getTransactionId() != null) {
            String datePart = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
            String finalRef = String.format("VX-%s-%06d", datePart, tx.getTransactionId());
            tx.setReferenceNumber(finalRef);

            String updateSql = "UPDATE transactions SET reference_number = ? WHERE transaction_id = ?";
            try (PreparedStatement psUpdate = conn.prepareStatement(updateSql)) {
                psUpdate.setString(1, finalRef);
                psUpdate.setLong(2, tx.getTransactionId());
                psUpdate.executeUpdate();
            }
        } else {
            tx.setReferenceNumber(ref);
        }

        return tx;
    }

    public Optional<Transaction> findByReferenceNumber(String referenceNumber) throws SQLException {
        if (referenceNumber == null || referenceNumber.isBlank()) {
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

    public Optional<Transaction> findByReferenceNumberWithConnection(Connection conn, String referenceNumber) throws SQLException {
        if (referenceNumber == null || referenceNumber.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM transactions WHERE reference_number = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, referenceNumber.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransaction(rs));
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public Optional<Transaction> findById(Long id) throws SQLException {
        String sql = "SELECT * FROM transactions WHERE transaction_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransaction(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<Transaction> findByAccountId(Long accountId) throws SQLException {
        List<Transaction> list = new ArrayList<>();
        String sql = "SELECT * FROM transactions WHERE account_id = ? ORDER BY created_at DESC, transaction_id DESC";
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

    @Override
    public List<Transaction> findAll() throws SQLException {
        List<Transaction> list = new ArrayList<>();
        String sql = "SELECT * FROM transactions ORDER BY created_at DESC, transaction_id DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                list.add(mapResultSetToTransaction(rs));
            }
        }
        return list;
    }

    @Override
    public void update(Transaction entity) throws SQLException {
        String sql = "UPDATE transactions SET status = ? WHERE transaction_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, entity.getStatus().name());
            ps.setLong(2, entity.getTransactionId());
            ps.executeUpdate();
        }
    }

    @Override
    public boolean delete(Long id) throws SQLException {
        String sql = "DELETE FROM transactions WHERE transaction_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Polymorphic Factory Method: Instantiates DepositTransaction or WithdrawalTransaction
     * based on the stored transaction_type column.
     * Demonstrates: Factory pattern, Polymorphism, Subtyping.
     */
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
