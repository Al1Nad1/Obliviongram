package com.obliviongram.server.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.stream.Collectors;

/**
 * Singleton pattern managing the PostgreSQL HikariCP connection pool and schema initialization.
 */
public final class DatabaseManager implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(DatabaseManager.class);
    private static volatile DatabaseManager instance;

    private final HikariDataSource dataSource;

    private DatabaseManager(ServerConfig config) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(config.dbUrl());
        hc.setUsername(config.dbUser());
        hc.setPassword(config.dbPassword());
        hc.setMaximumPoolSize(12);
        hc.setMinimumIdle(2);
        hc.setConnectionTimeout(10_000);
        hc.setPoolName("ObliviongramPool");
        this.dataSource = new HikariDataSource(hc);
    }

    public static synchronized DatabaseManager initialize(ServerConfig config) {
        if (instance != null) {
            instance.close();
        }
        instance = new DatabaseManager(config);
        instance.applySchema();
        return instance;
    }

    public static DatabaseManager getInstance() {
        if (instance == null) {
            throw new IllegalStateException("DatabaseManager has not been initialized yet.");
        }
        return instance;
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void applySchema() {
        try (InputStream in = getClass().getResourceAsStream("/db/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("Missing /db/schema.sql resource on classpath");
            }
            String sql = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .lines()
                    .collect(Collectors.joining("\n"));

            try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute(sql);
                log.info("Database schema verified and ready.");
            }
        } catch (IOException | SQLException e) {
            throw new RuntimeException("Failed to initialize PostgreSQL schema: " + e.getMessage(), e);
        }
    }

    @Override
    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
