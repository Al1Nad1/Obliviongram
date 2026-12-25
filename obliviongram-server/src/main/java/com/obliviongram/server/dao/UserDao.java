package com.obliviongram.server.dao;

import com.obliviongram.server.config.DatabaseManager;
import com.obliviongram.shared.model.User;
import com.obliviongram.shared.model.UserStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Parameterized JDBC Data Access Object for user accounts.
 */
public class UserDao {
    private final DatabaseManager db;

    public UserDao(DatabaseManager db) {
        this.db = db;
    }

    public record UserAuthRecord(User user, String passwordHash) {}

    public User create(UUID id, String username, String displayName, String passwordHash, String bio) throws SQLException {
        String sql = """
                INSERT INTO users (id, username, display_name, password_hash, bio, status, hide_presence, last_seen, created_at)
                VALUES (?, ?, ?, ?, ?, 'OFFLINE', FALSE, NOW(), NOW())
                RETURNING id, username, display_name, bio, avatar_media_id, status, hide_presence, last_seen, created_at
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.setString(2, username);
            ps.setString(3, displayName);
            ps.setString(4, passwordHash);
            ps.setString(5, bio == null ? "" : bio);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return mapUser(rs);
            }
        }
    }

    public Optional<UserAuthRecord> findAuthByUsername(String username) throws SQLException {
        String sql = """
                SELECT id, username, display_name, password_hash, bio, avatar_media_id, status, hide_presence, last_seen, created_at
                FROM users
                WHERE LOWER(username) = LOWER(?)
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new UserAuthRecord(mapUser(rs), rs.getString("password_hash")));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<User> findById(UUID id) throws SQLException {
        String sql = """
                SELECT id, username, display_name, bio, avatar_media_id, status, hide_presence, last_seen, created_at
                FROM users WHERE id = ?
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapUser(rs));
            }
        }
        return Optional.empty();
    }

    public Optional<User> findByUsername(String username) throws SQLException {
        String sql = """
                SELECT id, username, display_name, bio, avatar_media_id, status, hide_presence, last_seen, created_at
                FROM users WHERE LOWER(username) = LOWER(?)
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapUser(rs));
            }
        }
        return Optional.empty();
    }

    public User updateProfile(UUID userId, String displayName, String bio, String avatarMediaId, Boolean hidePresence) throws SQLException {
        String sql = """
                UPDATE users
                SET display_name = COALESCE(?, display_name),
                    bio = COALESCE(?, bio),
                    avatar_media_id = COALESCE(?, avatar_media_id),
                    hide_presence = COALESCE(?, hide_presence)
                WHERE id = ?
                RETURNING id, username, display_name, bio, avatar_media_id, status, hide_presence, last_seen, created_at
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, displayName);
            ps.setString(2, bio);
            ps.setString(3, avatarMediaId);
            if (hidePresence == null) ps.setNull(4, java.sql.Types.BOOLEAN);
            else ps.setBoolean(4, hidePresence);
            ps.setObject(5, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapUser(rs);
            }
        }
        throw new SQLException("User not found: " + userId);
    }

    public void updatePresence(UUID userId, UserStatus status, Instant lastSeen) throws SQLException {
        String sql = "UPDATE users SET status = ?, last_seen = ? WHERE id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setTimestamp(2, Timestamp.from(lastSeen == null ? Instant.now() : lastSeen));
            ps.setObject(3, userId);
            ps.executeUpdate();
        }
    }

    public List<User> searchUsers(String query, int limit) throws SQLException {
        String sql = """
                SELECT id, username, display_name, bio, avatar_media_id, status, hide_presence, last_seen, created_at
                FROM users
                WHERE LOWER(username) LIKE LOWER(?)
                   OR LOWER(display_name) LIKE LOWER(?)
                   OR CAST(id AS TEXT) = ?
                ORDER BY username ASC
                LIMIT ?
                """;
        String like = "%" + query.trim() + "%";
        List<User> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setString(3, query.trim());
            ps.setInt(4, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapUser(rs));
                }
            }
        }
        return list;
    }

    public static User mapUser(ResultSet rs) throws SQLException {
        Timestamp lastSeenTs = rs.getTimestamp("last_seen");
        Timestamp createdTs = rs.getTimestamp("created_at");
        return new User(
                (UUID) rs.getObject("id"),
                rs.getString("username"),
                rs.getString("display_name"),
                rs.getString("bio"),
                rs.getString("avatar_media_id"),
                UserStatus.valueOf(rs.getString("status")),
                lastSeenTs != null ? lastSeenTs.toInstant() : null,
                rs.getBoolean("hide_presence"),
                createdTs != null ? createdTs.toInstant() : Instant.now()
        );
    }
}
