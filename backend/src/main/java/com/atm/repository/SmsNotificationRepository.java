package com.atm.repository;

import com.atm.database.DatabaseConnection;
import com.atm.model.SmsNotification;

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
 * JDBC Repository for persisting SMS notifications, managing the outbox queue,
 * and maintaining an audit log of all outgoing customer alerts.
 */
public class SmsNotificationRepository {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    public SmsNotification save(SmsNotification notification) throws SQLException {
        String sql = """
            INSERT INTO sms_notifications (user_id, phone_number, message, notification_type,
                                           reference_id, status, provider, provider_msg_id,
                                           error_message, retry_count, created_at, sent_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            LocalDateTime now = (notification.getCreatedAt() != null) ? notification.getCreatedAt() : LocalDateTime.now();

            if (notification.getUserId() != null) {
                ps.setLong(1, notification.getUserId());
            } else {
                ps.setNull(1, java.sql.Types.BIGINT);
            }
            ps.setString(2, notification.getPhoneNumber());
            ps.setString(3, notification.getMessage());
            ps.setString(4, notification.getNotificationType());
            ps.setString(5, notification.getReferenceId());
            ps.setString(6, notification.getStatus() != null ? notification.getStatus() : SmsNotification.STATUS_PENDING);
            ps.setString(7, notification.getProvider() != null ? notification.getProvider() : "MOCK");
            ps.setString(8, notification.getProviderMsgId());
            ps.setString(9, notification.getErrorMessage());
            ps.setInt(10, notification.getRetryCount());
            ps.setString(11, now.format(FORMATTER));
            if (notification.getSentAt() != null) {
                ps.setString(12, notification.getSentAt().format(FORMATTER));
            } else {
                ps.setNull(12, java.sql.Types.VARCHAR);
            }

            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    notification.setNotificationId(rs.getLong(1));
                }
            }
        }
        return notification;
    }

    public void updateDeliveryStatus(Long notificationId, String status, String provider, String providerMsgId, String errorMessage) throws SQLException {
        String sql = """
            UPDATE sms_notifications 
            SET status = ?, provider = ?, provider_msg_id = ?, error_message = ?, sent_at = ?
            WHERE notification_id = ?
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String sentAtStr = (SmsNotification.STATUS_SENT.equals(status) || SmsNotification.STATUS_MOCK_DELIVERED.equals(status))
                    ? LocalDateTime.now().format(FORMATTER) : null;

            ps.setString(1, status);
            ps.setString(2, provider);
            ps.setString(3, providerMsgId);
            ps.setString(4, errorMessage);
            if (sentAtStr != null) {
                ps.setString(5, sentAtStr);
            } else {
                ps.setNull(5, java.sql.Types.VARCHAR);
            }
            ps.setLong(6, notificationId);

            ps.executeUpdate();
        }
    }

    public boolean existsByReferenceAndType(String referenceId, String notificationType, String phoneNumber) throws SQLException {
        if (referenceId == null || referenceId.trim().isEmpty()) {
            return false;
        }

        String sql = """
            SELECT COUNT(*) FROM sms_notifications 
            WHERE reference_id = ? AND notification_type = ? AND phone_number = ?
              AND status IN ('SENT', 'MOCK_DELIVERED', 'PENDING')
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, referenceId.trim());
            ps.setString(2, notificationType);
            ps.setString(3, phoneNumber);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1) > 0;
                }
            }
        }
        return false;
    }

    public List<SmsNotification> findByUserId(Long userId, int limit) throws SQLException {
        List<SmsNotification> list = new ArrayList<>();
        if (userId == null) return list;

        String sql = """
            SELECT * FROM sms_notifications 
            WHERE user_id = ? 
            ORDER BY notification_id DESC 
            LIMIT ?
        """;

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, userId);
            ps.setInt(2, Math.max(1, Math.min(limit, 50)));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSet(rs));
                }
            }
        }
        return list;
    }

    private SmsNotification mapResultSet(ResultSet rs) throws SQLException {
        SmsNotification n = new SmsNotification();
        n.setNotificationId(rs.getLong("notification_id"));
        long uId = rs.getLong("user_id");
        if (!rs.wasNull()) {
            n.setUserId(uId);
        }
        n.setPhoneNumber(rs.getString("phone_number"));
        n.setMessage(rs.getString("message"));
        n.setNotificationType(rs.getString("notification_type"));
        n.setReferenceId(rs.getString("reference_id"));
        n.setStatus(rs.getString("status"));
        n.setProvider(rs.getString("provider"));
        n.setProviderMsgId(rs.getString("provider_msg_id"));
        n.setErrorMessage(rs.getString("error_message"));
        n.setRetryCount(rs.getInt("retry_count"));
        n.setCreatedAt(parseTimestamp(rs.getString("created_at")));
        n.setSentAt(parseTimestamp(rs.getString("sent_at")));
        return n;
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

