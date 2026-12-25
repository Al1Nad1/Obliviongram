package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Multi-user group conversation with creator/admin/moderator/member roles.
 */
public class GroupChat extends Chat {
    private UUID creatorId;
    private boolean isPublic;
    private Map<UUID, MemberRole> members = new LinkedHashMap<>();

    public GroupChat() {
    }

    public GroupChat(UUID id, String title, String handle, String description,
                     String avatarMediaId, UUID creatorId, boolean isPublic, Instant createdAt) {
        super(id, title, handle, description, avatarMediaId, createdAt);
        this.creatorId = creatorId;
        this.isPublic = isPublic;
    }

    @Override
    public ChatType getChatType() {
        return ChatType.GROUP;
    }

    @Override
    public boolean canUserPost(UUID userId, MemberRole role) {
        return userId != null && role != null;
    }

    @Override
    public boolean canManageMembers(MemberRole role) {
        return role != null && role.canManageMembers();
    }

    public UUID getCreatorId() { return creatorId; }
    public void setCreatorId(UUID creatorId) { this.creatorId = creatorId; }

    public boolean isPublic() { return isPublic; }
    public void setPublic(boolean isPublic) { this.isPublic = isPublic; }

    public Map<UUID, MemberRole> getMembers() {
        return Collections.unmodifiableMap(members);
    }

    public void setMembers(Map<UUID, MemberRole> members) {
        this.members = members == null ? new LinkedHashMap<>() : new LinkedHashMap<>(members);
    }
}
