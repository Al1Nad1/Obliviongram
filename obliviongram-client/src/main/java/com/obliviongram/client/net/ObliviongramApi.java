package com.obliviongram.client.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.obliviongram.shared.model.*;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import com.obliviongram.shared.protocol.RequestType;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static com.obliviongram.shared.protocol.ProtocolCodec.*;

/**
 * Strongly-typed client facade wrapping all Obliviongram server actions.
 */
public final class ObliviongramApi {
    private static final Type CHAT_LIST_TYPE = new TypeToken<List<ChatSummary>>() {}.getType();
    private static final Type USER_LIST_TYPE = new TypeToken<List<User>>() {}.getType();
    private static final Type MEMBER_LIST_TYPE = new TypeToken<List<ChatMember>>() {}.getType();
    private static final Type MESSAGE_LIST_TYPE = new TypeToken<List<Message>>() {}.getType();
    private static final Type CONTACT_LIST_TYPE = new TypeToken<List<Contact>>() {}.getType();
    private static final Type STORY_LIST_TYPE = new TypeToken<List<Story>>() {}.getType();

    private final SocketClient client;

    public ObliviongramApi(SocketClient client) {
        this.client = client;
    }

    public record SearchResults(List<User> users, List<ChatSummary> chats) {}
    public record ChatDetailsDto(UUID chatId, ChatType type, String title, String handle, String description,
                                 String avatarMediaId, MemberRole myRole, List<ChatMember> members) {}
    public record UploadedMedia(String mediaId, String fileName, String mimeType, long sizeBytes) {}
    public record DownloadedMedia(String mediaId, String fileName, String mimeType, long sizeBytes, byte[] bytes) {}

    private Packet requireOk(Packet resp) {
        if (!resp.isOk()) {
            throw new CompletionException(new RuntimeException(
                    resp.getErrorMessage() != null ? resp.getErrorMessage() : resp.getErrorCode()));
        }
        return resp;
    }

