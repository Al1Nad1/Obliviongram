package com.obliviongram.client.state;

import com.obliviongram.client.net.ObliviongramApi;
import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory and disk cache for downloaded images, avatars, and media attachments.
 */
public final class MediaCache {
    private final ObliviongramApi api;
    private final Path cacheDir;
    private final ConcurrentHashMap<String, Image> imageCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CompletableFuture<byte[]>> inflight = new ConcurrentHashMap<>();

    public MediaCache(ObliviongramApi api) {
        this.api = api;
        this.cacheDir = Path.of(System.getProperty("java.io.tmpdir"), "obliviongram-cache");
        try {
            Files.createDirectories(cacheDir);
        } catch (IOException ignored) {
        }
    }

    public CompletableFuture<byte[]> getBytes(String mediaId) {
        if (mediaId == null || mediaId.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        Path cached = cacheDir.resolve(mediaId);
        if (Files.isRegularFile(cached)) {
            try {
                return CompletableFuture.completedFuture(Files.readAllBytes(cached));
            } catch (IOException ignored) {
            }
        }
        return inflight.computeIfAbsent(mediaId, id ->
                api.downloadMedia(id).thenApply(dl -> {
                    try {
                        Files.write(cached, dl.bytes());
                    } catch (IOException ignored) {
                    }
                    inflight.remove(id);
                    return dl.bytes();
                }).exceptionally(err -> {
                    inflight.remove(id);
                    return null;
                })
        );
    }

    public CompletableFuture<Image> getImage(String mediaId) {
        if (mediaId == null || mediaId.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        Image existing = imageCache.get(mediaId);
        if (existing != null) {
            return CompletableFuture.completedFuture(existing);
        }
        return getBytes(mediaId).thenApply(bytes -> {
            if (bytes == null || bytes.length == 0) return null;
            Image img = new Image(new ByteArrayInputStream(bytes));
            if (!img.isError()) {
                imageCache.put(mediaId, img);
                return img;
            }
            return null;
        });
    }
}
