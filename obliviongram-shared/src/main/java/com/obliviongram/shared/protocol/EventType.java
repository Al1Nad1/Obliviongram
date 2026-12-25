package com.obliviongram.shared.protocol;

/**
 * Real-time server-to-client push event types.
 */
public enum EventType {
    MESSAGE_NEW,
    MESSAGE_EDITED,
    MESSAGE_DELETED,
    MESSAGE_STATUS_UPDATED,
    REACTION_UPDATED,
    CHAT_CREATED,
    CHAT_UPDATED,
    MEMBER_UPDATED,
    USER_PRESENCE,
    TYPING_INDICATOR,
    STORY_NEW
}