    public CompletableFuture<User> register(String username, String displayName, String password, String bio) {
        JsonObject p = obj();
        p.addProperty("username", username);
        p.addProperty("displayName", displayName);
        p.addProperty("password", password);
        p.addProperty("bio", bio == null ? "" : bio);
        return client.request(RequestType.REGISTER, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("user"), User.class));
    }

    public CompletableFuture<User> login(String username, String password) {
        JsonObject p = obj();
        p.addProperty("username", username);
        p.addProperty("password", password);
        return client.request(RequestType.LOGIN, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("user"), User.class));
    }

    public CompletableFuture<Void> logout() {
        return client.request(RequestType.LOGOUT, obj()).thenApply(r -> null);
    }

    public CompletableFuture<User> updateProfile(String displayName, String bio, String avatarMediaId, Boolean hidePresence) {
        JsonObject p = obj();
        if (displayName != null) p.addProperty("displayName", displayName);
        if (bio != null) p.addProperty("bio", bio);
        if (avatarMediaId != null) p.addProperty("avatarMediaId", avatarMediaId);
        if (hidePresence != null) p.addProperty("hidePresence", hidePresence);
        return client.request(RequestType.UPDATE_PROFILE, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("user"), User.class));
    }

    public CompletableFuture<User> getUserProfile(UUID userId) {
        JsonObject p = obj();
        p.addProperty("userId", userId.toString());
        return client.request(RequestType.GET_USER_PROFILE, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("user"), User.class));
    }

    public CompletableFuture<SearchResults> searchAll(String query) {
        JsonObject p = obj();
        p.addProperty("query", query);
        return client.request(RequestType.SEARCH_ALL, p)
                .thenApply(this::requireOk)
                .thenApply(r -> new SearchResults(
                        fromJson(r.getPayload().get("users"), USER_LIST_TYPE),
                        fromJson(r.getPayload().get("chats"), CHAT_LIST_TYPE)
                ));
    }

    public CompletableFuture<List<Message>> searchMessages(UUID chatId, String query) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        p.addProperty("query", query);
        return client.request(RequestType.SEARCH_MESSAGES, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("messages"), MESSAGE_LIST_TYPE));
    }

    public CompletableFuture<List<ChatSummary>> listChats() {
        return client.request(RequestType.LIST_CHATS, obj())
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("chats"), CHAT_LIST_TYPE));
    }

    public CompletableFuture<ChatSummary> startPrivateChat(String targetUsernameOrId) {
        JsonObject p = obj();
        p.addProperty("target", targetUsernameOrId);
        return client.request(RequestType.START_PRIVATE_CHAT, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("chat"), ChatSummary.class));
    }

    public CompletableFuture<ChatSummary> createGroup(String title, String handle, String description,
                                                      String avatarMediaId, boolean isPublic, List<String> members) {
        JsonObject p = obj();
        p.addProperty("title", title);
        if (handle != null && !handle.isBlank()) p.addProperty("handle", handle);
        p.addProperty("description", description == null ? "" : description);
        if (avatarMediaId != null) p.addProperty("avatarMediaId", avatarMediaId);
        p.addProperty("isPublic", isPublic);
        JsonArray arr = new JsonArray();
        if (members != null) members.forEach(arr::add);
        p.add("members", arr);
        return client.request(RequestType.CREATE_GROUP, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("chat"), ChatSummary.class));
    }

    public CompletableFuture<ChatSummary> createChannel(String title, String handle, String description,
                                                        String avatarMediaId, boolean isPublic) {
        JsonObject p = obj();
        p.addProperty("title", title);
        if (handle != null && !handle.isBlank()) p.addProperty("handle", handle);
        p.addProperty("description", description == null ? "" : description);
        if (avatarMediaId != null) p.addProperty("avatarMediaId", avatarMediaId);
        p.addProperty("isPublic", isPublic);
        return client.request(RequestType.CREATE_CHANNEL, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("chat"), ChatSummary.class));
    }

    public CompletableFuture<ChatDetailsDto> getChatDetails(UUID chatId) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        return client.request(RequestType.GET_CHAT_DETAILS, p)
                .thenApply(this::requireOk)
                .thenApply(r -> {
                    JsonObject pl = r.getPayload();
                    String roleStr = getString(pl, "myRole");
                    return new ChatDetailsDto(
                            getUuid(pl, "chatId"),
                            ChatType.valueOf(getString(pl, "type")),
                            getString(pl, "title"),
                            getString(pl, "handle"),
                            getString(pl, "description"),
                            getString(pl, "avatarMediaId"),
                            roleStr != null ? MemberRole.valueOf(roleStr) : null,
                            fromJson(pl.get("members"), MEMBER_LIST_TYPE)
                    );
                });
    }

    public CompletableFuture<ChatSummary> joinChat(UUID chatId) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        return client.request(RequestType.JOIN_CHAT, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("chat"), ChatSummary.class));
    }

    public CompletableFuture<Void> leaveChat(UUID chatId) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        return client.request(RequestType.LEAVE_CHAT, p).thenApply(this::requireOk).thenApply(r -> null);
    }

    public CompletableFuture<User> addMember(UUID chatId, String target) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        p.addProperty("target", target);
        return client.request(RequestType.ADD_MEMBER, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("user"), User.class));
    }

    public CompletableFuture<Void> removeMember(UUID chatId, UUID userId) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        p.addProperty("userId", userId.toString());
        return client.request(RequestType.REMOVE_MEMBER, p).thenApply(this::requireOk).thenApply(r -> null);
    }

    public CompletableFuture<Void> updateMemberRole(UUID chatId, UUID userId, MemberRole role) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        p.addProperty("userId", userId.toString());
        p.addProperty("role", role.name());
        return client.request(RequestType.UPDATE_MEMBER_ROLE, p).thenApply(this::requireOk).thenApply(r -> null);
    }

    public CompletableFuture<Void> updateChatSettings(UUID chatId, Boolean pinned, Boolean muted, Boolean archived,
                                                      String title, String description, String avatarMediaId) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        if (pinned != null) p.addProperty("pinned", pinned);
        if (muted != null) p.addProperty("muted", muted);
        if (archived != null) p.addProperty("archived", archived);
        if (title != null) p.addProperty("title", title);
        if (description != null) p.addProperty("description", description);
        if (avatarMediaId != null) p.addProperty("avatarMediaId", avatarMediaId);
        return client.request(RequestType.UPDATE_CHAT_SETTINGS, p).thenApply(this::requireOk).thenApply(r -> null);
    }

    public CompletableFuture<List<Message>> getMessages(UUID chatId, int limit, int offset) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        p.addProperty("limit", limit);
        p.addProperty("offset", offset);
        return client.request(RequestType.GET_MESSAGES, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("messages"), MESSAGE_LIST_TYPE));
    }

    public CompletableFuture<Message> sendMessage(UUID chatId, MessageType type, String content,
                                                  String mediaId, String mediaFileName, long mediaSize,
                                                  UUID replyToMessageId) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        p.addProperty("type", type.name());
        if (content != null) p.addProperty("content", content);
        if (mediaId != null) p.addProperty("mediaId", mediaId);
        if (mediaFileName != null) p.addProperty("mediaFileName", mediaFileName);
        p.addProperty("mediaSize", mediaSize);
        if (replyToMessageId != null) p.addProperty("replyToMessageId", replyToMessageId.toString());
        return client.request(RequestType.SEND_MESSAGE, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("message"), Message.class));
    }

    public CompletableFuture<Message> editMessage(UUID messageId, String newContent) {
        JsonObject p = obj();
        p.addProperty("messageId", messageId.toString());
        p.addProperty("content", newContent);
        return client.request(RequestType.EDIT_MESSAGE, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("message"), Message.class));
    }

    public CompletableFuture<Message> deleteMessage(UUID messageId) {
        JsonObject p = obj();
        p.addProperty("messageId", messageId.toString());
        return client.request(RequestType.DELETE_MESSAGE, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("message"), Message.class));
    }

    public CompletableFuture<Message> forwardMessage(UUID sourceMessageId, UUID targetChatId) {
        JsonObject p = obj();
        p.addProperty("sourceMessageId", sourceMessageId.toString());
        p.addProperty("targetChatId", targetChatId.toString());
        return client.request(RequestType.FORWARD_MESSAGE, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("message"), Message.class));
    }

    public CompletableFuture<Void> markRead(UUID chatId) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        return client.request(RequestType.MARK_READ, p).thenApply(r -> null);
    }

    public void sendTyping(UUID chatId, boolean typing) {
        JsonObject p = obj();
        p.addProperty("chatId", chatId.toString());
        p.addProperty("typing", typing);
        client.request(RequestType.TYPING, p);
    }

    public CompletableFuture<Void> toggleReaction(UUID messageId, String emoji) {
        JsonObject p = obj();
        p.addProperty("messageId", messageId.toString());
        p.addProperty("emoji", emoji);
        return client.request(RequestType.TOGGLE_REACTION, p).thenApply(this::requireOk).thenApply(r -> null);
    }

    public CompletableFuture<UploadedMedia> uploadFile(Path file) {
        try {
            byte[] bytes = Files.readAllBytes(file);
            String mime = Files.probeContentType(file);
            return uploadBytes(file.getFileName().toString(), mime != null ? mime : "application/octet-stream", bytes);
        } catch (Exception e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    public CompletableFuture<UploadedMedia> uploadBytes(String fileName, String mimeType, byte[] bytes) {
        JsonObject p = obj();
        p.addProperty("fileName", fileName);
        p.addProperty("mimeType", mimeType);
        p.addProperty("dataBase64", Base64.getEncoder().encodeToString(bytes));
        return client.request(RequestType.UPLOAD_MEDIA, p)
                .thenApply(this::requireOk)
                .thenApply(r -> {
                    JsonObject pl = r.getPayload();
                    return new UploadedMedia(
                            getString(pl, "mediaId"),
                            getString(pl, "fileName"),
                            getString(pl, "mimeType"),
                            pl.get("sizeBytes").getAsLong()
                    );
                });
    }

    public CompletableFuture<DownloadedMedia> downloadMedia(String mediaId) {
        JsonObject p = obj();
        p.addProperty("mediaId", mediaId);
        return client.request(RequestType.DOWNLOAD_MEDIA, p)
                .thenApply(this::requireOk)
                .thenApply(r -> {
                    JsonObject pl = r.getPayload();
                    return new DownloadedMedia(
                            getString(pl, "mediaId"),
                            getString(pl, "fileName"),
                            getString(pl, "mimeType"),
                            pl.get("sizeBytes").getAsLong(),
                            Base64.getDecoder().decode(getString(pl, "dataBase64"))
                    );
                });
    }

    public CompletableFuture<List<Contact>> listContacts() {
        return client.request(RequestType.LIST_CONTACTS, obj())
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("contacts"), CONTACT_LIST_TYPE));
    }

    public CompletableFuture<User> addContact(String target, String alias) {
        JsonObject p = obj();
        p.addProperty("target", target);
        p.addProperty("alias", alias == null ? "" : alias);
        return client.request(RequestType.ADD_CONTACT, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("user"), User.class));
    }

    public CompletableFuture<Void> removeContact(UUID userId) {
        JsonObject p = obj();
        p.addProperty("userId", userId.toString());
        return client.request(RequestType.REMOVE_CONTACT, p).thenApply(this::requireOk).thenApply(r -> null);
    }

    public CompletableFuture<List<Story>> listStories() {
        return client.request(RequestType.LIST_STORIES, obj())
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("stories"), STORY_LIST_TYPE));
    }

    public CompletableFuture<Story> createStory(String mediaId, String mediaType, String caption) {
        JsonObject p = obj();
        if (mediaId != null) p.addProperty("mediaId", mediaId);
        p.addProperty("mediaType", mediaType == null ? "TEXT" : mediaType);
        p.addProperty("caption", caption == null ? "" : caption);
        return client.request(RequestType.CREATE_STORY, p)
                .thenApply(this::requireOk)
                .thenApply(r -> fromJson(r.getPayload().get("story"), Story.class));
    }
}
