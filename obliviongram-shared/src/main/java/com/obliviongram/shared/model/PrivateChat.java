package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One-to-one private conversation between exactly two users.
 */
public class PrivateChat extends Chat {
    private UUID userOneId;
    private UUID userTwoId;

    public PrivateChat() {
    }

    public PrivateChat(UUID id, UUID userOneId, UUID userTwoId, Instant createdAt) {
        super(id, "", null, "", null, createdAt);
        this.userOneId = Objects.requireNonNull(userOneId, "userOneId");
        this.userTwoId = Objects.requireNonNull(userTwoId, "userTwoId");
    }

    @Override
    public ChatType getChatType() {
        return ChatType.PRIVATE;
    }

    @Override
    public boolean canUserPost(UUID userId, MemberRole role) {
        return userId != null && (userId.equals(userOneId) || userId.equals(userTwoId));
    }

    @Override
    public boolean canManageMembers(MemberRole role) {
        return false;
    }

    public UUID getPeerId(UUID currentUserId) {
        if (currentUserId == null) return null;
        return currentUserId.equals(userOneId) ? userTwoId : userOneId;
    }

    public UUID getUserOneId() { return userOneId; }
    public void setUserOneId(UUID userOneId) { this.userOneId = userOneId; }

    public UUID getUserTwoId() { return userTwoId; }
    public void setUserTwoId(UUID userTwoId) { this.userTwoId = userTwoId; }
}
