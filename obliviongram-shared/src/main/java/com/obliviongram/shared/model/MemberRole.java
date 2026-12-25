package com.obliviongram.shared.model;

/**
 * Membership roles inside groups and channels.
 */
public enum MemberRole {
    OWNER,
    ADMIN,
    MODERATOR,
    MEMBER,
    SUBSCRIBER;

    public boolean canPostInChannel() {
        return this == OWNER || this == ADMIN;
    }

    public boolean canManageMembers() {
        return this == OWNER || this == ADMIN || this == MODERATOR;
    }

    public boolean canAssignRoles() {
        return this == OWNER;
    }

    public boolean canModerateMessages() {
        return this == OWNER || this == ADMIN || this == MODERATOR;
    }
}
