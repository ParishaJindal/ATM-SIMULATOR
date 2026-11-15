package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.OtpVerification;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Repository providing persistent CRUD operations for Email OTP verifications.
 */
public class OtpRepository {

    public OtpVerification save(OtpVerification otp) throws SQLException {
        String sql = """
            INSERT INTO otp_verifications (user_id, email, otp_hash, purpose, expires_at, attempts, resend_count, last_sent_at, used_at, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            String expStr = otp.getExpiresAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            String nowStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));

            if (otp.getUserId() != null) {
                ps.setLong(1, otp.getUserId());
            } else {
                ps.setNull(1, java.sql.Types.BIGINT);
            }
            ps.setString(2, otp.getEmail().trim().toLowerCase());
            ps.setString(3, otp.getOtpHash());
            ps.setString(4, otp.getPurpose());
            ps.setString(5, expStr);
            ps.setInt(6, otp.getAttempts());
            ps.setInt(7, otp.getResendCount());
            ps.setString(8, nowStr);
            ps.setNull(9, java.sql.Types.VARCHAR);
            ps.setString(10, nowStr);

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    otp.setVerificationId(rs.getLong(1));
                }
            }
        }
        return otp;
    }

    public Optional<OtpVerification> findLatestActive(String email, String purpose) throws SQLException {
        String sql = """
            SELECT * FROM otp_verifications
            WHERE LOWER(email) = LOWER(?) AND purpose = ? AND used_at IS NULL
            ORDER BY verification_id DESC LIMIT 1
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, email.trim());
            ps.setString(2, purpose);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToOtp(rs));
                }
            }
        }
        return Optional.empty();
    }

    public void incrementAttempts(Long verificationId) throws SQLException {
        String sql = "UPDATE otp_verifications SET attempts = attempts + 1 WHERE verification_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, verificationId);
            ps.executeUpdate();
        }
    }

    public void markUsed(Long verificationId) throws SQLException {
        String sql = "UPDATE otp_verifications SET used_at = ? WHERE verification_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            String nowStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, nowStr);
            ps.setLong(2, verificationId);
            ps.executeUpdate();
        }
    }

    public void invalidatePrevious(String email, String purpose) throws SQLException {
        String sql = "UPDATE otp_verifications SET used_at = ? WHERE LOWER(email) = LOWER(?) AND purpose = ? AND used_at IS NULL";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            String nowStr = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
            ps.setString(1, nowStr);
            ps.setString(2, email.trim());
            ps.setString(3, purpose);
            ps.executeUpdate();
        }
    }

    private OtpVerification mapResultSetToOtp(ResultSet rs) throws SQLException {
        OtpVerification otp = new OtpVerification();
        otp.setVerificationId(rs.getLong("verification_id"));
        long uId = rs.getLong("user_id");
        if (!rs.wasNull()) {
            otp.setUserId(uId);
        }
        otp.setEmail(rs.getString("email"));
        otp.setOtpHash(rs.getString("otp_hash"));
        otp.setPurpose(rs.getString("purpose"));
        otp.setExpiresAt(parseTimestamp(rs, "expires_at"));
        otp.setAttempts(rs.getInt("attempts"));
        otp.setResendCount(rs.getInt("resend_count"));
        otp.setLastSentAt(parseTimestamp(rs, "last_sent_at"));
        otp.setUsedAt(parseTimestamp(rs, "used_at"));
        otp.setCreatedAt(parseTimestamp(rs, "created_at"));
        return otp;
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

