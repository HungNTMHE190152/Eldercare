package com.eldercare.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.update;

/** SQL operations for in-app notifications. */
public final class NotificationRepository {
    public int unreadCount(Connection connection, int user) throws SQLException {
        var row = one(connection, "SELECT COUNT(*) AS total FROM dbo.Notifications WHERE UserID = ? AND IsRead = 0", user);
        return ((Number) row.get("total")).intValue();
    }

    public List<Map<String, Object>> recent(Connection connection, int user) throws SQLException {
        return rows(connection, """
                SELECT TOP (100) NotificationID AS id, Title AS title, Content AS content,
                       NotificationType AS type, IsRead AS [read], CreatedAt AS created
                FROM dbo.Notifications WHERE UserID = ? ORDER BY CreatedAt DESC, NotificationID DESC
                """, user);
    }

    public void markAllRead(Connection connection, int user) throws SQLException {
        update(connection, "UPDATE dbo.Notifications SET IsRead = 1 WHERE UserID = ? AND IsRead = 0", user);
    }
}
