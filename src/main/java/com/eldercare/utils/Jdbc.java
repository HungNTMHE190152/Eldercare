package com.eldercare.utils;

import com.eldercare.constants.Constants;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Jdbc {
    private Jdbc() {}

    public static int insert(Connection connection, String sql, Object... args) throws SQLException {
        try (var statement = prepare(connection, sql, args); var result = statement.executeQuery()) {
            if (!result.next()) {
                throw new SQLException("Insert did not return an ID");
            }
            return result.getInt(1);
        }
    }

    public static int update(Connection connection, String sql, Object... args) throws SQLException {
        try (var statement = prepare(connection, sql, args)) {
            return statement.executeUpdate();
        }
    }

    public static Map<String, Object> one(Connection connection, String sql, Object... args) throws SQLException {
        var results = rows(connection, sql, args);
        return results.isEmpty() ? new LinkedHashMap<>() : results.getFirst();
    }

    public static List<Map<String, Object>> rows(Connection connection, String sql, Object... args) throws SQLException {
        try (var statement = prepare(connection, sql, args); var result = statement.executeQuery()) {
            var rows = new ArrayList<Map<String, Object>>();
            var meta = result.getMetaData();
            while (result.next()) {
                var row = new LinkedHashMap<String, Object>();
                for (int column = 1; column <= meta.getColumnCount(); column++) {
                    row.put(meta.getColumnLabel(column), result.getObject(column));
                }
                rows.add(row);
            }
            return rows;
        }
    }

    private static PreparedStatement prepare(Connection connection, String sql, Object... args) throws SQLException {
        var statement = connection.prepareStatement(sql);
        try {
            for (int index = 0; index < args.length; index++) {
                if (args[index] instanceof String value) {
                    statement.setNString(index + 1, value);
                } else if (args[index] instanceof LocalDate value) {
                    statement.setDate(index + 1, java.sql.Date.valueOf(value));
                } else if (args[index] instanceof LocalDateTime value) {
                    statement.setTimestamp(index + 1, java.sql.Timestamp.valueOf(value));
                } else if (args[index] instanceof java.time.LocalTime value) {
                    statement.setTime(index + 1, java.sql.Time.valueOf(value));
                } else {
                    statement.setObject(index + 1, args[index]);
                }
            }
            return statement;
        } catch (SQLException exception) {
            statement.close();
            throw exception;
        }
    }

    public static <T> T transaction(SqlWork<T> work) throws SQLException {
        try (var connection = Database.connect()) {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (RuntimeException | SQLException exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    exception.addSuppressed(rollbackFailure);
                }
                throw exception;
            }
        }
    }

    /** True when SQL Server rejected the statement because a unique value already exists. */
    public static boolean isDuplicateKey(SQLException exception) {
        return Constants.DUPLICATE_KEY_ERRORS.contains(exception.getErrorCode());
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }
}
