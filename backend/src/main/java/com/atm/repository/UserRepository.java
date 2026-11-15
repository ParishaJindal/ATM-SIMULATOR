package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Repository providing persistent CRUD operations for User accounts.
 * Parameterized queries to prevent SQL injection, with automatic mapping.
 */
public class UserRepository {

    public User save(User user) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return save(user, conn);
        }
    }

    public User save(User user, Connection conn) throws SQLException {
        String sqlFull = """
            INSERT INTO users (full_name, email, password_hash, email_verified, phone, address, created_at, updated_at, preferred_currency,
                               phone_verified, sms_alerts_enabled, sms_deposit_alerts, sms_withdrawal_alerts, sms_transfer_alerts, sms_transfer_otp_required)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        LocalDateTime now = (user.getCreatedAt() != null) ? user.getCreatedAt() : LocalDateTime.now();
        String timestampStr = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));

        try (PreparedStatement ps = conn.prepareStatement(sqlFull, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail().trim().toLowerCase());
            ps.setString(3, user.getPasswordHash());
            ps.setInt(4, user.isEmailVerified() ? 1 : 0);
            ps.setString(5, user.getPhone());
            ps.setString(6, user.getAddress());
            ps.setString(7, timestampStr);
            ps.setString(8, timestampStr);
            ps.setString(9, user.getPreferredCurrency() != null ? user.getPreferredCurrency() : "INR");
            ps.setInt(10, user.isPhoneVerified() ? 1 : 0);
            ps.setInt(11, user.isSmsAlertsEnabled() ? 1 : 0);
            ps.setInt(12, user.isSmsDepositAlerts() ? 1 : 0);
            ps.setInt(13, user.isSmsWithdrawalAlerts() ? 1 : 0);
            ps.setInt(14, user.isSmsTransferAlerts() ? 1 : 0);
            ps.setInt(15, user.isSmsTransferOtpRequired() ? 1 : 0);

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    user.setUserId(rs.getLong(1));
                }
            }
            return user;
        } catch (SQLException ex) {
            // Fallback for older schemas missing new columns
            String sqlLegacy = """
                INSERT INTO users (full_name, email, password_hash, email_verified, phone, address, created_at, updated_at, preferred_currency)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
            try (PreparedStatement ps = conn.prepareStatement(sqlLegacy, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, user.getFullName());
                ps.setString(2, user.getEmail().trim().toLowerCase());
                ps.setString(3, user.getPasswordHash());
                ps.setInt(4, user.isEmailVerified() ? 1 : 0);
                ps.setString(5, user.getPhone());
                ps.setString(6, user.getAddress());
                ps.setString(7, timestampStr);
                ps.setString(8, timestampStr);
                ps.setString(9, user.getPreferredCurrency() != null ? user.getPreferredCurrency() : "INR");

                ps.executeUpdate();

                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        user.setUserId(rs.getLong(1));
                    }
                }
            }
            return user;
        }
    }

    public Optional<User> findById(Long userId) throws SQLException {
        String sql = "SELECT * FROM users WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToUser(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<User> findByEmail(String email) throws SQLException {
        if (email == null) return Optional.empty();
        String sql = "SELECT * FROM users WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToUser(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<User> findByPhone(String phone) throws SQLException {
        if (phone == null || phone.trim().isEmpty()) return Optional.empty();
        String sql = "SELECT * FROM users WHERE phone = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, phone.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToUser(rs));
                }
            }
        }
        return Optional.empty();
    }

    public boolean emailExists(String email) throws SQLException {
        return findByEmail(email).isPresent();
    }

    public boolean markEmailVerified(Long userId) throws SQLException {
        String sql = "UPDATE users SET email_verified = 1, updated_at = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, timestampStr);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateProfile(Long userId, String fullName, String phone, String address) throws SQLException {
        String sql = "UPDATE users SET full_name = ?, phone = ?, address = ?, updated_at = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, fullName != null ? fullName.trim() : "");
            ps.setString(2, phone != null && !phone.trim().isEmpty() ? phone.trim() : null);
            ps.setString(3, address != null && !address.trim().isEmpty() ? address.trim() : null);
            ps.setString(4, timestampStr);
            ps.setLong(5, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateEmail(Long userId, String newEmail) throws SQLException {
        String sql = "UPDATE users SET email = ?, updated_at = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, newEmail.trim().toLowerCase());
            ps.setString(2, timestampStr);
            ps.setLong(3, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updatePassword(Long userId, String newPasswordHash) throws SQLException {
        String sql = "UPDATE users SET password_hash = ?, updated_at = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, newPasswordHash);
            ps.setString(2, timestampStr);
            ps.setLong(3, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updatePreferredCurrency(Long userId, String currency) throws SQLException {
        String sql = "UPDATE users SET preferred_currency = ?, updated_at = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, (currency != null && !currency.isBlank()) ? currency.trim().toUpperCase() : "INR");
            ps.setString(2, timestampStr);
            ps.setLong(3, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateSmsPreferences(Long userId, boolean alertsEnabled, boolean depositAlerts,
                                        boolean withdrawalAlerts, boolean transferAlerts, boolean transferOtpRequired) throws SQLException {
        String sql = """
            UPDATE users 
            SET sms_alerts_enabled = ?, sms_deposit_alerts = ?, sms_withdrawal_alerts = ?, 
                sms_transfer_alerts = ?, sms_transfer_otp_required = ?, updated_at = ?
            WHERE user_id = ?
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setInt(1, alertsEnabled ? 1 : 0);
            ps.setInt(2, depositAlerts ? 1 : 0);
            ps.setInt(3, withdrawalAlerts ? 1 : 0);
            ps.setInt(4, transferAlerts ? 1 : 0);
            ps.setInt(5, transferOtpRequired ? 1 : 0);
            ps.setString(6, timestampStr);
            ps.setLong(7, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updatePhoneAndVerify(Long userId, String phoneNumber, boolean verified) throws SQLException {
        String sql = "UPDATE users SET phone = ?, phone_verified = ?, updated_at = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, phoneNumber);
            ps.setInt(2, verified ? 1 : 0);
            ps.setString(3, timestampStr);
            ps.setLong(4, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean markPhoneVerified(Long userId) throws SQLException {
        String sql = "UPDATE users SET phone_verified = 1, updated_at = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String timestampStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, timestampStr);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    private User mapResultSetToUser(ResultSet rs) throws SQLException {
        User user = new User();
        user.setUserId(rs.getLong("user_id"));
        user.setFullName(rs.getString("full_name"));
        user.setEmail(rs.getString("email"));
        user.setPasswordHash(rs.getString("password_hash"));
        user.setEmailVerified(rs.getInt("email_verified") == 1);
        try {
            user.setPhone(rs.getString("phone"));
        } catch (SQLException ignored) {}
        try {
            user.setAddress(rs.getString("address"));
        } catch (SQLException ignored) {}
        try {
            String pref = rs.getString("preferred_currency");
            user.setPreferredCurrency(pref != null && !pref.isBlank() ? pref : "INR");
        } catch (SQLException ignored) {
            user.setPreferredCurrency("INR");
        }
        try {
            user.setPhoneVerified(rs.getInt("phone_verified") == 1);
        } catch (SQLException ignored) {
            user.setPhoneVerified(false);
        }
        try {
            user.setSmsAlertsEnabled(rs.getInt("sms_alerts_enabled") == 1);
        } catch (SQLException ignored) {
            user.setSmsAlertsEnabled(true);
        }
        try {
            user.setSmsDepositAlerts(rs.getInt("sms_deposit_alerts") == 1);
        } catch (SQLException ignored) {
            user.setSmsDepositAlerts(true);
        }
        try {
            user.setSmsWithdrawalAlerts(rs.getInt("sms_withdrawal_alerts") == 1);
        } catch (SQLException ignored) {
            user.setSmsWithdrawalAlerts(true);
        }
        try {
            user.setSmsTransferAlerts(rs.getInt("sms_transfer_alerts") == 1);
        } catch (SQLException ignored) {
            user.setSmsTransferAlerts(true);
        }
        try {
            user.setSmsTransferOtpRequired(rs.getInt("sms_transfer_otp_required") == 1);
        } catch (SQLException ignored) {
            user.setSmsTransferOtpRequired(false);
        }
        user.setCreatedAt(parseTimestamp(rs, "created_at"));
        user.setUpdatedAt(parseTimestamp(rs, "updated_at"));
        return user;
    }

    private LocalDateTime parseTimestamp(ResultSet rs, String colName) {
        try {
            String str = rs.getString(colName);
            if (str == null || str.trim().isEmpty() || "null".equalsIgnoreCase(str.trim())) return null;
            str = str.trim();
            if (str.length() >= 19) {
                return LocalDateTime.parse(str.substring(0, 19).replace(" ", "T"));
            }
        } catch (Exception ignored) {}
        return LocalDateTime.now();
    }
}

