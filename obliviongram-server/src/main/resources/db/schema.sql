-- Obliviongram PostgreSQL Relational Schema
-- Normalized DDL with foreign keys, uniqueness guards, and performance indexes.

CREATE TABLE IF NOT EXISTS users (
    id              UUID PRIMARY KEY,
    username        VARCHAR(32) NOT NULL UNIQUE,
    display_name    VARCHAR(80) NOT NULL,
    password_hash   VARCHAR(100) NOT NULL,
    bio             TEXT NOT NULL DEFAULT '',
    avatar_media_id VARCHAR(64),
    status          VARCHAR(16) NOT NULL DEFAULT 'OFFLINE'
                    CHECK (status IN ('ONLINE', 'OFFLINE', 'RECENTLY')),
    hide_presence   BOOLEAN NOT NULL DEFAULT FALSE,
    last_seen       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_users_username_lower ON users (LOWER(username));
CREATE INDEX IF NOT EXISTS idx_users_display_name_lower ON users (LOWER(display_name));

CREATE TABLE IF NOT EXISTS chats (
    id              UUID PRIMARY KEY,
    type            VARCHAR(16) NOT NULL CHECK (type IN ('PRIVATE', 'GROUP', 'CHANNEL')),
    title           VARCHAR(120) NOT NULL DEFAULT '',
    handle          VARCHAR(32) UNIQUE,
    description     TEXT NOT NULL DEFAULT '',
    avatar_media_id VARCHAR(64),
    creator_id      UUID REFERENCES users(id) ON DELETE SET NULL,
    is_public       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_chats_type ON chats (type);
CREATE INDEX IF NOT EXISTS idx_chats_title_lower ON chats (LOWER(title));
CREATE INDEX IF NOT EXISTS idx_chats_handle_lower ON chats (LOWER(handle));

-- Guarantees at most one PrivateChat per unordered pair of users (user_low_id < user_high_id).
CREATE TABLE IF NOT EXISTS private_chat_pairs (
    user_low_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    user_high_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    chat_id      UUID NOT NULL UNIQUE REFERENCES chats(id) ON DELETE CASCADE,
    PRIMARY KEY (user_low_id, user_high_id),
    CHECK (user_low_id < user_high_id)
);

CREATE TABLE IF NOT EXISTS chat_members (
    chat_id    UUID NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role       VARCHAR(16) NOT NULL DEFAULT 'MEMBER'
               CHECK (role IN ('OWNER', 'ADMIN', 'MODERATOR', 'MEMBER', 'SUBSCRIBER')),
    pinned     BOOLEAN NOT NULL DEFAULT FALSE,
    muted      BOOLEAN NOT NULL DEFAULT FALSE,
    archived   BOOLEAN NOT NULL DEFAULT FALSE,
    joined_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (chat_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_chat_members_user ON chat_members (user_id);

CREATE TABLE IF NOT EXISTS media_files (
    media_id       VARCHAR(64) PRIMARY KEY,
    uploader_id    UUID REFERENCES users(id) ON DELETE SET NULL,
    original_name  VARCHAR(255) NOT NULL,
    mime_type      VARCHAR(120) NOT NULL,
    size_bytes     BIGINT NOT NULL,
    storage_path   TEXT NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS messages (
    id                  UUID PRIMARY KEY,
    chat_id             UUID NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    sender_id           UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message_type        VARCHAR(16) NOT NULL DEFAULT 'TEXT'
                        CHECK (message_type IN ('TEXT', 'IMAGE', 'FILE', 'VOICE', 'VIDEO', 'GIF')),
    content             TEXT NOT NULL DEFAULT '',
    media_id            VARCHAR(64) REFERENCES media_files(media_id) ON DELETE SET NULL,
    media_file_name     VARCHAR(255),
    media_size          BIGINT NOT NULL DEFAULT 0,
    reply_to_id         UUID REFERENCES messages(id) ON DELETE SET NULL,
    forwarded_from_id   UUID REFERENCES users(id) ON DELETE SET NULL,
    status              VARCHAR(16) NOT NULL DEFAULT 'SENT'
                        CHECK (status IN ('SENT', 'DELIVERED', 'READ')),
    is_edited           BOOLEAN NOT NULL DEFAULT FALSE,
    is_deleted          BOOLEAN NOT NULL DEFAULT FALSE,
    sent_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    edited_at           TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_messages_chat_sent ON messages (chat_id, sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_messages_content_lower ON messages (LOWER(content));

CREATE TABLE IF NOT EXISTS message_receipts (
    message_id  UUID NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status      VARCHAR(16) NOT NULL CHECK (status IN ('DELIVERED', 'READ')),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (message_id, user_id)
);

CREATE TABLE IF NOT EXISTS message_reactions (
    message_id  UUID NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    emoji       VARCHAR(16) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (message_id, user_id, emoji)
);

CREATE TABLE IF NOT EXISTS contacts (
    owner_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    contact_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    alias           VARCHAR(80) NOT NULL DEFAULT '',
    added_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (owner_id, contact_user_id),
    CHECK (owner_id <> contact_user_id)
);

CREATE TABLE IF NOT EXISTS stories (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    media_id    VARCHAR(64) REFERENCES media_files(media_id) ON DELETE SET NULL,
    media_type  VARCHAR(16) NOT NULL DEFAULT 'TEXT',
    caption     TEXT NOT NULL DEFAULT '',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at  TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_stories_expires ON stories (expires_at DESC);
