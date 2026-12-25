package com.obliviongram.server.dao;

import com.obliviongram.server.config.DatabaseManager;
import com.obliviongram.server.factory.ChatFactory;
import com.obliviongram.shared.model.*;

import java.sql.*;
import java.time.Instant;
import java.util.*;

/**
 * DAO for PrivateChat, GroupChat, Channel, memberships, and sidebar ChatSummary projections.
 */
public class ChatDao {
    private final DatabaseManager db;

    public ChatDao(DatabaseManager db) {
        this.db = db;
    }

    public UUID getOrCreatePrivateChat(UUID userA, UUID userB) throws SQLException {
        // Use canonical string comparison to match PostgreSQL's unsigned 128-bit UUID ordering.
        boolean aFirst = userA.toString().compareTo(userB.toString()) < 0;
        UUID low = aFirst ? userA : userB;
        UUID high = aFirst ? userB : userA;

        try (Connection c = db.getConnection()) {
            c.setAutoCommit(false);
            try {
                String findSql = "SELECT chat_id FROM private_chat_pairs WHERE user_low_id = ? AND user_high_id = ?";
                try (PreparedStatement ps = c.prepareStatement(findSql)) {
                    ps.setObject(1, low);
                    ps.setObject(2, high);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            UUID existingId = (UUID) rs.getObject("chat_id");
                            c.commit();
                            return existingId;
                        }
                    }
                }

                UUID chatId = UUID.randomUUID();
                String insertChat = "INSERT INTO chats (id, type, title, creator_id, is_public) VALUES (?, 'PRIVATE', '', ?, FALSE)";
                try (PreparedStatement ps = c.prepareStatement(insertChat)) {
                    ps.setObject(1, chatId);
                    ps.setObject(2, userA);
                    ps.executeUpdate();
                }

                String insertPair = "INSERT INTO private_chat_pairs (user_low_id, user_high_id, chat_id) VALUES (?, ?, ?)";
                try (PreparedStatement ps = c.prepareStatement(insertPair)) {
                    ps.setObject(1, low);
                    ps.setObject(2, high);
                    ps.setObject(3, chatId);
                    ps.executeUpdate();
                }

                String insertMember = "INSERT INTO chat_members (chat_id, user_id, role) VALUES (?, ?, 'MEMBER') ON CONFLICT DO NOTHING";
                try (PreparedStatement ps = c.prepareStatement(insertMember)) {
                    ps.setObject(1, chatId);
                    ps.setObject(2, userA);
                    ps.addBatch();
                    ps.setObject(1, chatId);
                    ps.setObject(2, userB);
                    ps.addBatch();
                    ps.executeBatch();
                }

                c.commit();
                return chatId;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public UUID createGroupOrChannel(ChatType type, String title, String handle, String description,
                                     String avatarMediaId, UUID creatorId, boolean isPublic,
                                     List<UUID> initialMembers) throws SQLException {
        if (type == ChatType.PRIVATE) {
            throw new IllegalArgumentException("Use getOrCreatePrivateChat for PRIVATE chats.");
        }
        UUID chatId = UUID.randomUUID();
        String normalizedHandle = (handle == null || handle.isBlank()) ? null : handle.trim().toLowerCase();

        try (Connection c = db.getConnection()) {
            c.setAutoCommit(false);
            try {
                String insertChat = """
                        INSERT INTO chats (id, type, title, handle, description, avatar_media_id, creator_id, is_public)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """;
                try (PreparedStatement ps = c.prepareStatement(insertChat)) {
                    ps.setObject(1, chatId);
                    ps.setString(2, type.name());
                    ps.setString(3, title.trim());
                    ps.setString(4, normalizedHandle);
                    ps.setString(5, description == null ? "" : description.trim());
                    ps.setString(6, avatarMediaId);
                    ps.setObject(7, creatorId);
                    ps.setBoolean(8, isPublic);
                    ps.executeUpdate();
                }

                String insertMember = "INSERT INTO chat_members (chat_id, user_id, role) VALUES (?, ?, ?) ON CONFLICT DO NOTHING";
                try (PreparedStatement ps = c.prepareStatement(insertMember)) {
                    ps.setObject(1, chatId);
                    ps.setObject(2, creatorId);
                    ps.setString(3, MemberRole.OWNER.name());
                    ps.executeUpdate();

                    if (initialMembers != null) {
                        MemberRole defaultRole = (type == ChatType.CHANNEL) ? MemberRole.SUBSCRIBER : MemberRole.MEMBER;
                        for (UUID memberId : initialMembers) {
                            if (memberId == null || memberId.equals(creatorId)) continue;
                            ps.setObject(1, chatId);
                            ps.setObject(2, memberId);
                            ps.setString(3, defaultRole.name());
                            ps.executeUpdate();
                        }
                    }
                }

                c.commit();
                return chatId;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public Optional<Chat> findChatById(UUID chatId) throws SQLException {
        String sql = """
                SELECT c.id, c.type, c.title, c.handle, c.description, c.avatar_media_id, c.creator_id, c.is_public, c.created_at,
                       p.user_low_id, p.user_high_id
                FROM chats c
                LEFT JOIN private_chat_pairs p ON p.chat_id = c.id
                WHERE c.id = ?
                """;
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                ChatType type = ChatType.valueOf(rs.getString("type"));
                Timestamp createdTs = rs.getTimestamp("created_at");
                UUID creatorOrOne = type == ChatType.PRIVATE
                        ? (UUID) rs.getObject("user_low_id")
                        : (UUID) rs.getObject("creator_id");
                UUID userTwo = (UUID) rs.getObject("user_high_id");
                Chat chat = ChatFactory.create(
                        type,
                        (UUID) rs.getObject("id"),
                        rs.getString("title"),
                        rs.getString("handle"),
                        rs.getString("description"),
                        rs.getString("avatar_media_id"),
                        creatorOrOne,
                        userTwo,
                        rs.getBoolean("is_public"),
                        createdTs != null ? createdTs.toInstant() : Instant.now()
                );
                return Optional.of(chat);
            }
        }
    }

    public Optional<MemberRole> findMemberRole(UUID chatId, UUID userId) throws SQLException {
        String sql = "SELECT role FROM chat_members WHERE chat_id = ? AND user_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            ps.setObject(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(MemberRole.valueOf(rs.getString("role")));
            }
        }
        return Optional.empty();
    }

