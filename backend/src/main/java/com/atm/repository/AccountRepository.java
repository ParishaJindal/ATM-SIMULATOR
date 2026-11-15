package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;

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
 * Account Repository implementation providing persistent CRUD access to bank accounts.
 * Demonstrates: Repository<T, ID> generic implementation, JDBC (Connection, PreparedStatement, ResultSet),
 * Parameterized queries (SQL Injection Prevention), Resource Management (try-with-resources).
 */
public class AccountRepository implements Repository<BankAccount, Long> {

    @Override
    public BankAccount save(BankAccount account) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return save(account, conn);
        }
    }

    public BankAccount save(BankAccount account, Connection conn) throws SQLException {
        String sql = """
            INSERT INTO accounts (account_number, holder_name, pin_hash, balance, account_status, failed_attempts, created_at, user_id, base_currency)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            LocalDateTime now = (account.getCreatedAt() != null) ? account.getCreatedAt() : LocalDateTime.now();
            String timestampStr = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));

            ps.setString(1, account.getAccountNumber());
            ps.setString(2, account.getHolderName());
            ps.setString(3, account.getPinHash());
            ps.setBigDecimal(4, account.getBalance().setScale(2, RoundingMode.HALF_EVEN));
            ps.setString(5, account.getAccountStatus().name());
            ps.setInt(6, account.getFailedAttempts());
            ps.setString(7, timestampStr);
            if (account.getUserId() != null) {
                ps.setLong(8, account.getUserId());
            } else {
                ps.setNull(8, java.sql.Types.BIGINT);
            }
            ps.setString(9, account.getBaseCurrency() != null ? account.getBaseCurrency() : "INR");

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    account.setAccountId(rs.getLong(1));
                }
            }
        }
        return account;
    }

    @Override
    public Optional<BankAccount> findById(Long id) throws SQLException {
        String sql = "SELECT * FROM accounts WHERE account_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToAccount(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<BankAccount> findByAccountNumber(String accountNumber) throws SQLException {
        String sql = "SELECT * FROM accounts WHERE account_number = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, accountNumber);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToAccount(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<BankAccount> findByUserId(Long userId) throws SQLException {
        if (userId == null) return Optional.empty();
        String sql = "SELECT * FROM accounts WHERE user_id = ? ORDER BY account_id ASC LIMIT 1";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToAccount(rs));
                }
            }
        }
        return Optional.empty();
    }

    public boolean updatePin(Long accountId, String newPinHash) throws SQLException {
        String sql = "UPDATE accounts SET pin_hash = ?, failed_attempts = 0, account_status = 'ACTIVE' WHERE account_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPinHash);
            ps.setLong(2, accountId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateHolderName(Long accountId, String newHolderName) throws SQLException {
        String sql = "UPDATE accounts SET holder_name = ? WHERE account_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newHolderName != null ? newHolderName.trim() : "Valued Customer");
            ps.setLong(2, accountId);
            return ps.executeUpdate() > 0;
        }
    }

    public String generateUniqueAccountNumber() throws SQLException {
        java.security.SecureRandom rng = new java.security.SecureRandom();
        for (int i = 0; i < 50; i++) {
            // Standard VaultX format: 100 + 9 random digits = 12 digits total
            long randomDigits = 100_000_000L + (long)(rng.nextDouble() * 900_000_000L);
            String candidate = "100" + randomDigits;
            if (findByAccountNumber(candidate).isEmpty()) {
                return candidate;
            }
        }
        // Fallback using timestamp
        return "100" + String.valueOf(System.currentTimeMillis()).substring(4);
    }

    @Override
    public List<BankAccount> findAll() throws SQLException {
        List<BankAccount> list = new ArrayList<>();
        String sql = "SELECT * FROM accounts ORDER BY account_id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                list.add(mapResultSetToAccount(rs));
            }
        }
        return list;
    }

    @Override
    public void update(BankAccount account) throws SQLException {
        String sql = """
            UPDATE accounts 
            SET holder_name = ?, pin_hash = ?, balance = ?, account_status = ?, failed_attempts = ?, locked_until = ?
            WHERE account_id = ?
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, account.getHolderName());
            ps.setString(2, account.getPinHash());
            ps.setBigDecimal(3, account.getBalance().setScale(2, RoundingMode.HALF_EVEN));
            ps.setString(4, account.getAccountStatus().name());
            ps.setInt(5, account.getFailedAttempts());
            ps.setTimestamp(6, account.getLockedUntil() != null ? Timestamp.valueOf(account.getLockedUntil()) : null);
            ps.setLong(7, account.getAccountId());

            ps.executeUpdate();
        }
    }

    /**
     * Updates account balance within an active JDBC transaction connection.
     * Demonstrates: Transaction Participation, commit/rollback coordination.
     */
    public void updateBalanceWithConnection(Connection conn, Long accountId, BigDecimal newBalance) throws SQLException {
        String sql = "UPDATE accounts SET balance = ? WHERE account_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, newBalance.setScale(2, RoundingMode.HALF_EVEN));
            ps.setLong(2, accountId);
            ps.executeUpdate();
        }
    }

    /**
     * Updates failed login attempts and optionally locks account status.
     */
    public void updateFailedAttempts(Long accountId, int attempts, AccountStatus status) throws SQLException {
        String sql = "UPDATE accounts SET failed_attempts = ?, account_status = ? WHERE account_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, attempts);
            ps.setString(2, status.name());
            ps.setLong(3, accountId);
            ps.executeUpdate();
        }
    }

    @Override
    public boolean delete(Long id) throws SQLException {
        String sql = "DELETE FROM accounts WHERE account_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private BankAccount mapResultSetToAccount(ResultSet rs) throws SQLException {
        Long id = rs.getLong("account_id");
        String accNum = rs.getString("account_number");
        String holder = rs.getString("holder_name");
        String pin = rs.getString("pin_hash");
        BigDecimal bal = rs.getBigDecimal("balance");
        String statusStr = rs.getString("account_status");
        int failedAttempts = rs.getInt("failed_attempts");

        LocalDateTime lockedUntil = parseTimestamp(rs, "locked_until");
        LocalDateTime createdAt = parseTimestamp(rs, "created_at");
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        BankAccount account = new BankAccount(id, accNum, holder, pin, bal, AccountStatus.fromString(statusStr), failedAttempts, lockedUntil, createdAt);
        try {
            long uId = rs.getLong("user_id");
            if (!rs.wasNull()) {
                account.setUserId(uId);
            }
        } catch (SQLException ignored) {}
        try {
            String curr = rs.getString("base_currency");
            account.setBaseCurrency(curr != null && !curr.isBlank() ? curr : "INR");
        } catch (SQLException ignored) {
            account.setBaseCurrency("INR");
        }
        return account;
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
