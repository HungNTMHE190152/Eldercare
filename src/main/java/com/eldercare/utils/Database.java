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
        source.setServerName(System.getenv().getOrDefault("ELDERCARE_DB_HOST", "THEHUNG"));
        source.setInstanceName(System.getenv().getOrDefault("ELDERCARE_DB_INSTANCE", "MSSQLSERVER01"));
        source.setDatabaseName(System.getenv().getOrDefault("ELDERCARE_DB_NAME", "ElderCareDB_V3_Simple"));
        String port = System.getenv("ELDERCARE_DB_PORT");
        if (port != null && !port.isBlank()) {
            source.setPortNumber(Integer.parseInt(port));
        }
        source.setEncrypt("true");
        source.setTrustServerCertificate(Boolean.parseBoolean(System.getenv("ELDERCARE_DB_TRUST_CERT")));
        source.setLoginTimeout(5);

        String user = System.getenv("ELDERCARE_DB_USER");
        String password = System.getenv("ELDERCARE_DB_PASSWORD");
        if ((user == null || user.isBlank()) && password == null) {
            source.setIntegratedSecurity(true);
        } else {
            if (user == null || user.isBlank() || password == null || password.isEmpty()) {
                throw new IllegalStateException("Set both ELDERCARE_DB_USER and ELDERCARE_DB_PASSWORD.");
            }
            source.setUser(user);
            source.setPassword(password);
        }
        return source;
    }
}
