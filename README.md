<div align="center">

<img src="docs/assets/banner.png" alt="Obliviongram Banner" width="100%"/>

<br/><br/>

[![CI](https://github.com/Al1Nad1/Obliviongram/actions/workflows/ci.yml/badge.svg)](https://github.com/Al1Nad1/Obliviongram/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21%20LTS-orange?logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-21.0.5-007396?logo=java&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose%20Ready-2496ED?logo=docker&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-Multi--Module-C71A36?logo=apachemaven&logoColor=white)
![Tests](https://img.shields.io/badge/JUnit%205-Verified-25A162?logo=junit5&logoColor=white)

**A clean, Dockerized, Telegram-inspired desktop messaging platform engineered from scratch in Java 21, JavaFX 21, TCP NDJSON Sockets, and PostgreSQL.**

[Architecture](#-system-architecture) •
[Features](#-feature-matrix) •
[Docker Quickstart](#-docker-quickstart-recommended) •
[Local Setup](#-local-development-setup) •
[Technical Report (UML & E2EE)](./REPORT.md)

</div>

---

## Table of Contents

- [Overview](#-overview)
- [System Architecture](#-system-architecture)
- [Feature Matrix](#-feature-matrix)
- [Project Structure](#-project-structure)
- [Docker Quickstart (Recommended)](#-docker-quickstart-recommended)
- [Local Development Setup](#-local-development-setup)
- [Protocol & OOP Code Examples](#-protocol--oop-code-examples)
- [Design Patterns & OOP Highlights](#-design-patterns--oop-highlights)
- [Testing & Continuous Integration](#-testing--continuous-integration)
- [Demo & Visual Walkthrough](#-demo--visual-walkthrough)
- [Credits](#-credits)
- [Changelog](#-changelog)
- [Contact Information](#-contact-information)

---

## 🎯 Overview

| Dimension | Description |
| :--- | :--- |
| **What** | A real-time, multi-client desktop messenger supporting **Private Chats**, **Group Chats**, **Broadcast Channels**, **Multimedia & Voice Messaging**, **24-Hour Stories**, and **Role-Based Moderation**. |
| **How** | Structured as a **3-module Maven workspace** (`obliviongram-shared`, `obliviongram-server`, `obliviongram-client`) so client and server compile against one canonical domain model & NDJSON wire protocol, backed by a **Dockerized PostgreSQL 16 + HikariCP** backend. |
| **Why** | Rebuilt independently from the ground up to fulfill and surpass the **Shahid Beheshti University (SBU) Advanced Programming Final Project** specification with clean OOP polymorphism, six classic Design Patterns, BCrypt + RegEx security, containerization, and automated integration tests. |

> 📘 **Want the full architectural deep-dive?** Read **[REPORT.md](./REPORT.md)** for UML Class, PostgreSQL ER, Real-Time Sequence, Docker Deployment, and Git Branch diagrams, plus the Conceptual End-to-End Encryption (E2EE) specification.

---

## 🏛️ System Architecture

```mermaid
flowchart LR
    subgraph Desktop["Desktop Clients (JavaFX 21)"]
        C1["Client Window A<br/>MainView + MediaCache"]
        C2["Client Window B<br/>MainView + MediaCache"]
    end

    subgraph Docker["Docker Compose Network (obliviongram-net)"]
        direction TB
        SRV["obliviongram-server<br/>Java 21 JRE Alpine (Non-Root)<br/>TCP SocketServer :9090<br/>CommandDispatcher + Services"]
        PG[("PostgreSQL 16<br/>10 Normalized Tables<br/>HikariCP Pool")]
        VOL[("Persistent Volume<br/>/app/storage/media")]
        ADM["Adminer UI :8080<br/>(Optional --profile tools)"]

        SRV -->|Parameterized JDBC| PG
        SRV -->|Read/Write Media| VOL
        ADM -.->|Inspect DB| PG
    end

    C1 <-->|"NDJSON over TCP :9090<br/>(REQ / RES / Push EVENT)"| SRV
    C2 <-->|"NDJSON over TCP :9090<br/>(REQ / RES / Push EVENT)"| SRV
```

---

## ✨ Feature Matrix

### Core Mandatory Features
| Area | Capabilities Implemented |
| :--- | :--- |
| **🔐 Accounts & Security** | Unique `@username` RegEx validation, strong password RegEx check, **BCrypt** password hashing, login/logout, editable Display Name, Bio, Profile Picture upload, and live Online / Offline / Last Seen status. |
| **💬 Private Chats (PV)** | Start chats by `@username` or User UUID, DB-enforced pair deduplication (`private_chat_pairs`), real-time push messaging, persistent history, **inline image sending & lightbox viewer**, and 3-state read receipts (`✓` Sent, `✓✓` Delivered, blue `✓✓` Read). |
| **👥 Group Chats** | Create public/private groups, custom group avatars, add/remove members by username/UUID, real-time group broadcast, persistent history, and interactive member roster. |
| **📢 Broadcast Channels** | Create public/private channels with avatars, global search & subscribe, strict polymorphic posting rules (**Owner & Admins post; Subscribers are read-only**). |
| **🪪 Profile Viewing** | View & edit your own profile/privacy settings; inspect any peer, contact, or group/channel member profile. |
| **🔍 Search** | Live global search for users (UUID, username, display name) and public groups/channels, plus in-chat message search. |
| **🖥️ JavaFX Desktop UI** | Modern 3-pane Telegram-inspired interface with category filters (`All`, `PV`, `Groups`, `Channels`, `Contacts`, `Archive`) and collapsible info drawer. |

### Bonus Features Implemented
| Bonus Feature | Details |
| :--- | :--- |
| **🎙️ Multimedia & Voice** | Send & receive **Images**, **GIFs**, **Voice Messages** (built-in WAV mic recorder & audio playback), **Short Videos**, and **Files** up to 15 MB with local disk caching. |
| **✏️ Edit & Soft Delete** | Edit your own text messages (`edited` label) or delete messages (author or moderators), synced to all chat members in real time. |
| **↪️ Replies, Forwards & Reactions** | Threaded reply quote bars, message forwarding with original author attribution, and toggleable emoji reactions (`👍 ❤️ 🔥 😂 🎉`). |
| **🕵️ Privacy & Typing Indicators** | Live `"Alice is typing..."` header indicator + privacy toggle to hide Online, Last Seen, and Typing status (`last seen recently`). |
| **⚡ 24-Hour Stories** | Post temporary image or text stories visible to contacts and chat peers for 24 hours in the sidebar Stories strip. |
| **🛡️ Group & Channel Roles** | Full role hierarchy (`OWNER`, `ADMIN`, `MODERATOR`, `MEMBER`, `SUBSCRIBER`) with right-click promotion, demotion, and removal. |
| **📇 Contacts & Chat Organization** | Explicit Contact List management (add/alias/remove) + Pin, Mute, Archive, and live Unread Badges. |
| **🌗 Dark & Light Themes** | Instant one-click switch between **Telegram Night (Dark)** and **Telegram Day (Light)** CSS themes. |
| **🔒 Conceptual E2EE** | X3DH + Double Ratchet key-agreement and ciphertext routing architecture documented in [REPORT.md](./REPORT.md#7-conceptual-end-to-end-encryption-e2ee-design). |

---

## 📂 Project Structure

```text
Obliviongram/
├── pom.xml                                  # Parent Maven POM (Java 21, centralized versions)
├── Dockerfile                               # Multi-stage Alpine JRE 21 server image (non-root + healthcheck)
├── docker-compose.yml                       # PostgreSQL 16 + Server + optional Adminer (--profile tools)
├── .dockerignore                            # Minimal fast Docker build context
├── .env.example                             # Environment & DB configuration template (zero hardcoded secrets)
├── Makefile                                 # One-word shortcuts (make up, make client, make test, ...)
├── run-server.sh / run-client.sh            # Direct local launcher scripts
├── .github/workflows/ci.yml                 # Automated GitHub Actions CI (tests + Docker image build)
├── README.md                                # Project overview & setup guide
├── REPORT.md                                # Full architectural report, UML diagrams & E2EE design
│
├── obliviongram-shared/                     # Module 1: Shared Domain Models & Wire Contract
│   └── src/main/java/com/obliviongram/shared/
│       ├── model/                           # User, Chat (abstract), PrivateChat, GroupChat, Channel,
│       │                                    # Message, ChatMember, ChatSummary, Contact, Story, Enums
│       ├── protocol/                        # Packet, RequestType, EventType, ProtocolCodec (Gson)
│       └── util/                            # PasswordValidator (RegEx), UsernameValidator (RegEx)
│
├── obliviongram-server/                     # Module 2: Multithreaded TCP Server & PostgreSQL DAOs
│   └── src/main/
│       ├── java/com/obliviongram/server/
│       │   ├── ServerMain.java              # Standalone entrypoint with graceful shutdown hook
│       │   ├── ServerContext.java           # Dependency wiring container
│       │   ├── config/                      # ServerConfig (.env loader), DatabaseManager (HikariCP Singleton)
│       │   ├── factory/                     # ChatFactory, MessageFactory
│       │   ├── dao/                         # UserDao, ChatDao, MessageDao, ContactDao, StoryDao, MediaDao
│       │   ├── service/                     # AuthService, ChatService, MessageService, MediaService, ContactService, StoryService
│       │   ├── net/                         # SocketServer, ClientSession (synchronized writes), SessionRegistry
│       │   └── handler/                     # CommandHandler (Strategy), CommandDispatcher (Command Pattern)
│       └── resources/db/schema.sql          # Complete normalized 10-table PostgreSQL schema
│
└── obliviongram-client/                     # Module 3: JavaFX 21 Desktop Application
    └── src/main/
        ├── java/com/obliviongram/client/
        │   ├── ObliviongramApp.java         # JavaFX Application entrypoint
        │   ├── ObliviongramLauncher.java    # Non-JPMS launcher wrapper
        │   ├── net/                         # SocketClient, ClientEventBus (Observer), ObliviongramApi (Facade)
        │   ├── state/                       # AppSession, MediaCache
        │   └── ui/                          # AuthView, MainView, Dialogs, AvatarHelper, TimeFormatter, VoiceRecorder
        └── resources/css/                   # base.css, theme-dark.css, theme-light.css
```

---

## 🐳 Docker Quickstart (Recommended)

Run the entire backend (**PostgreSQL 16 + Obliviongram TCP Server**) with a single command:

```bash
# 1. Clone the repository
git clone https://github.com/Al1Nad1/Obliviongram.git
cd Obliviongram

# 2. (Optional) Copy and customize environment variables
cp .env.example .env

# 3. Build and start PostgreSQL + Obliviongram Server in Docker
docker compose up -d --build
# Or with Makefile:
make up
```

**Want to inspect PostgreSQL tables visually in your browser?**
```bash
docker compose --profile tools up -d --build
# Open Adminer at http://localhost:8080 (Server: postgres, User: obliviongram, DB: obliviongram)
```

**Now launch one or more JavaFX Desktop Client windows** (Java 21 + Maven required locally for the native desktop GUI):
```bash
./run-client.sh
# Or: make client
```

<details>
<summary><b>⚙️ Environment Variables Reference (.env.example)</b></summary>

| Variable | Default | Description |
| :--- | :--- | :--- |
| `OBLIVIONGRAM_PORT` | `9090` | TCP port exposed by the Obliviongram server |
| `POSTGRES_DB` | `obliviongram` | PostgreSQL database name |
| `POSTGRES_HOST_PORT` | `5433` | Host port mapped to container PostgreSQL `5432` |
| `OBLIVIONGRAM_DB_URL` | `jdbc:postgresql://localhost:5433/obliviongram` | JDBC connection URL for local runs |
| `OBLIVIONGRAM_DB_USER` | `obliviongram` | PostgreSQL role name |
| `OBLIVIONGRAM_DB_PASSWORD` | `obliviongram_dev` | PostgreSQL role password |
| `OBLIVIONGRAM_STORAGE_DIR` | `storage/media` | Media storage path (mapped to named volume in Docker) |
| `ADMINER_PORT` | `8080` | Port for optional Adminer DB browser (`--profile tools`) |

</details>

---

## 💻 Local Development Setup

If you prefer running without Docker (using local **JDK 21**, **Maven 3.9+**, and **PostgreSQL 16**):

```bash
# 1. Configure .env with your local PostgreSQL connection
cp .env.example .env

# 2. Compile, run all tests, and install artifacts locally
mvn clean install

# 3. Start the TCP server (Terminal 1)
./run-server.sh

# 4. Launch two JavaFX desktop clients side-by-side (Terminal 2 & 3)
./run-client.sh
```

> **Quick Demo Credentials:** Click **"Don't have an account? Create one"** in two client windows and register `alice_sbu` and `bob_sbu` (e.g., password `Oblivion#2025`) to test real-time messages, typing indicators, images, voice notes, groups, channels, and stories live!

---

## 🧩 Protocol & OOP Code Examples

### Polymorphic Authorization (`Chat` Hierarchy)
```java
Chat chat = chatDao.findChatById(chatId)
        .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
MemberRole role = chatDao.findMemberRole(chatId, senderId)
        .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member."));

// Dynamic dispatch:
// • PrivateChat -> allows only userOneId / userTwoId
// • GroupChat   -> allows any group member
// • Channel     -> allows ONLY OWNER or ADMIN (SUBSCRIBER denied)
if (!chat.canUserPost(senderId, role)) {
    throw new ServiceException("FORBIDDEN", "You do not have permission to post here.");
}
```

<details>
<summary><b>📡 NDJSON Wire Protocol Examples (REQ / RES / Push EVENT)</b></summary>

**Client Request (`SEND_MESSAGE`):**
```json
{
  "kind": "REQ",
  "requestId": "9f2a4c1e-8b3d-4a91-9e12-4c7d8812f0ab",
  "action": "SEND_MESSAGE",
  "payload": {
    "chatId": "c9f1d0b2-1a44-4c68-9e4e-31a8d2f45c11",
    "type": "TEXT",
    "content": "Salam! Obliviongram is live."
  },
  "timestamp": 1766670000000
}
```

**Server Response (`RES`):**
```json
{
  "kind": "RES",
  "requestId": "9f2a4c1e-8b3d-4a91-9e12-4c7d8812f0ab",
  "ok": true,
  "payload": {
    "message": {
      "id": "a1b2c3d4-...",
      "status": "DELIVERED",
      "content": "Salam! Obliviongram is live."
    }
  },
  "timestamp": 1766670000012
}
```

**Real-Time Push to Online Chat Members (`EVENT`):**
```json
{
  "kind": "EVENT",
  "event": "MESSAGE_NEW",
  "ok": true,
  "payload": {
    "message": {
      "id": "a1b2c3d4-...",
      "chatId": "c9f1d0b2-1a44-4c68-9e4e-31a8d2f45c11",
      "senderUsername": "alice_sbu",
      "type": "TEXT",
      "content": "Salam! Obliviongram is live."
    }
  },
  "timestamp": 1766670000014
}
```

</details>

---

## 🎨 Design Patterns & OOP Highlights

| Pattern | Implementation | Benefit |
| :--- | :--- | :--- |
| **Singleton** | `DatabaseManager` | Centralized `HikariDataSource` pool and idempotent `schema.sql` bootstrap. |
| **DAO / Repository** | `UserDao`, `ChatDao`, `MessageDao`, `ContactDao`, `StoryDao`, `MediaDao` | Clean isolation of parameterized SQL from business logic and models. |
| **Factory Method** | `ChatFactory`, `MessageFactory` | Polymorphic construction of `PrivateChat`, `GroupChat`, `Channel`, and typed `Message` objects. |
| **Command / Strategy** | `CommandHandler`, `CommandDispatcher` | Modular `EnumMap<RequestType, CommandHandler>` dispatch with centralized auth guard. |
| **Observer** | `ClientEventBus`, `MainView` | Decouples background TCP reader thread from JavaFX UI updates via `Platform.runLater`. |
| **Facade** | `ObliviongramApi` | Strongly-typed `CompletableFuture<T>` client API hiding raw NDJSON framing. |

---

## 🧪 Testing & Continuous Integration

Every push and pull request runs automated **GitHub Actions CI** ([ci.yml](.github/workflows/ci.yml)):
1. Spins up a live `postgres:16-alpine` service container.
2. Executes `mvn clean verify` across all 3 modules:
   - `SharedModelsAndProtocolTest` — OOP polymorphism, `equals`/`hashCode`/`toString`, RegEx validators, NDJSON round-trips.
   - `ObliviongramServerIntegrationTest` — Full dual-client live TCP + PostgreSQL suite covering auth, PV dedup, real-time events, read receipts, binary image upload/download, edit/react/forward, group roles, channel broadcast enforcement, contacts, and stories.
   - `ClientEventBusAndFormattingTest` — Observer pub/sub and privacy presence formatting.
3. Builds the production `Dockerfile` image to verify container packaging never regresses.

---

## 🖼️ Visual Walkthrough & Live Screenshots

Every screenshot below was captured live from the running **Obliviongram JavaFX 21** desktop client connected to a real **PostgreSQL 16 + TCP NDJSON** server:

### 1. Authentication & Strong-Password Registration
> Faceless Void Arcana (Style 2) branding, instant Sign In / Create Account switch, live RegEx strong-password policy guidance, BCrypt server hashing, and collapsible server connection settings.

<p align="center">
  <img src="docs/screenshots/01-auth-screen.png" alt="Obliviongram Authentication Screen" width="92%"/>
</p>

---

### 2. Private Chat (Cosmic Void Dark Theme) — Multimedia, Replies, Edits, Reactions & Read Receipts
> 3-pane workspace featuring the **24-Hour Stories strip**, unread badges, inline **Photo preview**, **Voice Note (`WAV`)** player card, **PDF File** card, threaded **Reply quote**, `edited` indicator, **Emoji Reactions (`🔥`, `❤️`, `👍`)**, blue double-check **Read Receipts (`✓✓`)**, and the collapsible **Peer Profile Inspector**.

<p align="center">
  <img src="docs/screenshots/02-private-chat-dark.png" alt="Obliviongram Private Chat Dark Theme" width="92%"/>
</p>

---

### 3. Group Chat, Message Forwarding & Role-Based Administration
> Multi-member conversation with clickable sender links, **Forwarded Message** attribution, active **Reply composer banner**, custom group avatar, member add-by-username bar, and color-coded role badges (**`OWNER`**, **`ADMIN`**, **`MODERATOR`**, **`MEMBER`**).

<p align="center">
  <img src="docs/screenshots/03-group-chat-roles.png" alt="Obliviongram Group Chat and Roles Inspector" width="92%"/>
</p>

---

### 4. Broadcast Channels — Polymorphic Read-Only Enforcement
> Broadcast channel with inline media announcements, subscriber roster inspector, and the bottom **Read-Only Channel banner** enforced polymorphically via `Channel.canUserPost(userId, role)`.

<p align="center">
  <img src="docs/screenshots/04-channel-broadcast.png" alt="Obliviongram Broadcast Channel" width="92%"/>
</p>

---

### 5. Light Theme (Void Daylight) & Live Global Search
> Instant one-click switch to the crisp **Light Theme** alongside real-time **Global Search** discovering both registered users (`@username` / UUID) and public Groups & Channels ready to Join/Subscribe.

<p align="center">
  <img src="docs/screenshots/05-light-theme-search.png" alt="Obliviongram Light Theme and Global Search" width="92%"/>
</p>

---

### 6. Contacts Management & 24-Hour Stories
> Dedicated **Contacts** tab showing saved contacts with live online/last-seen presence indicators, paired with the interactive **Stories** bar and peer profile inspector.

<p align="center">
  <img src="docs/screenshots/06-contacts-and-stories.png" alt="Obliviongram Contacts and Stories" width="92%"/>
</p>

---

## 🙏 Credits

- **Course Specification:** Advanced Programming (Summer 2025), Shahid Beheshti University (SBU) — Instructor: Dr. Saeed Reza Kheradpisheh.
- **Core Technologies:** [OpenJFX (JavaFX 21)](https://openjfx.io/) • [PostgreSQL](https://www.postgresql.org/) • [HikariCP](https://github.com/brettwooldridge/HikariCP) • [Google Gson](https://github.com/google/gson) • [jBCrypt](https://www.mindrot.org/projects/jBCrypt/) • [JUnit 5](https://junit.org/junit5/) • [Docker](https://www.docker.com/).

---

## 📋 Changelog

### `v1.2.0` — Cosmic Void UI Polish & Live Visual Walkthrough
- Upgraded JavaFX UI to **Cosmic Void Night & Daylight** palettes with gradient outgoing bubbles, subtle elevation shadows, sleek custom scrollbars, color-coded role badges (`OWNER` / `ADMIN` / `MODERATOR`), rounded image previews, and embedded Faceless Void Arcana (Style 2) window & screen branding.
- Captured and embedded 6 live end-to-end JavaFX screenshots in `docs/screenshots/` showcasing every mandatory and bonus feature.

### `v1.1.0` — Dockerization, CI & Visual Documentation
- Added hardened multi-stage `Dockerfile` (Maven builder + non-root Alpine JRE 21 runtime + TCP `HEALTHCHECK`).
- Upgraded `docker-compose.yml` with `postgres:16-alpine`, `obliviongram-server`, named volumes, isolated bridge network, and optional `--profile tools` Adminer DB browser.
- Added `Makefile` developer shortcuts and `.github/workflows/ci.yml` CI pipeline.
- Added custom enhanced Faceless Void Arcana (Style 2) emblem (`docs/assets/logo.png`) & Retina hero banner (`docs/assets/banner.png`), and expanded `README.md` & `REPORT.md` with full Mermaid architecture, OOP, ER, sequence, deployment, and Git diagrams.

### `v1.0.0` — Initial Independent Release
- Complete greenfield rebuild as a 3-module Maven project (`shared`, `server`, `client`).
- Implemented all mandatory SBU features plus 9 bonus feature suites verified with live PostgreSQL + TCP integration tests.

---

## 📬 Contact Information

- **Author:** Ali Nadi ([@Al1Nad1](https://github.com/Al1Nad1))
- **Email:** ali.nadi.1214@gmail.com
- **Repository:** [https://github.com/Al1Nad1/Obliviongram](https://github.com/Al1Nad1/Obliviongram)
