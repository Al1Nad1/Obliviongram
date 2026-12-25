package com.obliviongram.shared.protocol;

/**
 * Exhaustive list of client-to-server request actions.
 * Shared by both server and client so protocol names can never drift.
 */
public enum RequestType {
    // Authentication & Account
    REGISTER,
    LOGIN,
    LOGOUT,
    GET_ME,
    UPDATE_PROFILE,
    GET_USER_PROFILE,

    // Search
    SEARCH_ALL,
    SEARCH_MESSAGES,

    // Chats, Groups, Channels
    LIST_CHATS,
    START_PRIVATE_CHAT,
    CREATE_GROUP,
    CREATE_CHANNEL,
    GET_CHAT_DETAILS,
    JOIN_CHAT,
    LEAVE_CHAT,
    ADD_MEMBER,
    REMOVE_MEMBER,
    UPDATE_MEMBER_ROLE,
    UPDATE_CHAT_SETTINGS,

    // Messages
    GET_MESSAGES,
    SEND_MESSAGE,
    EDIT_MESSAGE,
    DELETE_MESSAGE,
    FORWARD_MESSAGE,
    MARK_READ,
    TYPING,
    TOGGLE_REACTION,

    // Media Transfer
    UPLOAD_MEDIA,
    DOWNLOAD_MEDIA,

    // Contacts
    LIST_CONTACTS,
    ADD_CONTACT,
    REMOVE_CONTACT,

    // Stories
    LIST_STORIES,
    CREATE_STORY
}
