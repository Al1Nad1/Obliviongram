package com.obliviongram.server.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads server configuration from system properties, environment variables, or local .env file.
 * Eliminates hardcoded database credentials from source code.
 */
public final class ServerConfig {
    private final int port;
    private final String dbUrl;
    private final String dbUser;
    private final String dbPassword;
    private final Path storageDir;

    public ServerConfig(int port, String dbUrl, String dbUser, String dbPassword, Path storageDir) {
        this.port = port;
        this.dbUrl = dbUrl;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
        this.storageDir = storageDir;
    }

    public static ServerConfig load() {
        Map<String, String> dotEnv = loadDotEnv();
        int port = Integer.parseInt(resolve("OBLIVIONGRAM_PORT", dotEnv, "9090"));
        String dbUrl = resolve("OBLIVIONGRAM_DB_URL", dotEnv, "jdbc:postgresql://localhost:5433/obliviongram");
        String dbUser = resolve("OBLIVIONGRAM_DB_USER", dotEnv, "obliviongram");
        String dbPass = resolve("OBLIVIONGRAM_DB_PASSWORD", dotEnv, "obliviongram_dev");
        String storage = resolve("OBLIVIONGRAM_STORAGE_DIR", dotEnv, "storage/media");
        return new ServerConfig(port, dbUrl, dbUser, dbPass, Path.of(storage));
    }

    private static String resolve(String key, Map<String, String> dotEnv, String fallback) {
        String sys = System.getProperty(key);
        if (sys != null && !sys.isBlank()) return sys;
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) return env;
        String fileVal = dotEnv.get(key);
        if (fileVal != null && !fileVal.isBlank()) return fileVal;
        return fallback;
    }

    private static Map<String, String> loadDotEnv() {
        Map<String, String> map = new HashMap<>();
        Path[] candidates = { Path.of(".env"), Path.of("../.env") };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                try {
                    for (String line : Files.readAllLines(p)) {
                        String trimmed = line.trim();
                        if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                        int eq = trimmed.indexOf('=');
                        if (eq > 0) {
                            String k = trimmed.substring(0, eq).trim();
                            String v = trimmed.substring(eq + 1).trim();
                            map.put(k, v);
                        }
                    }
                    break;
                } catch (IOException ignored) {
                }
            }
        }
        return map;
    }

    public int port() { return port; }
    public String dbUrl() { return dbUrl; }
    public String dbUser() { return dbUser; }
    public String dbPassword() { return dbPassword; }
    public Path storageDir() { return storageDir; }
}
