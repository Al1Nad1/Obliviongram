package com.obliviongram.server.net;

import com.obliviongram.shared.protocol.Packet;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry mapping online user UUIDs to their active ClientSessions.
 * Supports multiple concurrent logins per user and targeted member-only broadcasts.
 */
public class SessionRegistry {
    private final ConcurrentHashMap<UUID, Set<ClientSession>> sessionsByUser = new ConcurrentHashMap<>();

    public void register(UUID userId, ClientSession session) {
        sessionsByUser.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    /**
     * Unregisters a session and returns true if this was the user's last active session.
     */
    public boolean unregister(UUID userId, ClientSession session) {
        if (userId == null) return false;
        Set<ClientSession> set = sessionsByUser.get(userId);
        if (set == null) return false;
        set.remove(session);
        if (set.isEmpty()) {
            sessionsByUser.remove(userId, set);
            return true;
        }
        return false;
    }

    public boolean isOnline(UUID userId) {
        Set<ClientSession> set = sessionsByUser.get(userId);
        return set != null && !set.isEmpty();
    }

    public void sendToUser(UUID userId, Packet event) {
        Set<ClientSession> set = sessionsByUser.get(userId);
        if (set == null) return;
        for (ClientSession s : set) {
            s.send(event);
        }
    }

    public void broadcastToUsers(Collection<UUID> userIds, Packet event, UUID excludeUserId) {
        if (userIds == null) return;
        for (UUID uid : userIds) {
            if (uid == null || uid.equals(excludeUserId)) continue;
            sendToUser(uid, event);
        }
    }

    public void broadcastToAllOnline(Packet event, UUID excludeUserId) {
        for (UUID uid : sessionsByUser.keySet()) {
            if (uid.equals(excludeUserId)) continue;
            sendToUser(uid, event);
        }
    }

    public void closeAll() {
        for (Set<ClientSession> set : sessionsByUser.values()) {
            for (ClientSession s : set) {
                s.close();
            }
        }
        sessionsByUser.clear();
    }
}
