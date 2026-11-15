package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.Transfer;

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
 * Repository for managing account-to-account transfer entities in the database.
 */
public class TransferRepository implements Repository<Transfer, Long> {

    @Override
    public Transfer save(Transfer transfer) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return saveWithConnection(conn, transfer);
        }
    }

    public Transfer saveWithConnection(Connection conn, Transfer transfer) throws SQLException {
        String sql = """
            INSERT INTO transfers (reference_number, sender_account_id, recipient_account_id, amount, transfer_note, status, idempotency_key, created_at, currency)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            LocalDateTime now = transfer.getCreatedAt() != null ? transfer.getCreatedAt() : LocalDateTime.now();
            String timestampStr = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));

            ps.setString(1, transfer.getReferenceNumber());
            ps.setLong(2, transfer.getSenderAccountId());
            ps.setLong(3, transfer.getRecipientAccountId());
            ps.setBigDecimal(4, transfer.getAmount().setScale(2, RoundingMode.HALF_EVEN));
            ps.setString(5, transfer.getTransferNote());
            ps.setString(6, transfer.getStatus() != null ? transfer.getStatus() : "COMPLETED");
            ps.setString(7, transfer.getIdempotencyKey());
            ps.setString(8, timestampStr);
            ps.setString(9, transfer.getCurrency() != null ? transfer.getCurrency() : "INR");

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    transfer.setTransferId(rs.getLong(1));
                }
            }
        }
        return transfer;
    }

    @Override
    public Optional<Transfer> findById(Long id) throws SQLException {
        String sql = "SELECT * FROM transfers WHERE transfer_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransfer(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<Transfer> findByReferenceNumber(String ref) throws SQLException {
        if (ref == null || ref.trim().isEmpty()) return Optional.empty();
        String sql = "SELECT * FROM transfers WHERE reference_number = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ref.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransfer(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<Transfer> findByIdempotencyKey(String key) throws SQLException {
        if (key == null || key.trim().isEmpty()) return Optional.empty();
        String sql = "SELECT * FROM transfers WHERE idempotency_key = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToTransfer(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<Transfer> findByAccountId(Long accountId) throws SQLException {
        List<Transfer> list = new ArrayList<>();
        String sql = "SELECT * FROM transfers WHERE sender_account_id = ? OR recipient_account_id = ? ORDER BY created_at DESC, transfer_id DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, accountId);
            ps.setLong(2, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSetToTransfer(rs));
                }
            }
        }
        return list;
    }

    @Override
    public List<Transfer> findAll() throws SQLException {
        List<Transfer> list = new ArrayList<>();
        String sql = "SELECT * FROM transfers ORDER BY created_at DESC, transfer_id DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapResultSetToTransfer(rs));
            }
        }
        return list;
    }

    @Override
    public void update(Transfer entity) throws SQLException {
        String sql = "UPDATE transfers SET status = ? WHERE transfer_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, entity.getStatus());
            ps.setLong(2, entity.getTransferId());
            ps.executeUpdate();
        }
    }

    @Override
    public boolean delete(Long id) throws SQLException {
        String sql = "DELETE FROM transfers WHERE transfer_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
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
