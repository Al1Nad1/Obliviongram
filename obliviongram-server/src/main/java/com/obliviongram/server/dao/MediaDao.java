package com.obliviongram.server.dao;

import com.obliviongram.server.config.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

/**
 * DAO for media file metadata persisted in PostgreSQL.
 */
public class MediaDao {
    private final DatabaseManager db;

    public MediaDao(DatabaseManager db) {
        this.db = db;
    }

    public record MediaRecord(String mediaId, UUID uploaderId, String originalName,
                              String mimeType, long sizeBytes, String storagePath) {}

    public void save(MediaRecord rec) throws SQLException {
        String sql = """
                INSERT INTO media_files (media_id, uploader_id, original_name, mime_type, size_bytes, storage_path)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, rec.mediaId());
            ps.setObject(2, rec.uploaderId());
            ps.setString(3, rec.originalName());
            ps.setString(4, rec.mimeType());
            ps.setLong(5, rec.sizeBytes());
            ps.setString(6, rec.storagePath());
            ps.executeUpdate();
        }
    }

    public Optional<MediaRecord> findById(String mediaId) throws SQLException {
        String sql = "SELECT media_id, uploader_id, original_name, mime_type, size_bytes, storage_path FROM media_files WHERE media_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, mediaId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new MediaRecord(
                            rs.getString("media_id"),
                            (UUID) rs.getObject("uploader_id"),
                            rs.getString("original_name"),
                            rs.getString("mime_type"),
                            rs.getLong("size_bytes"),
                            rs.getString("storage_path")
                    ));
                }
            }
        }
        return Optional.empty();
    }
}
