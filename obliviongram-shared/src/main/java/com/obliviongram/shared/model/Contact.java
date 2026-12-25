package com.obliviongram.shared.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Explicitly saved contact entry belonging to a user.
 */
public class Contact {
    private UUID ownerId;
    private User user;
    private String alias;
    private Instant addedAt;

    public Contact() {
    }

    public Contact(UUID ownerId, User user, String alias, Instant addedAt) {
        this.ownerId = ownerId;
        this.user = user;
        this.alias = alias;
        this.addedAt = addedAt;
    }

    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getAlias() { return alias; }
    public void setAlias(String alias) { this.alias = alias; }

    public Instant getAddedAt() { return addedAt; }
    public void setAddedAt(Instant addedAt) { this.addedAt = addedAt; }

    public String getEffectiveName() {
        if (alias != null && !alias.isBlank()) return alias;
        return user != null ? user.getDisplayName() : "Unknown";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Contact other)) return false;
        return Objects.equals(ownerId, other.ownerId) && Objects.equals(user, other.user);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ownerId, user);
    }

    @Override
    public String toString() {
        return "Contact{alias='" + getEffectiveName() + "', user=" + (user != null ? user.getUsername() : "null") + "}";
    }
}
