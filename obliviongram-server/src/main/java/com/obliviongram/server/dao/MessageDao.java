package com.obliviongram.server.dao;

import com.obliviongram.server.config.DatabaseManager;
import com.obliviongram.shared.model.Message;
import com.obliviongram.shared.model.MessageType;
import com.obliviongram.shared.model.ReadStatus;

import java.sql.*;
import java.time.Instant;
import java.util.*;

/**
 * DAO for persisting, retrieving, editing, deleting, searching, and tracking receipts/reactions on messages.
 */
public class MessageDao {
    private final DatabaseManager db;

    public MessageDao(DatabaseManager db) {
        this.db = db;
    }

    public Message insert(Message msg) throws SQLException {
        String sql = """
                INSERT INTO messages (
                    id, chat_id, sender_id, message_type, content, media_id, media_file_name, media_size,
                    reply_to_id, forwarded_from_id, status, is_edited, is_deleted, sent_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE, FALSE, ?)
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, msg.getId());
            ps.setObject(2, msg.getChatId());
            ps.setObject(3, msg.getSenderId());
            ps.setString(4, msg.getType().name());
            ps.setString(5, msg.getContent() == null ? "" : msg.getContent());
            ps.setString(6, msg.getMediaId());
            ps.setString(7, msg.getMediaFileName());
            ps.setLong(8, msg.getMediaSize());
            ps.setObject(9, msg.getReplyToMessageId());
            ps.setObject(10, msg.getForwardedFromUserId());
            ps.setString(11, msg.getStatus().name());
            ps.setTimestamp(12, Timestamp.from(msg.getSentAt() == null ? Instant.now() : msg.getSentAt()));
            ps.executeUpdate();
        }
        return findById(msg.getId()).orElse(msg);
    }

    public Optional<Message> findById(UUID messageId) throws SQLException {
        String sql = baseSelectSql() + " WHERE m.id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, messageId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Message m = mapMessage(rs);
                    m.setReactions(loadReactions(c, m.getId()));
                    return Optional.of(m);
                }
            }
        }
        return Optional.empty();
    }

    public List<Message> listByChat(UUID chatId, int limit, int offset) throws SQLException {
        String sql = """
                SELECT * FROM (
                """ + baseSelectSql() + """
                    WHERE m.chat_id = ?
                    ORDER BY m.sent_at DESC
                    LIMIT ? OFFSET ?
                ) sub
                ORDER BY sub.sent_at ASC
                """;
        List<Message> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            ps.setInt(2, limit);
            ps.setInt(3, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Message m = mapMessage(rs);
                    m.setReactions(loadReactions(c, m.getId()));
                    list.add(m);
                }
            }
        }
        return list;
    }

    public List<Message> searchInChat(UUID chatId, String query, int limit) throws SQLException {
        String sql = baseSelectSql() + """
                WHERE m.chat_id = ? AND m.is_deleted = FALSE AND LOWER(m.content) LIKE LOWER(?)
                ORDER BY m.sent_at DESC
                LIMIT ?
                """;
        List<Message> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            ps.setString(2, "%" + query.trim() + "%");
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapMessage(rs));
                }
            }
        }
        return list;
    }

    public Message editContent(UUID messageId, String newContent) throws SQLException {
        String sql = "UPDATE messages SET content = ?, is_edited = TRUE, edited_at = NOW() WHERE id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, newContent);
            ps.setObject(2, messageId);
            ps.executeUpdate();
        }
        return findById(messageId).orElseThrow();
    }

    public Message softDelete(UUID messageId) throws SQLException {
        String sql = "UPDATE messages SET is_deleted = TRUE, content = '', media_id = NULL, media_file_name = NULL WHERE id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, messageId);
            ps.executeUpdate();
        }
        return findById(messageId).orElseThrow();
    }

    public void updateMessageStatus(UUID messageId, ReadStatus status) throws SQLException {
        String sql = "UPDATE messages SET status = ? WHERE id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setObject(2, messageId);
            ps.executeUpdate();
        }
    }

    /**
     * Marks all messages in a chat sent by other users up to now as READ for readerId.
     * Returns the list of message IDs whose status transitioned to READ.
     */
    public List<UUID> markChatRead(UUID chatId, UUID readerId) throws SQLException {
        List<UUID> updatedIds = new ArrayList<>();
        String findUnread = """
                SELECT m.id FROM messages m
                WHERE m.chat_id = ? AND m.sender_id <> ? AND m.is_deleted = FALSE
                  AND NOT EXISTS (
                      SELECT 1 FROM message_receipts mr
                      WHERE mr.message_id = m.id AND mr.user_id = ? AND mr.status = 'READ'
                  )
                """;
        String upsertReceipt = """
                INSERT INTO message_receipts (message_id, user_id, status, updated_at)
                VALUES (?, ?, 'READ', NOW())
                ON CONFLICT (message_id, user_id) DO UPDATE SET status = 'READ', updated_at = NOW()
                """;
        String updateMsg = "UPDATE messages SET status = 'READ' WHERE id = ?";

        try (Connection c = db.getConnection()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement(findUnread)) {
                    ps.setObject(1, chatId);
                    ps.setObject(2, readerId);
                    ps.setObject(3, readerId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            updatedIds.add((UUID) rs.getObject("id"));
                        }
                    }
                }
                if (!updatedIds.isEmpty()) {
                    try (PreparedStatement ps1 = c.prepareStatement(upsertReceipt);
                         PreparedStatement ps2 = c.prepareStatement(updateMsg)) {
                        for (UUID mid : updatedIds) {
                            ps1.setObject(1, mid);
                            ps1.setObject(2, readerId);
                            ps1.addBatch();
                            ps2.setObject(1, mid);
                            ps2.addBatch();
                        }
                        ps1.executeBatch();
                        ps2.executeBatch();
                    }
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
        return updatedIds;
    }

    public Map<String, Integer> toggleReaction(UUID messageId, UUID userId, String emoji) throws SQLException {
        String checkSql = "SELECT 1 FROM message_reactions WHERE message_id = ? AND user_id = ? AND emoji = ?";
        try (Connection c = db.getConnection()) {
            boolean exists;
            try (PreparedStatement ps = c.prepareStatement(checkSql)) {
                ps.setObject(1, messageId);
                ps.setObject(2, userId);
                ps.setString(3, emoji);
                try (ResultSet rs = ps.executeQuery()) {
                    exists = rs.next();
                }
            }
            if (exists) {
                try (PreparedStatement ps = c.prepareStatement(
                        "DELETE FROM message_reactions WHERE message_id = ? AND user_id = ? AND emoji = ?")) {
                    ps.setObject(1, messageId);
                    ps.setObject(2, userId);
                    ps.setString(3, emoji);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO message_reactions (message_id, user_id, emoji) VALUES (?, ?, ?)")) {
                    ps.setObject(1, messageId);
                    ps.setObject(2, userId);
                    ps.setString(3, emoji);
                    ps.executeUpdate();
                }
            }
            return loadReactions(c, messageId);
        }
    }

    private Map<String, Integer> loadReactions(Connection c, UUID messageId) throws SQLException {
        Map<String, Integer> map = new LinkedHashMap<>();
        String sql = "SELECT emoji, COUNT(*) AS cnt FROM message_reactions WHERE message_id = ? GROUP BY emoji ORDER BY cnt DESC";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, messageId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getString("emoji"), rs.getInt("cnt"));
                }
            }
        }
        return map;
    }

    private String baseSelectSql() {
        return """
                SELECT m.id, m.chat_id, m.sender_id, m.message_type, m.content, m.media_id,
                       m.media_file_name, m.media_size, m.reply_to_id, m.forwarded_from_id,
                       m.status, m.is_edited, m.is_deleted, m.sent_at, m.edited_at,
                       u.username AS sender_username, u.display_name AS sender_display_name,
                       rm.content AS reply_content, rm.message_type AS reply_type, rm.is_deleted AS reply_deleted,
                       fu.display_name AS forwarded_from_name
                FROM messages m
                JOIN users u ON u.id = m.sender_id
                LEFT JOIN messages rm ON rm.id = m.reply_to_id
                LEFT JOIN users fu ON fu.id = m.forwarded_from_id
                """;
    }

    private Message mapMessage(ResultSet rs) throws SQLException {
        Message m = new Message();
        m.setId((UUID) rs.getObject("id"));
        m.setChatId((UUID) rs.getObject("chat_id"));
        m.setSenderId((UUID) rs.getObject("sender_id"));
        m.setSenderUsername(rs.getString("sender_username"));
        m.setSenderDisplayName(rs.getString("sender_display_name"));
        m.setType(MessageType.valueOf(rs.getString("message_type")));
        m.setContent(rs.getString("content"));
        m.setMediaId(rs.getString("media_id"));
        m.setMediaFileName(rs.getString("media_file_name"));
        m.setMediaSize(rs.getLong("media_size"));
        m.setReplyToMessageId((UUID) rs.getObject("reply_to_id"));
        if (m.getReplyToMessageId() != null) {
            boolean replyDel = rs.getBoolean("reply_deleted");
            String rc = rs.getString("reply_content");
            String rt = rs.getString("reply_type");
            if (replyDel) m.setReplyPreview("Deleted message");
            else if (rc != null && !rc.isBlank()) m.setReplyPreview(rc);
            else m.setReplyPreview("[" + (rt != null ? rt : "Media") + "]");
        }
        m.setForwardedFromUserId((UUID) rs.getObject("forwarded_from_id"));
        m.setForwardedFromName(rs.getString("forwarded_from_name"));
        m.setStatus(ReadStatus.valueOf(rs.getString("status")));
        m.setEdited(rs.getBoolean("is_edited"));
        m.setDeleted(rs.getBoolean("is_deleted"));
        Timestamp sent = rs.getTimestamp("sent_at");
        m.setSentAt(sent != null ? sent.toInstant() : Instant.now());
        Timestamp edited = rs.getTimestamp("edited_at");
        m.setEditedAt(edited != null ? edited.toInstant() : null);
        return m;
    }
}
