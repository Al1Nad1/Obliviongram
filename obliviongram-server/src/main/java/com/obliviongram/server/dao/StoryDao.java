package com.obliviongram.server.dao;

import com.obliviongram.server.config.DatabaseManager;
import com.obliviongram.shared.model.Story;

import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * DAO for ephemeral 24-hour user stories.
 */
public class StoryDao {
    private final DatabaseManager db;

    public StoryDao(DatabaseManager db) {
        this.db = db;
    }

    public Story create(UUID userId, String mediaId, String mediaType, String caption, Instant expiresAt) throws SQLException {
        UUID id = UUID.randomUUID();
        String sql = """
                INSERT INTO stories (id, user_id, media_id, media_type, caption, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, NOW(), ?)
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.setObject(2, userId);
            ps.setString(3, mediaId);
            ps.setString(4, mediaType == null ? "TEXT" : mediaType);
            ps.setString(5, caption == null ? "" : caption);
            ps.setTimestamp(6, Timestamp.from(expiresAt));
            ps.executeUpdate();
        }
        return listVisibleStories(userId).stream()
                .filter(s -> s.getId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    public List<Story> listVisibleStories(UUID viewerId) throws SQLException {
        String sql = """
                SELECT s.id, s.user_id, s.media_id, s.media_type, s.caption, s.created_at, s.expires_at,
                       u.username, u.display_name, u.avatar_media_id
                FROM stories s
                JOIN users u ON u.id = s.user_id
                WHERE s.expires_at > NOW()
                  AND (
                      s.user_id = ?
                      OR EXISTS (SELECT 1 FROM contacts ct WHERE ct.owner_id = ? AND ct.contact_user_id = s.user_id)
                      OR EXISTS (
                          SELECT 1 FROM private_chat_pairs p
                          WHERE (p.user_low_id = ? AND p.user_high_id = s.user_id)
                             OR (p.user_high_id = ? AND p.user_low_id = s.user_id)
                      )
                  )
                ORDER BY s.created_at DESC
                """;
        List<Story> stories = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, viewerId);
            ps.setObject(2, viewerId);
            ps.setObject(3, viewerId);
            ps.setObject(4, viewerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Story s = new Story();
                    s.setId((UUID) rs.getObject("id"));
                    s.setUserId((UUID) rs.getObject("user_id"));
                    s.setUsername(rs.getString("username"));
                    s.setDisplayName(rs.getString("display_name"));
                    s.setAvatarMediaId(rs.getString("avatar_media_id"));
                    s.setMediaId(rs.getString("media_id"));
                    s.setMediaType(rs.getString("media_type"));
                    s.setCaption(rs.getString("caption"));
                    s.setCreatedAt(rs.getTimestamp("created_at").toInstant());
                    s.setExpiresAt(rs.getTimestamp("expires_at").toInstant());
                    stories.add(s);
                }
            }
        }
        return stories;
    }
}
