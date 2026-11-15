package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.LoginActivity;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Repository for persisting and querying authentication attempt audit logs (login_activity).
 */
public class LoginActivityRepository {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public LoginActivity save(LoginActivity activity) throws SQLException {
        String sql = """
            INSERT INTO login_activity (user_id, account_id, event_type, event_time, browser_info, device_info, ip_address, outcome)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            if (activity.getUserId() != null) {
                ps.setLong(1, activity.getUserId());
            } else {
                ps.setNull(1, java.sql.Types.BIGINT);
            }

            if (activity.getAccountId() != null) {
                ps.setLong(2, activity.getAccountId());
            } else {
                ps.setNull(2, java.sql.Types.BIGINT);
            }

            ps.setString(3, activity.getEventType());
            LocalDateTime eventTime = (activity.getEventTime() != null) ? activity.getEventTime() : LocalDateTime.now();
            ps.setString(4, eventTime.format(FORMATTER));
            ps.setString(5, activity.getBrowserInfo());
            ps.setString(6, activity.getDeviceInfo());
            ps.setString(7, activity.getIpAddress());
            ps.setString(8, activity.getOutcome());

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    activity.setActivityId(rs.getLong(1));
                }
            }
        }
        return activity;
    }

    public List<LoginActivity> findByUserId(Long userId, int limit, int offset) throws SQLException {
        List<LoginActivity> list = new ArrayList<>();
        String sql = """
            SELECT activity_id, user_id, account_id, event_type, event_time, browser_info, device_info, ip_address, outcome
            FROM login_activity
            WHERE user_id = ?
            ORDER BY event_time DESC, activity_id DESC
            LIMIT ? OFFSET ?
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, userId);
            ps.setInt(2, Math.max(1, limit));
            ps.setInt(3, Math.max(0, offset));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSet(rs));
                }
            }
        }
        return list;
    }

    public int countByUserId(Long userId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM login_activity WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    public int countFailedAttemptsSince(Long userId, LocalDateTime since) throws SQLException {
        String sql = """
            SELECT COUNT(*) FROM login_activity
            WHERE user_id = ? AND outcome != 'SUCCESSFUL' AND event_time >= ?
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, since.format(FORMATTER));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    public Optional<LoginActivity> findLatestSuccessfulLogin(Long userId) throws SQLException {
        String sql = """
            SELECT activity_id, user_id, account_id, event_type, event_time, browser_info, device_info, ip_address, outcome
            FROM login_activity
            WHERE user_id = ? AND outcome = 'SUCCESSFUL'
            ORDER BY event_time DESC, activity_id DESC
            LIMIT 1
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<LoginActivity> findLatestFailedAttempt(Long userId) throws SQLException {
        String sql = """
            SELECT activity_id, user_id, account_id, event_type, event_time, browser_info, device_info, ip_address, outcome
            FROM login_activity
            WHERE user_id = ? AND outcome != 'SUCCESSFUL'
            ORDER BY event_time DESC, activity_id DESC
            LIMIT 1
        """;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    private LoginActivity mapResultSet(ResultSet rs) throws SQLException {
        LoginActivity act = new LoginActivity();
        act.setActivityId(rs.getLong("activity_id"));
        long uid = rs.getLong("user_id");
        if (!rs.wasNull()) act.setUserId(uid);
        long accId = rs.getLong("account_id");
        if (!rs.wasNull()) act.setAccountId(accId);
        act.setEventType(rs.getString("event_type"));
        act.setEventTime(parseTimestamp(rs, "event_time"));
        act.setBrowserInfo(rs.getString("browser_info"));
        act.setDeviceInfo(rs.getString("device_info"));
        act.setIpAddress(rs.getString("ip_address"));
        act.setOutcome(rs.getString("outcome"));
        return act;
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

