package com.eldercare.utils;

import com.microsoft.sqlserver.jdbc.SQLServerDataSource;

import java.sql.Connection;
import java.sql.SQLException;

public final class Database {
    private static final SQLServerDataSource SOURCE = createDataSource();

    private Database() {}

    public static Connection connect() throws SQLException {
        return SOURCE.getConnection();
    }

    private static SQLServerDataSource createDataSource() {
        var source = new SQLServerDataSource();
        source.setServerName(environmentOrDefault("ELDERCARE_DB_HOST", "127.0.0.1"));
        source.setDatabaseName(environmentOrDefault("ELDERCARE_DB_NAME", "ElderCareDB_V3_Simple"));
        String port = System.getenv("ELDERCARE_DB_PORT");
        if (port != null && !port.isBlank()) {
            source.setPortNumber(Integer.parseInt(port));
        } else {
            String instance = System.getenv("ELDERCARE_DB_INSTANCE");
            if (instance != null && !instance.isBlank()) {
                source.setInstanceName(instance);
            } else {
                source.setPortNumber(1433);
            }
        }
        source.setEncrypt("true");
        source.setTrustServerCertificate(Boolean.parseBoolean(environmentOrDefault("ELDERCARE_DB_TRUST_CERT", "true")));
        source.setLoginTimeout(5);

        String user = System.getenv("ELDERCARE_DB_USER");
        String password = System.getenv("ELDERCARE_DB_PASSWORD");
        boolean hasUser = user != null && !user.isBlank();
        boolean hasPassword = password != null && !password.isEmpty();
        if (!hasUser && !hasPassword) {
            source.setIntegratedSecurity(true);
        } else {
            if (!hasUser || !hasPassword) {
                throw new IllegalStateException("Set both ELDERCARE_DB_USER and ELDERCARE_DB_PASSWORD.");
            }
            source.setUser(user);
            source.setPassword(password);
        }
        return source;
    }

    private static String environmentOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
