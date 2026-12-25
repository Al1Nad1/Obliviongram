package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Projection of a user's membership inside a group or channel.
 */
public class ChatMember {
    private UUID chatId;
    private UUID userId;
    private String username;
    private String displayName;
    private String bio;
    private String avatarMediaId;
    private UserStatus status;
    private Instant lastSeen;
    private boolean hidePresence;
    private MemberRole role;
    private Instant joinedAt;

    public ChatMember() {
    }

    public UUID getChatId() { return chatId; }
    public void setChatId(UUID chatId) { this.chatId = chatId; }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public String getAvatarMediaId() { return avatarMediaId; }
    public void setAvatarMediaId(String avatarMediaId) { this.avatarMediaId = avatarMediaId; }

    public UserStatus getStatus() { return hidePresence ? UserStatus.RECENTLY : status; }
    public void setStatus(UserStatus status) { this.status = status; }

    public Instant getLastSeen() { return hidePresence ? null : lastSeen; }
    public void setLastSeen(Instant lastSeen) { this.lastSeen = lastSeen; }

    public boolean isHidePresence() { return hidePresence; }
    public void setHidePresence(boolean hidePresence) { this.hidePresence = hidePresence; }

    public MemberRole getRole() { return role; }
    public void setRole(MemberRole role) { this.role = role; }

    public Instant getJoinedAt() { return joinedAt; }
    public void setJoinedAt(Instant joinedAt) { this.joinedAt = joinedAt; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ChatMember other)) return false;
        return Objects.equals(chatId, other.chatId) && Objects.equals(userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(chatId, userId);
    }

    @Override
    public String toString() {
        return "ChatMember{username='@" + username + "', role=" + role + "}";
    }
}
