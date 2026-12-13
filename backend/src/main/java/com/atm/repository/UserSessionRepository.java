package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.UserSession;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Repository for managing persistent user sessions (user_sessions).
 * Employs opaque session token hashing for secure persistence and UUID-based publicIds for API interactions.
 */
public class UserSessionRepository {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public UserSession save(UserSession session) throws SQLException {
        String sql = """
            INSERT INTO user_sessions (session_id, public_id, user_id, account_id, device_info, ip_address, created_at, last_activity_at, expires_at, is_revoked, pin_failed_attempts)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, session.getSessionId());
            ps.setString(2, session.getPublicId());
            ps.setLong(3, session.getUserId());
            if (session.getAccountId() != null) {
                ps.setLong(4, session.getAccountId());
            } else {
                ps.setNull(4, java.sql.Types.BIGINT);
            }
            ps.setString(5, session.getDeviceInfo());
            ps.setString(6, session.getIpAddress());
            ps.setString(7, (session.getCreatedAt() != null ? session.getCreatedAt() : LocalDateTime.now()).format(FORMATTER));
            ps.setString(8, (session.getLastActivityAt() != null ? session.getLastActivityAt() : LocalDateTime.now()).format(FORMATTER));
            ps.setString(9, (session.getExpiresAt() != null ? session.getExpiresAt() : LocalDateTime.now().plusHours(24)).format(FORMATTER));
            ps.setInt(10, session.isRevoked() ? 1 : 0);
            ps.setInt(11, session.getPinFailedAttempts());

            ps.executeUpdate();
        }
        return session;
    }

    public Optional<UserSession> findBySessionId(String sessionId) throws SQLException {
        String sql = "SELECT * FROM user_sessions WHERE session_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<UserSession> findByPublicId(String publicId) throws SQLException {
        String sql = "SELECT * FROM user_sessions WHERE public_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, publicId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<UserSession> findActiveByUserId(Long userId) throws SQLException {
        List<UserSession> list = new ArrayList<>();
        String sql = """
            SELECT * FROM user_sessions
            WHERE user_id = ? AND is_revoked = 0 AND expires_at > ?
            ORDER BY last_activity_at DESC
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, LocalDateTime.now().format(FORMATTER));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSet(rs));
                }
            }
        }
        return list;
    }

    public int countActiveByUserId(Long userId) throws SQLException {
        String sql = """
            SELECT COUNT(*) FROM user_sessions
            WHERE user_id = ? AND is_revoked = 0 AND expires_at > ?
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, LocalDateTime.now().format(FORMATTER));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    public void updateLastActivity(String sessionId, LocalDateTime time) throws SQLException {
        String sql = "UPDATE user_sessions SET last_activity_at = ? WHERE session_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, (time != null ? time : LocalDateTime.now()).format(FORMATTER));
            ps.setString(2, sessionId);
            ps.executeUpdate();
        }
    }

    public void updatePinFailedAttempts(String sessionId, int attempts) throws SQLException {
        String sql = "UPDATE user_sessions SET pin_failed_attempts = ? WHERE session_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, Math.max(0, attempts));
            ps.setString(2, sessionId);
            ps.executeUpdate();
        }
    }

    public void updateDeviceInfoAndIp(String sessionId, String deviceInfo, String ipAddress) throws SQLException {
        String sql = "UPDATE user_sessions SET device_info = ?, ip_address = ? WHERE session_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, deviceInfo);
            ps.setString(2, ipAddress);
            ps.setString(3, sessionId);
            ps.executeUpdate();
        }
    }

    public boolean revokeBySessionId(String sessionId) throws SQLException {
        String sql = "UPDATE user_sessions SET is_revoked = 1 WHERE session_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sessionId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean revokeByPublicId(String publicId, Long userId) throws SQLException {
        String sql = "UPDATE user_sessions SET is_revoked = 1 WHERE public_id = ? AND user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, publicId);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public int revokeAllExcept(Long userId, String exceptSessionId) throws SQLException {
        String sql = "UPDATE user_sessions SET is_revoked = 1 WHERE user_id = ? AND session_id != ? AND is_revoked = 0";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, exceptSessionId);
            return ps.executeUpdate();
        }
    }

    public int revokeAllForUser(Long userId) throws SQLException {
        String sql = "UPDATE user_sessions SET is_revoked = 1 WHERE user_id = ? AND is_revoked = 0";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            return ps.executeUpdate();
        }
    }

    private UserSession mapResultSet(ResultSet rs) throws SQLException {
        UserSession s = new UserSession();
        s.setSessionId(rs.getString("session_id"));
        s.setPublicId(rs.getString("public_id"));
        s.setUserId(rs.getLong("user_id"));
        long accId = rs.getLong("account_id");
        if (!rs.wasNull()) s.setAccountId(accId);
        s.setDeviceInfo(rs.getString("device_info"));
        s.setIpAddress(rs.getString("ip_address"));
        s.setCreatedAt(parseTimestamp(rs, "created_at"));
        s.setLastActivityAt(parseTimestamp(rs, "last_activity_at"));
        s.setExpiresAt(parseTimestamp(rs, "expires_at"));
        s.setRevoked(rs.getInt("is_revoked") == 1);
        try {
            s.setPinFailedAttempts(rs.getInt("pin_failed_attempts"));
        } catch (SQLException ignored) {
            s.setPinFailedAttempts(0);
        }
        return s;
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
