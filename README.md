# Obliviongram

A modern, Telegram-inspired desktop messaging platform built from scratch in **Java 21**, **JavaFX 21**, **TCP NDJSON Sockets**, and **PostgreSQL**.

Developed independently to fulfill and exceed every mandatory and bonus requirement of the **Shahid Beheshti University (SBU) Advanced Programming — Final Project (Telegram)** specification.

> Looking for the deep architectural breakdown, UML diagrams, database schema, design patterns, and conceptual E2EE design? Read the dedicated Technical Report: **[REPORT.md](./REPORT.md)**.

---

## Table of Contents

- [Description](#description)
- [Features](#features)
  - [Mandatory Features](#mandatory-features)
  - [Bonus Features](#bonus-features)
- [Architecture Overview](#architecture-overview)
- [Usage & Setup](#usage--setup)
  - [Prerequisites](#prerequisites)
  - [Database Setup](#database-setup)
  - [Build & Run](#build--run)
  - [Protocol & OOP Code Examples](#protocol--oop-code-examples)
- [Demo / Screenshots](#demo--screenshots)
- [Credits](#credits)
- [Changelog](#changelog)
- [Contact Information](#contact-information)

---

## Description

**What:** Obliviongram is a real-time multi-client desktop messenger supporting **Private Chats**, **Group Chats**, and **Broadcast Channels** backed by persistent PostgreSQL storage and a multithreaded Java TCP server.

**How:** The codebase is structured as a 3-module Maven project (`obliviongram-shared`, `obliviongram-server`, `obliviongram-client`). Both client and server compile against a single shared domain model and NDJSON wire protocol so requests, responses, and real-time push events remain strictly synchronized.

**Why:** Real-world messaging systems demand clean Object-Oriented abstractions, thread-safe network I/O, normalized relational persistence, and a responsive GUI. Obliviongram was rebuilt cleanly from the ground up to apply SOLID principles, six classic Design Patterns, BCrypt security, and automated end-to-end testing.

---

## Features

### Mandatory Features
- **User Account Management:** Unique username validation (RegEx), strong password enforcement (RegEx), secure **BCrypt** password hashing, login/logout, editable Display Name, Bio, Profile Picture upload, and live Online / Offline / Last Seen status.
- **Private Chats (1-on-1):** Initiate chats by searching username or User UUID, guaranteed deduplication per user pair, real-time messaging, persistent chat history, **image sending & inline lightbox preview**, and 3-state read receipts (`Sent ✓`, `Delivered ✓✓`, `Read ✓✓`).
- **Group Chats:** Create public/private groups, upload group profile pictures, add/remove members by username or UUID, real-time group messaging, persistent history, and interactive member list.
- **Broadcast Channels:** Create public/private channels with custom avatars, search & subscribe by name/handle/ID, and strict polymorphic posting enforcement (only Owner/Admins can post; Subscribers are read-only).
- **Profile Viewing:** Inspect your own profile (editable) as well as any peer, contact, or group/channel member's profile.
- **Search Functionality:** Global search for users (by UUID, username, or display name) and public groups/channels.
- **JavaFX Desktop GUI:** Responsive Telegram-inspired 3-pane desktop layout with chat filters (`All`, `PV`, `Groups`, `Channels`, `Contacts`, `Archive`).

### Bonus Features
- **Multimedia & File Sharing:** Send/receive **Images**, **GIFs**, **Voice Messages** (built-in WAV microphone recorder & playback), **Short Video Clips**, and arbitrary **Files** (up to 15 MB, stored safely on disk with PostgreSQL metadata).
- **Message Editing & Soft Deletion:** Edit your own text messages (`edited` indicator) or delete messages (by author or group/channel moderators) synced in real time.
- **Message Replies, Forwarding & Emoji Reactions:** Threaded reply quotes, forward messages across chats with original author attribution, and toggle emoji reactions (`👍 ❤️ 🔥 😂 🎉`).
- **Privacy & Presence Toggle:** Users can disable Online / Last-Seen / Typing indicators (`last seen recently`).
- **24-Hour Stories:** Post temporary image or text stories visible to contacts and chat peers for 24 hours.
- **Group & Channel Administration:** Hierarchical roles (`OWNER`, `ADMIN`, `MODERATOR`, `MEMBER`, `SUBSCRIBER`) with promotion/demotion and member removal.
- **In-Chat Message Search & Chat Organization:** Full-text search inside any conversation plus Pin, Mute, and Archive controls.
- **Contact List Management:** Explicitly save, alias, browse, and remove contacts.
- **Themes / UI Customization:** Instant **Dark Mode** (Telegram Night) and **Light Mode** (Telegram Day) switching.
- **Conceptual End-to-End Encryption (E2EE):** Full key-exchange and data-flow design documented in [REPORT.md](./REPORT.md#7-conceptual-end-to-end-encryption-e2ee-design).

---

## Architecture Overview

```text
Obliviongram/
├── obliviongram-shared/   # Domain entities (User, Chat hierarchy, Message) + NDJSON Protocol + Validators
├── obliviongram-server/   # Multithreaded TCP Server + CommandDispatcher + Services + PostgreSQL DAOs
├── obliviongram-client/   # JavaFX 21 Desktop UI + Async SocketClient + Observer EventBus + Themes
├── docker-compose.yml     # Optional PostgreSQL 16 Docker service
├── run-server.sh          # One-command server launcher
├── run-client.sh          # One-command JavaFX client launcher
├── README.md              # Project overview & usage guide
└── REPORT.md              # Full technical architecture report & UML diagrams
```

---

## Usage & Setup

### Prerequisites
- **Java 21 (JDK 21)**
- **Apache Maven 3.9+**
- **PostgreSQL 16+** (local Homebrew installation or Docker)

### Database Setup

Obliviongram reads database configuration from `.env` (see `.env.example`) or environment variables — **zero credentials are hardcoded**.

**Option A — Local Homebrew PostgreSQL (already configured on port `5433`):**
```bash
cp .env.example .env
# Defaults in .env.example:
# OBLIVIONGRAM_DB_URL=jdbc:postgresql://localhost:5433/obliviongram
# OBLIVIONGRAM_DB_USER=obliviongram
# OBLIVIONGRAM_DB_PASSWORD=obliviongram_dev
```
The server automatically applies `obliviongram-server/src/main/resources/db/schema.sql` on startup.

**Option B — Docker Compose:**
```bash
docker compose up -d
# Update OBLIVIONGRAM_DB_URL in .env to jdbc:postgresql://localhost:5432/obliviongram
```

### Build & Run

1. **Build and run all unit & live PostgreSQL integration tests:**
   ```bash
   mvn clean verify
   ```

2. **Start the Obliviongram Server (Terminal 1):**
   ```bash
   ./run-server.sh
   # or: mvn -pl obliviongram-server exec:java
   ```

3. **Launch one or more JavaFX Desktop Clients (Terminal 2 & Terminal 3):**
   ```bash
   ./run-client.sh
   # or: mvn -pl obliviongram-client javafx:run
   ```
   > **Tip:** Open two client windows side by side, register two accounts (e.g., `alice_sbu` and `bob_sbu` with a strong password like `Oblivion#2025`), and watch real-time messages, typing indicators, images, read receipts, and stories sync live!

### Protocol & OOP Code Examples

**Polymorphic Posting Enforcement (`Chat` hierarchy):**
```java
Chat chat = chatDao.findChatById(chatId).orElseThrow();
MemberRole role = chatDao.findMemberRole(chatId, senderId).orElseThrow();

// PrivateChat -> participants only
// GroupChat   -> any group member
// Channel     -> OWNER or ADMIN only (SUBSCRIBER denied)
if (!chat.canUserPost(senderId, role)) {
    throw new ServiceException("FORBIDDEN", "You cannot post in this " + chat.getChatType());
}
```

**NDJSON Wire Packet (`SEND_MESSAGE`):**
```json
{"kind":"REQ","requestId":"7b2f...","action":"SEND_MESSAGE","payload":{"chatId":"...","type":"TEXT","content":"Hello Obliviongram!"},"timestamp":1766670000000}
```

---

## Demo / Screenshots

> Launch `./run-server.sh` and two instances of `./run-client.sh` to capture live screenshots and save them in `docs/screenshots/`.

| View | Description |
| :--- | :--- |
| **Authentication Screen** | Login / Register card with live RegEx strong-password guidance and configurable host/port. |
| **3-Pane Workspace (Dark & Light)** | Sidebar with Stories strip, global search, category filters, rich message bubbles, and collapsible info/members drawer. |
| **Multimedia & Reactions** | Inline photo/GIF preview lightbox, WAV voice notes, reply quotes, edit/delete, and blue double-check read receipts. |

---

## Credits

- **Course & Specification:** Advanced Programming (Summer 2025), Department of Computer Science & Engineering, Shahid Beheshti University (SBU) — Instructor: Dr. Saeed Reza Kheradpisheh.
- **Libraries & Frameworks:**
  - [OpenJFX (JavaFX 21)](https://openjfx.io/) — Desktop GUI & CSS theming
  - [PostgreSQL JDBC Driver](https://jdbc.postgresql.org/) & [HikariCP](https://github.com/brettwooldridge/HikariCP) — High-performance connection pooling
  - [Google Gson](https://github.com/google/gson) — JSON serialization for NDJSON TCP transport
  - [jBCrypt](https://www.mindrot.org/projects/jBCrypt/) — Adaptive password hashing
  - [JUnit 5](https://junit.org/junit5/) — Unit & end-to-end integration testing

---

## Changelog

### `v1.0.0` (2026-12-25)
- Complete independent greenfield rebuild of Obliviongram as a 3-module Maven project (`shared`, `server`, `client`).
- Implemented normalized PostgreSQL schema with automatic startup migration and HikariCP pooling.
- Implemented OOP `Chat` inheritance hierarchy (`PrivateChat`, `GroupChat`, `Channel`), 6 Design Patterns, BCrypt + RegEx security, and thread-safe TCP NDJSON server.
- Built full 3-pane JavaFX 21 desktop client with Dark/Light themes, media sharing (images, GIFs, files, videos, WAV voice notes), replies, forwarding, edit/delete, reactions, contacts, roles, and 24-hour stories.
- Verified all layers with automated JUnit 5 unit and live PostgreSQL + TCP multi-client integration tests.

---

## Contact Information

- **Author:** Ali Nadi (`@Al1Nad1`)
- **Email:** ali.nadi.1214@gmail.com
- **Repository:** Standalone independent project (`~/Documents/Obliviongram`)
