package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a single message inside a private chat, group chat, or channel.
 */
public class Message {
    private UUID id;
    private UUID chatId;
    private UUID senderId;
    private String senderUsername;
    private String senderDisplayName;
    private MessageType type;
    private String content;
    private String mediaId;
    private String mediaFileName;
    private long mediaSize;
    private UUID replyToMessageId;
    private String replyPreview;
    private UUID forwardedFromUserId;
    private String forwardedFromName;
    private ReadStatus status;
    private boolean edited;
    private boolean deleted;
    private Instant sentAt;
    private Instant editedAt;
    private Map<String, Integer> reactions = new LinkedHashMap<>();

    public Message() {
    }

    public Message(UUID id, UUID chatId, UUID senderId, MessageType type, String content, Instant sentAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.chatId = Objects.requireNonNull(chatId, "chatId");
        this.senderId = Objects.requireNonNull(senderId, "senderId");
        this.type = type == null ? MessageType.TEXT : type;
        this.content = content == null ? "" : content;
        this.status = ReadStatus.SENT;
        this.sentAt = sentAt == null ? Instant.now() : sentAt;
    }

    public String getPreviewText() {
        if (deleted) {
            return "Message deleted";
        }
        return switch (type == null ? MessageType.TEXT : type) {
            case TEXT -> content == null ? "" : content;
            case IMAGE -> content != null && !content.isBlank() ? "[Photo] " + content : "[Photo]";
            case FILE -> "[File] " + (mediaFileName != null ? mediaFileName : "Attachment");
            case VOICE -> "[Voice message]";
            case VIDEO -> "[Video] " + (mediaFileName != null ? mediaFileName : "Clip");
            case GIF -> "[GIF]";
        };
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getChatId() { return chatId; }
    public void setChatId(UUID chatId) { this.chatId = chatId; }

    public UUID getSenderId() { return senderId; }
    public void setSenderId(UUID senderId) { this.senderId = senderId; }

    public String getSenderUsername() { return senderUsername; }
    public void setSenderUsername(String senderUsername) { this.senderUsername = senderUsername; }

    public String getSenderDisplayName() { return senderDisplayName; }
    public void setSenderDisplayName(String senderDisplayName) { this.senderDisplayName = senderDisplayName; }

    public MessageType getType() { return type; }
    public void setType(MessageType type) { this.type = type; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getMediaId() { return mediaId; }
    public void setMediaId(String mediaId) { this.mediaId = mediaId; }

    public String getMediaFileName() { return mediaFileName; }
    public void setMediaFileName(String mediaFileName) { this.mediaFileName = mediaFileName; }

    public long getMediaSize() { return mediaSize; }
    public void setMediaSize(long mediaSize) { this.mediaSize = mediaSize; }

    public UUID getReplyToMessageId() { return replyToMessageId; }
    public void setReplyToMessageId(UUID replyToMessageId) { this.replyToMessageId = replyToMessageId; }

    public String getReplyPreview() { return replyPreview; }
    public void setReplyPreview(String replyPreview) { this.replyPreview = replyPreview; }

    public UUID getForwardedFromUserId() { return forwardedFromUserId; }
    public void setForwardedFromUserId(UUID forwardedFromUserId) { this.forwardedFromUserId = forwardedFromUserId; }

    public String getForwardedFromName() { return forwardedFromName; }
    public void setForwardedFromName(String forwardedFromName) { this.forwardedFromName = forwardedFromName; }

    public ReadStatus getStatus() { return status; }
    public void setStatus(ReadStatus status) { this.status = status; }

    public boolean isEdited() { return edited; }
    public void setEdited(boolean edited) { this.edited = edited; }

    public boolean isDeleted() { return deleted; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }

    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }

    public Instant getEditedAt() { return editedAt; }
    public void setEditedAt(Instant editedAt) { this.editedAt = editedAt; }

    public Map<String, Integer> getReactions() { return reactions; }
    public void setReactions(Map<String, Integer> reactions) {
        this.reactions = reactions == null ? new LinkedHashMap<>() : new LinkedHashMap<>(reactions);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Message other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Message{id=" + id + ", chatId=" + chatId + ", senderId=" + senderId
                + ", type=" + type + ", status=" + status + ", edited=" + edited + ", deleted=" + deleted + "}";
    }
}
