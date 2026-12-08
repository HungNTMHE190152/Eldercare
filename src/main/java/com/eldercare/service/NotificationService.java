package com.eldercare.service;

import com.eldercare.repository.NotificationRepository;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.eldercare.utils.Jdbc.transaction;

/** Reads and updates the current user's notifications. */
public final class NotificationService {
    private final NotificationRepository notifications = new NotificationRepository();

    public int unreadCount(int user) throws SQLException {
        return transaction(connection -> notifications.unreadCount(connection, user));
    }

    /** Loads the recent notifications and marks all of the user's notifications as read atomically. */
    public Map<String, Object> open(int user) throws SQLException {
        return transaction(connection -> {
            var data = new LinkedHashMap<String, Object>();
            data.put("notifications", notifications.recent(connection, user));
            notifications.markAllRead(connection, user);
            return data;
        });
    }
}
