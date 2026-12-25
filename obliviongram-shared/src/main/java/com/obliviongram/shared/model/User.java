package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a registered user account in Obliviongram.
 * Password hashes are intentionally excluded from this shared model to prevent accidental leakage.
 */
public class User {
    private UUID id;
    private String username;
    private String displayName;
    private String bio;
    private String avatarMediaId;
    private UserStatus status;
    private Instant lastSeen;
    private boolean hidePresence;
    private Instant createdAt;

    public User() {
    }

    public User(UUID id, String username, String displayName, String bio,
                String avatarMediaId, UserStatus status, Instant lastSeen,
                boolean hidePresence, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.username = Objects.requireNonNull(username, "username");
        this.displayName = (displayName == null || displayName.isBlank()) ? username : displayName;
        this.bio = bio == null ? "" : bio;
        this.avatarMediaId = avatarMediaId;
        this.status = status == null ? UserStatus.OFFLINE : status;
        this.lastSeen = lastSeen;
        this.hidePresence = hidePresence;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public String getAvatarMediaId() { return avatarMediaId; }
    public void setAvatarMediaId(String avatarMediaId) { this.avatarMediaId = avatarMediaId; }

    public UserStatus getStatus() { return hidePresence ? UserStatus.RECENTLY : status; }
    public UserStatus getRawStatus() { return status; }
    public void setStatus(UserStatus status) { this.status = status; }

    public Instant getLastSeen() { return hidePresence ? null : lastSeen; }
    public Instant getRawLastSeen() { return lastSeen; }
    public void setLastSeen(Instant lastSeen) { this.lastSeen = lastSeen; }

    public boolean isHidePresence() { return hidePresence; }
    public void setHidePresence(boolean hidePresence) { this.hidePresence = hidePresence; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "User{id=" + id + ", username='@" + username + "', displayName='" + displayName + "', status=" + getStatus() + "}";
    }
}
