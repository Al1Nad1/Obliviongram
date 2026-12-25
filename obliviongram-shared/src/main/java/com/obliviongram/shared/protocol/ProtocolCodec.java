package com.obliviongram.shared.protocol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.UUID;

/**
 * Thread-safe Gson codec for NDJSON packets and domain DTOs.
 */
public final class ProtocolCodec {
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(Instant.class, (JsonSerializer<Instant>) (src, t, ctx) ->
                    src == null ? null : new JsonPrimitive(src.toString()))
            .registerTypeAdapter(Instant.class, (JsonDeserializer<Instant>) (json, t, ctx) ->
                    json == null || json.isJsonNull() ? null : Instant.parse(json.getAsString()))
            .registerTypeAdapter(UUID.class, (JsonSerializer<UUID>) (src, t, ctx) ->
                    src == null ? null : new JsonPrimitive(src.toString()))
            .registerTypeAdapter(UUID.class, (JsonDeserializer<UUID>) (json, t, ctx) ->
                    json == null || json.isJsonNull() ? null : UUID.fromString(json.getAsString()))
            .disableHtmlEscaping()
            .create();

    private ProtocolCodec() {
    }

    public static Gson gson() {
        return GSON;
    }

    public static String encodeLine(Packet packet) {
        return GSON.toJson(packet);
    }

    public static Packet decodeLine(String line) {
        return GSON.fromJson(line, Packet.class);
    }

    public static JsonElement toJsonTree(Object value) {
        return GSON.toJsonTree(value);
    }

    public static <T> T fromJson(JsonElement element, Class<T> clazz) {
        return GSON.fromJson(element, clazz);
    }

    public static <T> T fromJson(JsonElement element, Type type) {
        return GSON.fromJson(element, type);
    }

    public static JsonObject obj() {
        return new JsonObject();
    }

    public static String getString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return null;
        return obj.get(key).getAsString();
    }

    public static UUID getUuid(JsonObject obj, String key) {
        String s = getString(obj, key);
        return (s == null || s.isBlank()) ? null : UUID.fromString(s);
    }

    public static boolean getBoolean(JsonObject obj, String key, boolean defaultVal) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return defaultVal;
        return obj.get(key).getAsBoolean();
    }

    public static int getInt(JsonObject obj, String key, int defaultVal) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return defaultVal;
        return obj.get(key).getAsInt();
    }
}
