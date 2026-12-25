package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Lightweight sidebar summary for a chat, group, or channel.
 */
public class ChatSummary {
    private UUID chatId;
    private ChatType type;
    private String title;
    private String handle;
    private String description;
    private String avatarMediaId;
    private UUID peerUserId;
    private String peerUsername;
    private UserStatus peerStatus;
    private Instant peerLastSeen;
    private boolean peerHidePresence;
    private String lastMessagePreview;
    private Instant lastMessageAt;
    private int unreadCount;
    private boolean pinned;
    private boolean muted;
    private boolean archived;
    private MemberRole myRole;
    private int memberCount;

    public ChatSummary() {
    }

    public UUID getChatId() { return chatId; }
    public void setChatId(UUID chatId) { this.chatId = chatId; }

    public ChatType getType() { return type; }
    public void setType(ChatType type) { this.type = type; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getHandle() { return handle; }
    public void setHandle(String handle) { this.handle = handle; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getAvatarMediaId() { return avatarMediaId; }
    public void setAvatarMediaId(String avatarMediaId) { this.avatarMediaId = avatarMediaId; }

    public UUID getPeerUserId() { return peerUserId; }
    public void setPeerUserId(UUID peerUserId) { this.peerUserId = peerUserId; }

    public String getPeerUsername() { return peerUsername; }
    public void setPeerUsername(String peerUsername) { this.peerUsername = peerUsername; }

    public UserStatus getPeerStatus() { return peerHidePresence ? UserStatus.RECENTLY : peerStatus; }
    public void setPeerStatus(UserStatus peerStatus) { this.peerStatus = peerStatus; }

    public Instant getPeerLastSeen() { return peerHidePresence ? null : peerLastSeen; }
    public void setPeerLastSeen(Instant peerLastSeen) { this.peerLastSeen = peerLastSeen; }

    public boolean isPeerHidePresence() { return peerHidePresence; }
    public void setPeerHidePresence(boolean peerHidePresence) { this.peerHidePresence = peerHidePresence; }

    public String getLastMessagePreview() { return lastMessagePreview; }
    public void setLastMessagePreview(String lastMessagePreview) { this.lastMessagePreview = lastMessagePreview; }

    public Instant getLastMessageAt() { return lastMessageAt; }
    public void setLastMessageAt(Instant lastMessageAt) { this.lastMessageAt = lastMessageAt; }

    public int getUnreadCount() { return unreadCount; }
    public void setUnreadCount(int unreadCount) { this.unreadCount = unreadCount; }

    public boolean isPinned() { return pinned; }
    public void setPinned(boolean pinned) { this.pinned = pinned; }

    public boolean isMuted() { return muted; }
    public void setMuted(boolean muted) { this.muted = muted; }

    public boolean isArchived() { return archived; }
    public void setArchived(boolean archived) { this.archived = archived; }

    public MemberRole getMyRole() { return myRole; }
    public void setMyRole(MemberRole myRole) { this.myRole = myRole; }

    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }

    public boolean canCurrentUserPost() {
        if (type == ChatType.CHANNEL) {
            return myRole != null && myRole.canPostInChannel();
        }
        return true;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ChatSummary other)) return false;
        return Objects.equals(chatId, other.chatId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(chatId);
    }

    @Override
    public String toString() {
        return "ChatSummary{chatId=" + chatId + ", type=" + type + ", title='" + title + "', unread=" + unreadCount + "}";
    }
}
