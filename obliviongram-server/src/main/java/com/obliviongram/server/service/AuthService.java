package com.obliviongram.server.service;

import com.obliviongram.server.dao.UserDao;
import com.obliviongram.shared.model.User;
import com.obliviongram.shared.model.UserStatus;
import com.obliviongram.shared.util.PasswordValidator;
import com.obliviongram.shared.util.UsernameValidator;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Handles account registration, BCrypt password hashing/verification, profile updates, and presence.
 */
public class AuthService {
    private final UserDao userDao;

    public AuthService(UserDao userDao) {
        this.userDao = userDao;
    }

    public User register(String rawUsername, String displayName, String password, String bio) throws ServiceException {
        if (!UsernameValidator.isValid(rawUsername)) {
            throw new ServiceException("INVALID_USERNAME", UsernameValidator.requirementsMessage());
        }
        if (!PasswordValidator.isStrong(password)) {
            throw new ServiceException("WEAK_PASSWORD", PasswordValidator.requirementsMessage());
        }
        String username = UsernameValidator.normalize(rawUsername);
        String cleanDisplay = (displayName == null || displayName.isBlank()) ? username : displayName.trim();

        try {
            if (userDao.findByUsername(username).isPresent()) {
                throw new ServiceException("USERNAME_TAKEN", "Username @" + username + " is already taken.");
            }
            String hash = BCrypt.hashpw(password, BCrypt.gensalt(10));
            return userDao.create(UUID.randomUUID(), username, cleanDisplay, hash, bio);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", "Registration failed: " + e.getMessage());
        }
    }

    public User login(String rawUsername, String password) throws ServiceException {
        if (rawUsername == null || rawUsername.isBlank() || password == null || password.isBlank()) {
            throw new ServiceException("INVALID_CREDENTIALS", "Username and password are required.");
        }
        String username = UsernameValidator.normalize(rawUsername);
        try {
            Optional<UserDao.UserAuthRecord> rec = userDao.findAuthByUsername(username);
            if (rec.isEmpty() || !BCrypt.checkpw(password, rec.get().passwordHash())) {
                throw new ServiceException("INVALID_CREDENTIALS", "Invalid username or password.");
            }
            User user = rec.get().user();
            userDao.updatePresence(user.getId(), UserStatus.ONLINE, Instant.now());
            user.setStatus(UserStatus.ONLINE);
            user.setLastSeen(Instant.now());
            return user;
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", "Login failed: " + e.getMessage());
        }
    }

    public void setOffline(UUID userId) {
        if (userId == null) return;
        try {
            userDao.updatePresence(userId, UserStatus.OFFLINE, Instant.now());
        } catch (SQLException ignored) {
        }
    }

    public User getProfile(UUID userId) throws ServiceException {
        try {
            return userDao.findById(userId)
                    .orElseThrow(() -> new ServiceException("USER_NOT_FOUND", "User not found."));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public User getProfileByUsername(String username) throws ServiceException {
        try {
            return userDao.findByUsername(UsernameValidator.normalize(username))
                    .orElseThrow(() -> new ServiceException("USER_NOT_FOUND", "User @" + username + " not found."));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public User updateProfile(UUID userId, String displayName, String bio, String avatarMediaId, Boolean hidePresence) throws ServiceException {
        try {
            String cleanName = (displayName != null && !displayName.isBlank()) ? displayName.trim() : null;
            return userDao.updateProfile(userId, cleanName, bio, avatarMediaId, hidePresence);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", "Failed to update profile: " + e.getMessage());
        }
    }

    public List<User> searchUsers(String query, int limit) throws ServiceException {
        if (query == null || query.isBlank()) return List.of();
        try {
            return userDao.searchUsers(query, Math.min(Math.max(limit, 1), 50));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }
}
