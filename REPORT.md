<div align="center">

<img src="docs/assets/banner.png" alt="Obliviongram Technical Report Banner" width="100%"/>

# Technical Architecture & Implementation Report

*Complete engineering breakdown of **Obliviongram**: multi-module structure, OOP class hierarchy, Design Patterns, PostgreSQL schema, multithreaded TCP NDJSON protocol, Docker deployment topology, Conceptual E2EE design, and automated verification.*

[← Back to README](./README.md)

</div>

---

## Table of Contents

1. [Objectives & Architectural Motivation](#1-objectives--architectural-motivation)
2. [Multi-Module Structure & Package Map](#2-multi-module-structure--package-map)
3. [Object-Oriented Design & UML Class Diagram](#3-object-oriented-design--uml-class-diagram)
4. [Design Patterns Applied](#4-design-patterns-applied)
5. [Database Design & PostgreSQL ER Diagram](#5-database-design--postgresql-er-diagram)
6. [Networking, Multithreading & Real-Time Sequence](#6-networking-multithreading--real-time-sequence)
7. [Conceptual End-to-End Encryption (E2EE) Design](#7-conceptual-end-to-end-encryption-e2ee-design)
8. [Dockerized Deployment Topology](#8-dockerized-deployment-topology)
9. [Git Branching Workflow](#9-git-branching-workflow)
10. [Engineering Challenges & Solutions](#10-engineering-challenges--solutions)
11. [Evaluation Rubric & Test Verification](#11-evaluation-rubric--test-verification)

---

## 1. Objectives & Architectural Motivation

Obliviongram was architected from scratch as a clean, standalone messaging platform to satisfy every mandatory and bonus requirement of the **SBU Advanced Programming Final Project** while eliminating the classic failure modes of student client/server builds:

- **Compile-Time Protocol Safety:** Placing `RequestType`, `EventType`, `Packet`, `ProtocolCodec`, and domain entities in `obliviongram-shared` makes client/server command or field mismatches impossible.
- **Polymorphic Domain Modeling:** Modeling conversations through an abstract `Chat` hierarchy (`PrivateChat`, `GroupChat`, `Channel`) ensures posting and moderation rules live inside the domain model.
- **Production-Grade Persistence:** Replacing ad-hoc connections and hardcoded passwords with a `HikariCP` pool, `.env` configuration, and 10 normalized PostgreSQL tables with foreign keys, `CHECK` constraints, and indexes.
- **Thread-Safe Real-Time Concurrency:** Synchronized outbound socket writers per `ClientSession`, member-scoped broadcasts via `SessionRegistry`, and JavaFX UI thread marshaling through `ClientEventBus`.
- **Reproducible Deployment:** Packaging the backend and database into a hardened multi-stage `Dockerfile` and `docker-compose.yml` with healthchecks and automated GitHub Actions CI.

---

## 2. Multi-Module Structure & Package Map

| Module | Artifact | Core Responsibilities |
| :--- | :--- | :--- |
| **`obliviongram-shared`** | `com.obliviongram:obliviongram-shared` | Shared domain models (`User`, `Chat`, `PrivateChat`, `GroupChat`, `Channel`, `Message`, `ChatMember`, `ChatSummary`, `Contact`, `Story`), NDJSON `Packet` & `ProtocolCodec`, and RegEx `PasswordValidator` / `UsernameValidator`. |
| **`obliviongram-server`** | `com.obliviongram:obliviongram-server` | `ServerMain`, `ServerContext`, `ServerConfig`, `DatabaseManager` (HikariCP + auto-schema), `ChatFactory` / `MessageFactory`, 6 JDBC DAOs, 6 business services, multithreaded `SocketServer`, `ClientSession`, `SessionRegistry`, and `CommandDispatcher`. |
| **`obliviongram-client`** | `com.obliviongram:obliviongram-client` | JavaFX 21 desktop UI (`AuthView`, `MainView`, `Dialogs`, `AvatarHelper`, `TimeFormatter`, `VoiceRecorder`), async `SocketClient`, `ClientEventBus`, `ObliviongramApi`, `AppSession`, `MediaCache`, and Dark/Light CSS stylesheets. |

---

## 3. Object-Oriented Design & UML Class Diagram

All four pillars of Object-Oriented Programming are concretely applied:

- **Abstraction:** `Chat` is an `abstract class` defining the contract `getChatType()`, `canUserPost(UUID, MemberRole)`, and `canManageMembers(MemberRole)`.
- **Inheritance:** `PrivateChat`, `GroupChat`, and `Channel` inherit core attributes (`id`, `title`, `handle`, `description`, `avatarMediaId`, `createdAt`, `messageHistory`) and entity identity (`equals`, `hashCode`, `toString`).
- **Polymorphism:** `MessageService.sendMessage(...)` and `ChatService.addMember(...)` operate on a base `Chat` reference and delegate permission checks polymorphically (`Channel` denies `SUBSCRIBER`, `GroupChat` allows `MEMBER`, `PrivateChat` allows only the two participants).
- **Encapsulation:** Private/protected fields with defensive copies (`Collections.unmodifiableList`, `Collections.unmodifiableMap`), password hashes isolated inside `UserDao.UserAuthRecord` (never placed on `User`), and overridden `equals()`, `hashCode()`, and `toString()` across all domain classes.

```mermaid
classDiagram
    class User {
        -UUID id
        -String username
        -String displayName
        -String bio
        -String avatarMediaId
        -UserStatus status
        -Instant lastSeen
        -boolean hidePresence
        +equals(Object) boolean
        +hashCode() int
        +toString() String
    }

    class Chat {
        <<abstract>>
        #UUID id
        #String title
        #String handle
        #String description
        #String avatarMediaId
        #Instant createdAt
        #List~Message~ messageHistory
        +getChatType()* ChatType
        +canUserPost(UUID, MemberRole)* boolean
        +canManageMembers(MemberRole)* boolean
        +equals(Object) boolean
        +toString() String
    }

    class PrivateChat {
        -UUID userOneId
        -UUID userTwoId
        +getChatType() ChatType
        +canUserPost(UUID, MemberRole) boolean
        +canManageMembers(MemberRole) boolean
        +getPeerId(UUID) UUID
    }

    class GroupChat {
        -UUID creatorId
        -boolean isPublic
        -Map~UUID, MemberRole~ members
        +getChatType() ChatType
        +canUserPost(UUID, MemberRole) boolean
        +canManageMembers(MemberRole) boolean
    }

    class Channel {
        -UUID ownerId
        -boolean isPublic
        -Map~UUID, MemberRole~ subscribers
        +getChatType() ChatType
        +canUserPost(UUID, MemberRole) boolean
        +canManageMembers(MemberRole) boolean
    }

    class Message {
        -UUID id
        -UUID chatId
        -UUID senderId
        -MessageType type
        -String content
        -String mediaId
        -UUID replyToMessageId
        -UUID forwardedFromUserId
        -ReadStatus status
        -boolean edited
        -boolean deleted
        -Instant sentAt
        +getPreviewText() String
        +equals(Object) boolean
        +toString() String
    }

    Chat <|-- PrivateChat
    Chat <|-- GroupChat
    Chat <|-- Channel
    Chat "1" o-- "*" Message : contains
    User "1" -- "*" Message : sends
```

---

## 4. Design Patterns Applied

| # | Pattern | Classes | Architectural Role |
| :-: | :--- | :--- | :--- |
| 1 | **Singleton** | `DatabaseManager` | Owns the single `HikariDataSource` pool and runs idempotent `schema.sql` initialization once. |
| 2 | **DAO / Repository** | `UserDao`, `ChatDao`, `MessageDao`, `ContactDao`, `StoryDao`, `MediaDao` | Encapsulates 100% of parameterized JDBC queries behind clean Java methods. |
| 3 | **Factory Method** | `ChatFactory`, `MessageFactory` | Centralizes instantiation of `PrivateChat`, `GroupChat`, `Channel`, and text/media/forwarded `Message` variants. |
| 4 | **Command / Strategy** | `CommandHandler`, `CommandDispatcher` | Maps every `RequestType` in an `EnumMap` to an isolated handler with centralized session authentication and error translation. |
| 5 | **Observer** | `ClientEventBus`, `MainView` | Decouples socket I/O threads from JavaFX UI updates, dispatching events safely on the FX Application Thread. |
| 6 | **Facade** | `ObliviongramApi` | Exposes strongly-typed `CompletableFuture<T>` methods to UI controllers while hiding NDJSON packet correlation. |

---

## 5. Database Design & PostgreSQL ER Diagram

Defined in [`obliviongram-server/src/main/resources/db/schema.sql`](./obliviongram-server/src/main/resources/db/schema.sql), the schema enforces relational integrity across 10 normalized tables:

- **`private_chat_pairs`**: Enforces `PRIMARY KEY (user_low_id, user_high_id)` and `CHECK (user_low_id < user_high_id)` so two users can never create duplicate private chats.
- **`chat_members`**: Stores role-based permissions (`OWNER`, `ADMIN`, `MODERATOR`, `MEMBER`, `SUBSCRIBER`) and per-user state (`pinned`, `muted`, `archived`).
- **`messages`, `message_receipts`, `message_reactions`**: Support text + multimedia payloads, replies (`reply_to_id`), forwarding (`forwarded_from_id`), soft deletion, per-recipient read tracking, and emoji reactions.
- **`media_files`, `contacts`, `stories`**: Support 15 MB binary attachments on disk, explicit contact aliases, and auto-expiring 24-hour stories.

```mermaid
erDiagram
    users ||--o{ chat_members : joins
    users ||--o{ messages : sends
    users ||--o{ contacts : saves
    users ||--o{ stories : posts
    users ||--o{ media_files : uploads
    chats ||--o| private_chat_pairs : links_pair
    chats ||--o{ chat_members : has
    chats ||--o{ messages : contains
    media_files ||--o{ messages : attached_to
    messages ||--o{ message_receipts : tracked_by
    messages ||--o{ message_reactions : reacted_with

    users {
        uuid id PK
        varchar username UK
        varchar display_name
        varchar password_hash
        text bio
        varchar avatar_media_id
        varchar status
        boolean hide_presence
        timestamptz last_seen
        timestamptz created_at
    }

    chats {
        uuid id PK
        varchar type
        varchar title
        varchar handle UK
        text description
        varchar avatar_media_id
        uuid creator_id FK
        boolean is_public
        timestamptz created_at
    }

    private_chat_pairs {
        uuid user_low_id PK,FK
        uuid user_high_id PK,FK
        uuid chat_id UK,FK
    }

    chat_members {
        uuid chat_id PK,FK
        uuid user_id PK,FK
        varchar role
        boolean pinned
        boolean muted
        boolean archived
        timestamptz joined_at
    }

    messages {
        uuid id PK
        uuid chat_id FK
        uuid sender_id FK
        varchar message_type
        text content
        varchar media_id FK
        varchar media_file_name
        bigint media_size
        uuid reply_to_id FK
        uuid forwarded_from_id FK
        varchar status
        boolean is_edited
        boolean is_deleted
        timestamptz sent_at
        timestamptz edited_at
    }

    message_receipts {
        uuid message_id PK,FK
        uuid user_id PK,FK
        varchar status
        timestamptz updated_at
    }

    message_reactions {
        uuid message_id PK,FK
        uuid user_id PK,FK
        varchar emoji PK
        timestamptz created_at
    }

    contacts {
        uuid owner_id PK,FK
        uuid contact_user_id PK,FK
        varchar alias
        timestamptz added_at
    }

    stories {
        uuid id PK
        uuid user_id FK
        varchar media_id FK
        varchar media_type
        text caption
        timestamptz created_at
        timestamptz expires_at
    }

    media_files {
        varchar media_id PK
        uuid uploader_id FK
        varchar original_name
        varchar mime_type
        bigint size_bytes
        text storage_path
        timestamptz created_at
    }
```

---

## 6. Networking, Multithreading & Real-Time Sequence

All client-server traffic flows over persistent TCP connections using **newline-delimited JSON (NDJSON)**:
- **Server Concurrency:** `SocketServer` dispatches each accepted socket onto an `ExecutorService` pool. `ClientSession.send(Packet)` acquires a per-session `writeLock` so concurrent direct responses and cross-thread event pushes never interleave bytes on the TCP stream.
- **Scoped Broadcasting:** `SessionRegistry` maps `UUID -> Set<ClientSession>` (supporting multiple open windows per user) and broadcasts events exclusively to the target chat's member IDs queried from PostgreSQL.
- **Client Concurrency:** `SocketClient` maintains a daemon reader thread that completes `CompletableFuture<Packet>` entries by `requestId` for responses and routes `EVENT` packets to `ClientEventBus`.

```mermaid
sequenceDiagram
    participant Alice as Alice (JavaFX Client)
    participant Server as CommandDispatcher + SocketServer
    participant DB as PostgreSQL (HikariCP)
    participant Bob as Bob (JavaFX Client)

    Alice->>Server: REQ(id=r1, SEND_MESSAGE, chatId, text)
    Server->>DB: Load Chat + MemberRole -> chat.canUserPost()
    Server->>DB: INSERT INTO messages
    Server->>Server: SessionRegistry.isOnline(Bob) == true -> status = DELIVERED
    Server-->>Alice: RES(id=r1, ok=true, message[DELIVERED])
    Server-->>Bob: EVENT(MESSAGE_NEW, message)
    Bob->>Server: REQ(id=r2, MARK_READ, chatId)
    Server->>DB: UPSERT message_receipts (READ) + UPDATE messages
    Server-->>Bob: RES(id=r2, ok=true, markedCount=1)
    Server-->>Alice: EVENT(MESSAGE_STATUS_UPDATED, status=READ)
```

---

## 7. Conceptual End-to-End Encryption (E2EE) Design

To upgrade Obliviongram private chats into zero-knowledge **Secret Chats** (modeled after Signal Protocol / Telegram Secret Chats):

```mermaid
sequenceDiagram
    participant Alice as Alice Device
    participant Server as Untrusted Relay Server
    participant Bob as Bob Device

    Bob->>Server: Publish Public Key Bundle (IK_B, SPK_B, OPK_B)
    Alice->>Server: Fetch Bob's Public Key Bundle
    Alice->>Alice: X3DH Key Agreement -> Master Secret SK + Double Ratchet Root Key
    Alice->>Alice: Encrypt plaintext with AES-256-GCM(MK_1) -> Ciphertext C1
    Alice->>Server: SEND_MESSAGE(ciphertext=C1, ratchetPub=EK_A, nonce)
    Server->>Bob: EVENT(MESSAGE_NEW, ciphertext=C1, ratchetPub=EK_A, nonce)
    Bob->>Bob: X3DH + Ratchet Step -> Derive MK_1 -> Decrypt C1
```

1. **Device Key Generation:** Each client generates a Curve25519 Identity Key ($IK$), Signed Pre-Key ($SPK$), and One-Time Pre-Keys ($OPK_i$). Private keys remain encrypted locally; only public bundles are uploaded to `user_key_bundles`.
2. **X3DH Session Setup:** Alice combines her identity key and an ephemeral key $EK_A$ with Bob's bundle to derive a shared master secret $SK$ without Bob needing to be online.
3. **Double Ratchet Forward Secrecy:** Every message derives a fresh **AES-256-GCM** message key $MK_n$ via HKDF ratcheting, guaranteeing both forward secrecy (compromising $MK_n$ does not expose earlier messages) and post-compromise security.
4. **MITM Verification:** Both participants verify a visual safety fingerprint computed from $\text{SHA-256}(IK_{A,pub} \parallel IK_{B,pub})$.
5. **Architectural Trade-off:** Because the server stores only opaque ciphertext, server-side SQL full-text search is disabled for E2EE chats and replaced by client-side search over the local decrypted store.

---

## 8. Dockerized Deployment Topology

```mermaid
flowchart TD
    subgraph Build["Multi-Stage Dockerfile"]
        S1["Stage 1: maven:3.9.9-eclipse-temurin-21-alpine<br/>Cached dependency:go-offline + package shared & server"]
        S2["Stage 2: eclipse-temurin:21-jre-alpine<br/>Non-root user 'obliviongram'<br/>Separated /app/libs & /app/obliviongram-server.jar<br/>TCP HEALTHCHECK :9090"]
        S1 -->|COPY artifacts| S2
    end

    subgraph Compose["docker-compose.yml (obliviongram-net)"]
        PG["postgres:16-alpine<br/>Healthcheck: pg_isready<br/>Auto-init: schema.sql"]
        SRV["obliviongram-server:1.0.0<br/>depends_on: postgres (service_healthy)<br/>Port 9090"]
        ADM["adminer:4 (profile: tools)<br/>Port 8080"]
        V1[("obliviongram_pgdata")]
        V2[("obliviongram_media")]

        S2 --> SRV
        SRV --> PG
        PG --- V1
        SRV --- V2
        ADM -.-> PG
    end
```

---

## 9. Git Branching Workflow

Obliviongram strictly follows the branching discipline required by the SBU project specification: every feature is developed on a dedicated branch, merged with `--no-ff` into `Develop`, preserved permanently (never deleted), and integrated into `main`:

```mermaid
flowchart LR
    M0["main: initial scaffold"] --> D0["Develop"]
    D0 --> F1["feature/shared-models"] --> D1["Develop (merge)"]
    D1 --> F2["feature/server-database"] --> D2["Develop (merge)"]
    D2 --> F3["feature/javafx-client"] --> D3["Develop (merge)"]
    D3 --> F4["docs/readme-and-report"] --> D4["Develop (merge)"]
    D4 --> M1["main: v1.0.0"]
    D4 --> F5["feature/dockerize"] --> D5["Develop (merge)"]
    D5 --> F6["docs/visual-showcase-md"] --> D6["Develop (merge)"]
    D6 --> M2["main: v1.1.0"]
```

---

## 10. Engineering Challenges & Solutions

| Challenge | Root Cause | Concrete Solution |
| :--- | :--- | :--- |
| **Java vs. PostgreSQL UUID Ordering** | Java's `UUID.compareTo()` uses signed 64-bit `long` comparison, whereas PostgreSQL's `uuid < uuid` uses unsigned 128-bit ordering — causing occasional `CHECK (user_low_id < user_high_id)` failures on random UUIDs! | Caught immediately by our live PostgreSQL integration test and fixed in `ChatDao.getOrCreatePrivateChat` by comparing canonical lowercase strings (`userA.toString().compareTo(userB.toString()) < 0`), which matches PostgreSQL's unsigned byte ordering 100%. |
| **Protocol Drift Between Client & Server** | Independent JSON schemas easily diverge in field names (`pwd` vs `password`) and command strings. | Unified both sides on `obliviongram-shared` with enum-typed `RequestType`, `EventType`, and `ProtocolCodec`. |
| **Corrupted Concurrent Socket Frames** | Writing responses and broadcast events from different threads to one `BufferedWriter` interleaves JSON lines. | Added per-session `writeLock` synchronization in `ClientSession.send(...)`. |
| **JavaFX Threading & Headless Testability** | Background socket threads cannot mutate JavaFX scene nodes directly, yet unit tests run without a JavaFX toolkit. | Built `ClientEventBus` to marshal via `Platform.runLater(...)` with a clean headless fallback for JUnit 5. |

---

## 11. Evaluation Rubric & Test Verification

| SBU Evaluation Criterion | Weight | Verification in Obliviongram |
| :--- | :---: | :--- |
| **Functionality** | 50% | All 7 mandatory modules implemented & verified via live dual-client TCP + PostgreSQL integration tests (`ObliviongramServerIntegrationTest`). |
| **Code Quality & OOP** | 15% | Abstract `Chat` hierarchy, polymorphic permissions, `equals`/`hashCode`/`toString`, 6 Design Patterns, clean 3-module layout. |
| **JavaFX GUI** | 15% | Responsive 3-pane desktop UI with Dark/Light themes, media lightbox, voice recorder, stories, search, and role inspector. |
| **Database Design & Integration** | 10% | 10 normalized PostgreSQL tables, HikariCP pool, 100% parameterized `PreparedStatement` DAOs, transactional pair deduplication. |
| **Version Control & README** | 10% | Clean preserved feature branches merged to `Develop` and `main`, complete `README.md`, visual `REPORT.md`, and CI badge. |
| **Bonus Features** | +20% | Multimedia (Images/GIFs/Voice/Video/Files), Edit/Delete, Replies/Forwarding/Reactions, Presence toggle, Stories, Roles, Contacts, Themes, Conceptual E2EE, Docker Compose & CI. |

---

## 12. Visual UI Showcase

| Private Chat & Multimedia (Dark) | Group Chat & Role Hierarchy |
| :---: | :---: |
| ![Private Chat](docs/screenshots/02-private-chat-dark.png) | ![Group Roles](docs/screenshots/03-group-chat-roles.png) |

| Broadcast Channel (Read-Only) | Light Theme & Global Search |
| :---: | :---: |
| ![Channel](docs/screenshots/04-channel-broadcast.png) | ![Light Search](docs/screenshots/05-light-theme-search.png) |
