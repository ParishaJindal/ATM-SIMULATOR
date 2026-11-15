package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.MobileOtp;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * JDBC Repository for persisting and managing Mobile OTP lifecycle records.
 */
public class MobileOtpRepository {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    public MobileOtp save(MobileOtp otp) throws SQLException {
        String sql = """
            INSERT INTO mobile_otps (user_id, phone_number, otp_hash, purpose, reference_id,
                                     expires_at, attempts, max_attempts, resend_count, last_sent_at, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            LocalDateTime now = (otp.getCreatedAt() != null) ? otp.getCreatedAt() : LocalDateTime.now();
            LocalDateTime exp = (otp.getExpiresAt() != null) ? otp.getExpiresAt() : now.plusMinutes(MobileOtp.EXPIRY_MINUTES);
            LocalDateTime sent = (otp.getLastSentAt() != null) ? otp.getLastSentAt() : now;

            if (otp.getUserId() != null) {
                ps.setLong(1, otp.getUserId());
            } else {
                ps.setNull(1, java.sql.Types.BIGINT);
            }
            ps.setString(2, otp.getPhoneNumber());
            ps.setString(3, otp.getOtpHash());
            ps.setString(4, otp.getPurpose());
            ps.setString(5, otp.getReferenceId());
            ps.setString(6, exp.format(FORMATTER));
            ps.setInt(7, otp.getAttempts());
            ps.setInt(8, otp.getMaxAttempts() > 0 ? otp.getMaxAttempts() : MobileOtp.DEFAULT_MAX_ATTEMPTS);
            ps.setInt(9, otp.getResendCount());
            ps.setString(10, sent.format(FORMATTER));
            ps.setString(11, now.format(FORMATTER));

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    otp.setOtpId(rs.getLong(1));
                }
            }
        }
        return otp;
    }

    public Optional<MobileOtp> findLatestActive(String phoneNumber, String purpose) throws SQLException {
        String sql = """
            SELECT * FROM mobile_otps 
            WHERE phone_number = ? AND purpose = ? AND verified_at IS NULL
            ORDER BY otp_id DESC LIMIT 1
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, phoneNumber);
            ps.setString(2, purpose);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<MobileOtp> findLatestActiveWithRef(String phoneNumber, String purpose, String referenceId) throws SQLException {
        if (referenceId == null || referenceId.trim().isEmpty()) {
            return findLatestActive(phoneNumber, purpose);
        }

        String sql = """
            SELECT * FROM mobile_otps 
            WHERE phone_number = ? AND purpose = ? AND reference_id = ? AND verified_at IS NULL
            ORDER BY otp_id DESC LIMIT 1
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, phoneNumber);
            ps.setString(2, purpose);
            ps.setString(3, referenceId.trim());

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public int countRecentOtpsInHour(String phoneNumber) throws SQLException {
        LocalDateTime oneHourAgo = LocalDateTime.now().minusHours(1);
        String sql = "SELECT COUNT(*) FROM mobile_otps WHERE phone_number = ? AND created_at >= ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, phoneNumber);
            ps.setString(2, oneHourAgo.format(FORMATTER));

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    public void incrementAttempts(Long otpId) throws SQLException {
        String sql = "UPDATE mobile_otps SET attempts = attempts + 1 WHERE otp_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, otpId);
            ps.executeUpdate();
        }
    }

    public void markVerified(Long otpId) throws SQLException {
        String sql = "UPDATE mobile_otps SET verified_at = ? WHERE otp_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, LocalDateTime.now().format(FORMATTER));
            ps.setLong(2, otpId);
            ps.executeUpdate();
        }
    }

    public void invalidatePrevious(String phoneNumber, String purpose) throws SQLException {
        String sql = "UPDATE mobile_otps SET verified_at = ? WHERE phone_number = ? AND purpose = ? AND verified_at IS NULL";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, LocalDateTime.now().format(FORMATTER));
            ps.setString(2, phoneNumber);
            ps.setString(3, purpose);
            ps.executeUpdate();
        }
    }

    private MobileOtp mapResultSet(ResultSet rs) throws SQLException {
        MobileOtp otp = new MobileOtp();
        otp.setOtpId(rs.getLong("otp_id"));
        long uId = rs.getLong("user_id");
        if (!rs.wasNull()) {
            otp.setUserId(uId);
        }
        otp.setPhoneNumber(rs.getString("phone_number"));
        otp.setOtpHash(rs.getString("otp_hash"));
        otp.setPurpose(rs.getString("purpose"));
        otp.setReferenceId(rs.getString("reference_id"));
        otp.setExpiresAt(parseTimestamp(rs.getString("expires_at")));
        otp.setAttempts(rs.getInt("attempts"));
        otp.setMaxAttempts(rs.getInt("max_attempts"));
        otp.setResendCount(rs.getInt("resend_count"));
        otp.setLastSentAt(parseTimestamp(rs.getString("last_sent_at")));
        otp.setVerifiedAt(parseTimestamp(rs.getString("verified_at")));
        otp.setCreatedAt(parseTimestamp(rs.getString("created_at")));
        return otp;
    }

    private LocalDateTime parseTimestamp(String str) {
        if (str == null || str.trim().isEmpty() || "null".equalsIgnoreCase(str.trim())) return null;
        try {
            String clean = str.trim();
            if (clean.length() >= 19) {
                return LocalDateTime.parse(clean.substring(0, 19).replace(" ", "T"));
            }
        } catch (Exception ignored) {}
        return LocalDateTime.now();
    }
}

