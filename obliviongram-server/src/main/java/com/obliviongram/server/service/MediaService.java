package com.obliviongram.server.service;

import com.obliviongram.server.dao.MediaDao;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Base64;
import java.util.UUID;

/**
 * Handles binary media persistence on local disk with metadata stored in PostgreSQL.
 * Supports images, avatars, voice notes, short videos, GIFs, and arbitrary files up to 15 MB.
 */
public class MediaService {
    private static final long MAX_BYTES = 15L * 1024 * 1024;
    private final MediaDao mediaDao;
    private final Path storageDir;

    public MediaService(MediaDao mediaDao, Path storageDir) {
        this.mediaDao = mediaDao;
        this.storageDir = storageDir;
        try {
            Files.createDirectories(storageDir);
        } catch (IOException e) {
            throw new RuntimeException("Could not create media storage directory: " + storageDir, e);
        }
    }

    public record MediaPayload(String mediaId, String fileName, String mimeType, long sizeBytes, String dataBase64) {}

    public MediaDao.MediaRecord upload(UUID uploaderId, String fileName, String mimeType, String dataBase64) throws ServiceException {
        if (dataBase64 == null || dataBase64.isBlank()) {
            throw new ServiceException("INVALID_MEDIA", "Media payload is empty.");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(dataBase64);
        } catch (IllegalArgumentException e) {
            throw new ServiceException("INVALID_MEDIA", "Invalid Base64 media payload.");
        }
        if (bytes.length > MAX_BYTES) {
            throw new ServiceException("MEDIA_TOO_LARGE", "File exceeds the 15 MB limit.");
        }

        String safeName = (fileName == null || fileName.isBlank()) ? "attachment.bin" : Path.of(fileName).getFileName().toString();
        String safeMime = (mimeType == null || mimeType.isBlank()) ? "application/octet-stream" : mimeType;
        String mediaId = UUID.randomUUID().toString().replace("-", "");
        Path target = storageDir.resolve(mediaId + "_" + safeName.replaceAll("[^a-zA-Z0-9._-]", "_"));

        try {
            Files.write(target, bytes);
            MediaDao.MediaRecord rec = new MediaDao.MediaRecord(
                    mediaId, uploaderId, safeName, safeMime, bytes.length, target.toAbsolutePath().toString()
            );
            mediaDao.save(rec);
            return rec;
        } catch (IOException | SQLException e) {
            throw new ServiceException("MEDIA_ERROR", "Failed to store media: " + e.getMessage());
        }
    }

    public MediaPayload download(String mediaId) throws ServiceException {
        if (mediaId == null || mediaId.isBlank()) {
            throw new ServiceException("MEDIA_NOT_FOUND", "Media ID is required.");
        }
        try {
            MediaDao.MediaRecord rec = mediaDao.findById(mediaId)
                    .orElseThrow(() -> new ServiceException("MEDIA_NOT_FOUND", "Media not found: " + mediaId));
            Path path = Path.of(rec.storagePath());
            if (!Files.isRegularFile(path)) {
                throw new ServiceException("MEDIA_NOT_FOUND", "Media file missing on disk.");
            }
            byte[] bytes = Files.readAllBytes(path);
            return new MediaPayload(
                    rec.mediaId(),
                    rec.originalName(),
                    rec.mimeType(),
                    rec.sizeBytes(),
                    Base64.getEncoder().encodeToString(bytes)
            );
        } catch (IOException | SQLException e) {
            throw new ServiceException("MEDIA_ERROR", "Failed to read media: " + e.getMessage());
        }
    }
}
