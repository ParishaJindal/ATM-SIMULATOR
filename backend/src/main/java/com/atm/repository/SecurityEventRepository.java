package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.SecurityEvent;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Repository for persisting and querying security activity audit events (security_events).
 */
public class SecurityEventRepository {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public SecurityEvent save(SecurityEvent event) throws SQLException {
        String sql = """
            INSERT INTO security_events (user_id, event_type, event_description, device_info, created_at)
            VALUES (?, ?, ?, ?, ?)
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setLong(1, event.getUserId());
            ps.setString(2, event.getEventType());
            ps.setString(3, event.getEventDescription());
            ps.setString(4, event.getDeviceInfo());
            LocalDateTime createdAt = (event.getCreatedAt() != null) ? event.getCreatedAt() : LocalDateTime.now();
            ps.setString(5, createdAt.format(FORMATTER));

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    event.setEventId(rs.getLong(1));
                }
            }
        }
        return event;
    }

    public List<SecurityEvent> findByUserId(Long userId, int limit) throws SQLException {
        List<SecurityEvent> list = new ArrayList<>();
        String sql = """
            SELECT event_id, user_id, event_type, event_description, device_info, created_at
            FROM security_events
            WHERE user_id = ?
            ORDER BY created_at DESC, event_id DESC
            LIMIT ?
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, userId);
            ps.setInt(2, Math.max(1, limit));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSet(rs));
                }
            }
        }
        return list;
    }

    private SecurityEvent mapResultSet(ResultSet rs) throws SQLException {
        SecurityEvent ev = new SecurityEvent();
        ev.setEventId(rs.getLong("event_id"));
        ev.setUserId(rs.getLong("user_id"));
        ev.setEventType(rs.getString("event_type"));
        ev.setEventDescription(rs.getString("event_description"));
        ev.setDeviceInfo(rs.getString("device_info"));
        ev.setCreatedAt(parseTimestamp(rs, "created_at"));
        return ev;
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

