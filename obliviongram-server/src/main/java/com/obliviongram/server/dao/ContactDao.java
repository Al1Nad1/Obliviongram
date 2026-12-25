package com.obliviongram.server.dao;

import com.obliviongram.server.config.DatabaseManager;
import com.obliviongram.shared.model.Contact;
import com.obliviongram.shared.model.User;

import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * DAO for user contacts management.
 */
public class ContactDao {
    private final DatabaseManager db;

    public ContactDao(DatabaseManager db) {
        this.db = db;
    }

    public void addContact(UUID ownerId, UUID contactUserId, String alias) throws SQLException {
        String sql = """
                INSERT INTO contacts (owner_id, contact_user_id, alias, added_at)
                VALUES (?, ?, ?, NOW())
                ON CONFLICT (owner_id, contact_user_id) DO UPDATE SET alias = EXCLUDED.alias
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, ownerId);
            ps.setObject(2, contactUserId);
            ps.setString(3, alias == null ? "" : alias.trim());
            ps.executeUpdate();
        }
    }

    public boolean removeContact(UUID ownerId, UUID contactUserId) throws SQLException {
        String sql = "DELETE FROM contacts WHERE owner_id = ? AND contact_user_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, ownerId);
            ps.setObject(2, contactUserId);
            return ps.executeUpdate() > 0;
        }
    }

    public List<Contact> listContacts(UUID ownerId) throws SQLException {
        String sql = """
                SELECT ct.owner_id, ct.alias, ct.added_at,
                       u.id, u.username, u.display_name, u.bio, u.avatar_media_id,
                       u.status, u.hide_presence, u.last_seen, u.created_at
                FROM contacts ct
                JOIN users u ON u.id = ct.contact_user_id
                WHERE ct.owner_id = ?
                ORDER BY COALESCE(NULLIF(ct.alias, ''), u.display_name) ASC
                """;
        List<Contact> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, ownerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    User u = UserDao.mapUser(rs);
                    Timestamp added = rs.getTimestamp("added_at");
                    list.add(new Contact(
                            (UUID) rs.getObject("owner_id"),
                            u,
                            rs.getString("alias"),
                            added != null ? added.toInstant() : Instant.now()
                    ));
                }
            }
        }
        return list;
    }
}
