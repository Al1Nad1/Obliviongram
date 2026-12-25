package com.obliviongram.server.service;

import com.obliviongram.server.dao.StoryDao;
import com.obliviongram.shared.model.Story;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Ephemeral 24-hour story posting and retrieval service.
 */
public class StoryService {
    private final StoryDao storyDao;

    public StoryService(StoryDao storyDao) {
        this.storyDao = storyDao;
    }

    public Story createStory(UUID userId, String mediaId, String mediaType, String caption) throws ServiceException {
        if ((mediaId == null || mediaId.isBlank()) && (caption == null || caption.isBlank())) {
            throw new ServiceException("EMPTY_STORY", "Story requires an image/media or caption.");
        }
        try {
            Instant expiresAt = Instant.now().plus(Duration.ofHours(24));
            return storyDao.create(userId, mediaId, mediaType == null ? "TEXT" : mediaType, caption, expiresAt);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public List<Story> listVisibleStories(UUID viewerId) throws ServiceException {
        try {
            return storyDao.listVisibleStories(viewerId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }
}
