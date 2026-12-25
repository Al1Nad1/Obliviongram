package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Abstract base class for all conversations in Obliviongram (PrivateChat, GroupChat, Channel).
 * Demonstrates abstraction, inheritance, encapsulation, and polymorphic permission checks.
 */
public abstract class Chat {
    protected UUID id;
    protected String title;
    protected String handle;
    protected String description;
    protected String avatarMediaId;
    protected Instant createdAt;
    protected List<Message> messageHistory = new ArrayList<>();

    protected Chat() {
    }

    protected Chat(UUID id, String title, String handle, String description,
                   String avatarMediaId, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.title = title == null ? "" : title;
        this.handle = handle;
        this.description = description == null ? "" : description;
        this.avatarMediaId = avatarMediaId;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
    }

    /** Polymorphic chat type discriminator. */
    public abstract ChatType getChatType();

    /** Polymorphic posting permission check enforced by subclasses. */
    public abstract boolean canUserPost(UUID userId, MemberRole role);

    /** Polymorphic membership management check enforced by subclasses. */
    public abstract boolean canManageMembers(MemberRole role);

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getHandle() { return handle; }
    public void setHandle(String handle) { this.handle = handle; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getAvatarMediaId() { return avatarMediaId; }
    public void setAvatarMediaId(String avatarMediaId) { this.avatarMediaId = avatarMediaId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public List<Message> getMessageHistory() {
        return Collections.unmodifiableList(messageHistory);
    }

    public void setMessageHistory(List<Message> messages) {
        this.messageHistory = messages == null ? new ArrayList<>() : new ArrayList<>(messages);
    }

    public void appendMessage(Message message) {
        if (message != null) {
            this.messageHistory.add(message);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Chat other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return getChatType() + "Chat{id=" + id + ", title='" + title + "', messages=" + messageHistory.size() + "}";
    }
}
