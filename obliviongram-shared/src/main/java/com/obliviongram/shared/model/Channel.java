package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Broadcast channel where only the owner and designated admins may post,
 * while subscribers have read-only access.
 */
public class Channel extends Chat {
    private UUID ownerId;
    private boolean isPublic;
    private Map<UUID, MemberRole> subscribers = new LinkedHashMap<>();

    public Channel() {
    }

    public Channel(UUID id, String title, String handle, String description,
                   String avatarMediaId, UUID ownerId, boolean isPublic, Instant createdAt) {
        super(id, title, handle, description, avatarMediaId, createdAt);
        this.ownerId = ownerId;
        this.isPublic = isPublic;
    }

    @Override
    public ChatType getChatType() {
        return ChatType.CHANNEL;
    }

    @Override
    public boolean canUserPost(UUID userId, MemberRole role) {
        return userId != null && role != null && role.canPostInChannel();
    }

    @Override
    public boolean canManageMembers(MemberRole role) {
        return role == MemberRole.OWNER || role == MemberRole.ADMIN;
    }

    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }

    public boolean isPublic() { return isPublic; }
    public void setPublic(boolean isPublic) { this.isPublic = isPublic; }

    public Map<UUID, MemberRole> getSubscribers() {
        return Collections.unmodifiableMap(subscribers);
    }

    public void setSubscribers(Map<UUID, MemberRole> subscribers) {
        this.subscribers = subscribers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(subscribers);
    }
}