    public void addMember(UUID chatId, UUID userId, MemberRole role) throws SQLException {
        String sql = "INSERT INTO chat_members (chat_id, user_id, role) VALUES (?, ?, ?) ON CONFLICT (chat_id, user_id) DO NOTHING";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            ps.setObject(2, userId);
            ps.setString(3, role.name());
            ps.executeUpdate();
        }
    }

    public boolean removeMember(UUID chatId, UUID userId) throws SQLException {
        String sql = "DELETE FROM chat_members WHERE chat_id = ? AND user_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            ps.setObject(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public void updateMemberRole(UUID chatId, UUID userId, MemberRole role) throws SQLException {
        String sql = "UPDATE chat_members SET role = ? WHERE chat_id = ? AND user_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, role.name());
            ps.setObject(2, chatId);
            ps.setObject(3, userId);
            ps.executeUpdate();
        }
    }

    public void updateMemberPreferences(UUID chatId, UUID userId, Boolean pinned, Boolean muted, Boolean archived) throws SQLException {
        String sql = """
                UPDATE chat_members
                SET pinned = COALESCE(?, pinned),
                    muted = COALESCE(?, muted),
                    archived = COALESCE(?, archived)
                WHERE chat_id = ? AND user_id = ?
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (pinned == null) ps.setNull(1, Types.BOOLEAN); else ps.setBoolean(1, pinned);
            if (muted == null) ps.setNull(2, Types.BOOLEAN); else ps.setBoolean(2, muted);
            if (archived == null) ps.setNull(3, Types.BOOLEAN); else ps.setBoolean(3, archived);
            ps.setObject(4, chatId);
            ps.setObject(5, userId);
            ps.executeUpdate();
        }
    }

    public void updateChatMetadata(UUID chatId, String title, String description, String avatarMediaId) throws SQLException {
        String sql = """
                UPDATE chats
                SET title = COALESCE(?, title),
                    description = COALESCE(?, description),
                    avatar_media_id = COALESCE(?, avatar_media_id)
                WHERE id = ?
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, title);
            ps.setString(2, description);
            ps.setString(3, avatarMediaId);
            ps.setObject(4, chatId);
            ps.executeUpdate();
        }
    }

    public Set<UUID> getMemberIds(UUID chatId) throws SQLException {
        Set<UUID> ids = new LinkedHashSet<>();
        String sql = "SELECT user_id FROM chat_members WHERE chat_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ids.add((UUID) rs.getObject("user_id"));
            }
        }
        return ids;
    }

    public List<ChatMember> listMembers(UUID chatId) throws SQLException {
        String sql = """
                SELECT cm.chat_id, cm.user_id, cm.role, cm.joined_at,
                       u.username, u.display_name, u.bio, u.avatar_media_id, u.status, u.last_seen, u.hide_presence
                FROM chat_members cm
                JOIN users u ON u.id = cm.user_id
                WHERE cm.chat_id = ?
                ORDER BY CASE cm.role
                    WHEN 'OWNER' THEN 1
                    WHEN 'ADMIN' THEN 2
                    WHEN 'MODERATOR' THEN 3
                    WHEN 'MEMBER' THEN 4
                    ELSE 5 END,
                    u.display_name ASC
                """;
        List<ChatMember> members = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, chatId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ChatMember m = new ChatMember();
                    m.setChatId((UUID) rs.getObject("chat_id"));
                    m.setUserId((UUID) rs.getObject("user_id"));
                    m.setUsername(rs.getString("username"));
                    m.setDisplayName(rs.getString("display_name"));
                    m.setBio(rs.getString("bio"));
                    m.setAvatarMediaId(rs.getString("avatar_media_id"));
                    m.setStatus(UserStatus.valueOf(rs.getString("status")));
                    Timestamp ls = rs.getTimestamp("last_seen");
                    m.setLastSeen(ls != null ? ls.toInstant() : null);
                    m.setHidePresence(rs.getBoolean("hide_presence"));
                    m.setRole(MemberRole.valueOf(rs.getString("role")));
                    Timestamp ja = rs.getTimestamp("joined_at");
                    m.setJoinedAt(ja != null ? ja.toInstant() : null);
                    members.add(m);
                }
            }
        }
        return members;
    }

    public List<ChatSummary> listChatsForUser(UUID userId) throws SQLException {
        String sql = """
                SELECT c.id AS chat_id, c.type, c.title, c.handle, c.description, c.avatar_media_id, c.created_at,
                       cm.role AS my_role, cm.pinned, cm.muted, cm.archived,
                       (SELECT COUNT(*) FROM chat_members cm2 WHERE cm2.chat_id = c.id) AS member_count,
                       peer.id AS peer_id, peer.username AS peer_username, peer.display_name AS peer_display_name,
                       peer.avatar_media_id AS peer_avatar, peer.status AS peer_status,
                       peer.last_seen AS peer_last_seen, peer.hide_presence AS peer_hide_presence,
                       lm.message_type AS last_msg_type, lm.content AS last_msg_content,
                       lm.media_file_name AS last_media_name, lm.is_deleted AS last_deleted, lm.sent_at AS last_sent_at,
                       (SELECT COUNT(*) FROM messages m
                        WHERE m.chat_id = c.id AND m.sender_id <> ? AND m.is_deleted = FALSE
                          AND NOT EXISTS (
                              SELECT 1 FROM message_receipts mr
                              WHERE mr.message_id = m.id AND mr.user_id = ? AND mr.status = 'READ'
                          )) AS unread_count
                FROM chat_members cm
                JOIN chats c ON c.id = cm.chat_id
                LEFT JOIN private_chat_pairs p ON p.chat_id = c.id
                LEFT JOIN users peer ON c.type = 'PRIVATE'
                    AND peer.id = CASE WHEN p.user_low_id = ? THEN p.user_high_id ELSE p.user_low_id END
                LEFT JOIN LATERAL (
                    SELECT message_type, content, media_file_name, is_deleted, sent_at
                    FROM messages
                    WHERE chat_id = c.id
                    ORDER BY sent_at DESC
                    LIMIT 1
                ) lm ON TRUE
                WHERE cm.user_id = ?
                ORDER BY cm.pinned DESC, COALESCE(lm.sent_at, c.created_at) DESC
                """;
        List<ChatSummary> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, userId);
            ps.setObject(2, userId);
            ps.setObject(3, userId);
            ps.setObject(4, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapSummary(rs));
                }
            }
        }
        return list;
    }

    public Optional<ChatSummary> getChatSummaryForUser(UUID chatId, UUID userId) throws SQLException {
        return listChatsForUser(userId).stream()
                .filter(s -> s.getChatId().equals(chatId))
                .findFirst();
    }

    public List<ChatSummary> searchPublicGroupsAndChannels(String query, int limit) throws SQLException {
        String sql = """
                SELECT c.id AS chat_id, c.type, c.title, c.handle, c.description, c.avatar_media_id, c.created_at,
                       (SELECT COUNT(*) FROM chat_members cm2 WHERE cm2.chat_id = c.id) AS member_count
                FROM chats c
                WHERE c.type IN ('GROUP', 'CHANNEL')
                  AND c.is_public = TRUE
                  AND (LOWER(c.title) LIKE LOWER(?) OR LOWER(COALESCE(c.handle, '')) LIKE LOWER(?) OR CAST(c.id AS TEXT) = ?)
                ORDER BY c.title ASC
                LIMIT ?
                """;
        String like = "%" + query.trim() + "%";
        List<ChatSummary> results = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setString(3, query.trim());
            ps.setInt(4, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ChatSummary s = new ChatSummary();
                    s.setChatId((UUID) rs.getObject("chat_id"));
                    s.setType(ChatType.valueOf(rs.getString("type")));
                    s.setTitle(rs.getString("title"));
                    s.setHandle(rs.getString("handle"));
                    s.setDescription(rs.getString("description"));
                    s.setAvatarMediaId(rs.getString("avatar_media_id"));
                    s.setMemberCount(rs.getInt("member_count"));
                    results.add(s);
                }
            }
        }
        return results;
    }

    private ChatSummary mapSummary(ResultSet rs) throws SQLException {
        ChatSummary s = new ChatSummary();
        ChatType type = ChatType.valueOf(rs.getString("type"));
        s.setChatId((UUID) rs.getObject("chat_id"));
        s.setType(type);
        s.setHandle(rs.getString("handle"));
        s.setDescription(rs.getString("description"));
        s.setMyRole(MemberRole.valueOf(rs.getString("my_role")));
        s.setPinned(rs.getBoolean("pinned"));
        s.setMuted(rs.getBoolean("muted"));
        s.setArchived(rs.getBoolean("archived"));
        s.setMemberCount(rs.getInt("member_count"));
        s.setUnreadCount(rs.getInt("unread_count"));

        if (type == ChatType.PRIVATE) {
            s.setPeerUserId((UUID) rs.getObject("peer_id"));
            s.setPeerUsername(rs.getString("peer_username"));
            String peerName = rs.getString("peer_display_name");
            s.setTitle(peerName != null ? peerName : "Deleted User");
            s.setAvatarMediaId(rs.getString("peer_avatar"));
            String st = rs.getString("peer_status");
            s.setPeerStatus(st != null ? UserStatus.valueOf(st) : UserStatus.OFFLINE);
            Timestamp ls = rs.getTimestamp("peer_last_seen");
            s.setPeerLastSeen(ls != null ? ls.toInstant() : null);
            s.setPeerHidePresence(rs.getBoolean("peer_hide_presence"));
        } else {
            s.setTitle(rs.getString("title"));
            s.setAvatarMediaId(rs.getString("avatar_media_id"));
        }

        Timestamp lastSent = rs.getTimestamp("last_sent_at");
        Timestamp created = rs.getTimestamp("created_at");
        s.setLastMessageAt(lastSent != null ? lastSent.toInstant() : (created != null ? created.toInstant() : Instant.now()));

        String lastTypeStr = rs.getString("last_msg_type");
        if (lastTypeStr != null) {
            Message tmp = new Message();
            tmp.setType(MessageType.valueOf(lastTypeStr));
            tmp.setContent(rs.getString("last_msg_content"));
            tmp.setMediaFileName(rs.getString("last_media_name"));
            tmp.setDeleted(rs.getBoolean("last_deleted"));
            s.setLastMessagePreview(tmp.getPreviewText());
        } else {
            s.setLastMessagePreview(type == ChatType.CHANNEL ? "Channel created" : "No messages yet");
        }
        return s;
    }
}
