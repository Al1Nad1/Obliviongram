# Obliviongram — Technical Design & Implementation Report

This document explains **how Obliviongram is structured, designed, and implemented** from the ground up, fulfilling the technical report requirements of the SBU Advanced Programming Final Project specification.

---

## 1. Objectives & Architectural Motivation

Obliviongram was built independently from scratch to deliver a clean, maintainable, bug-free Telegram-inspired desktop messaging system with five core engineering goals:

1. **Single Source of Truth (`obliviongram-shared`):** Eliminate client/server protocol drift by compiling both the TCP server and the JavaFX desktop client against the exact same `RequestType`, `EventType`, `Packet`, and domain model classes.
2. **True Object-Oriented Design:** Model conversations with an abstract `Chat` hierarchy (`PrivateChat`, `GroupChat`, `Channel`) so authorization and behavior are enforced polymorphically rather than via brittle conditionals.
3. **Normalized Relational Persistence:** Store all accounts, chats, memberships, messages, read receipts, reactions, contacts, stories, and media metadata in **PostgreSQL** via parameterized JDBC (`PreparedStatement`) and a **HikariCP** connection pool.
4. **Thread-Safe Real-Time Concurrency:** Support multiple concurrent TCP clients with synchronized outbound socket writes, targeted member-only event broadcasting, and JavaFX UI updates marshaled cleanly via `Platform.runLater`.
5. **Security by Default:** Enforce RegEx password complexity, hash passwords with **BCrypt**, externalize all DB credentials via `.env` / environment variables, and guard every protected protocol action behind authenticated sessions.

---

## 2. Project Structure & Module Breakdown

```text
Obliviongram/
├── pom.xml                                  # Parent Maven POM (Java 21, centralized dependency versions)
├── obliviongram-shared/                     # Shared domain models, wire protocol, and validators
│   └── com.obliviongram.shared
│       ├── model/                           # User, Chat (abstract), PrivateChat, GroupChat, Channel,
│       │                                    # Message, ChatMember, ChatSummary, Contact, Story, Enums
│       ├── protocol/                        # Packet, RequestType, EventType, ProtocolCodec (Gson)
│       └── util/                            # PasswordValidator (RegEx), UsernameValidator (RegEx)
│
├── obliviongram-server/                     # Multithreaded TCP Server + PostgreSQL persistence
│   └── com.obliviongram.server
│       ├── ServerMain.java                  # Standalone server entrypoint with shutdown hook
│       ├── ServerContext.java               # Dependency wiring & lifecycle container
│       ├── config/                          # ServerConfig (.env loader), DatabaseManager (HikariCP Singleton)
│       ├── factory/                         # ChatFactory, MessageFactory (Factory Method)
│       ├── dao/                             # UserDao, ChatDao, MessageDao, ContactDao, StoryDao, MediaDao
│       ├── service/                         # AuthService, ChatService, MessageService, MediaService,
│       │                                    # ContactService, StoryService, ServiceException
│       ├── net/                             # SocketServer, ClientSession, SessionRegistry
│       └── handler/                         # CommandHandler (Strategy), CommandDispatcher (Command Pattern)
│   └── resources/db/schema.sql              # Normalized PostgreSQL DDL applied idempotently on startup
│
└── obliviongram-client/                     # JavaFX 21 Desktop Application
    └── com.obliviongram.client
        ├── ObliviongramApp.java             # JavaFX Application lifecycle
        ├── ObliviongramLauncher.java        # Non-JPMS launcher wrapper
        ├── net/                             # SocketClient, ClientEventBus (Observer), ObliviongramApi
        ├── state/                           # AppSession, MediaCache (memory + disk)
        └── ui/                              # AuthView, MainView, Dialogs, AvatarHelper, TimeFormatter, VoiceRecorder
    └── resources/css/                       # base.css, theme-dark.css, theme-light.css
```

---

## 3. Object-Oriented Design & UML Class Diagram

All four OOP pillars are applied deliberately:
- **Abstraction:** `Chat` is an `abstract class` declaring `getChatType()`, `canUserPost(UUID, MemberRole)`, and `canManageMembers(MemberRole)`.
- **Inheritance:** `PrivateChat`, `GroupChat`, and `Channel` extend `Chat`, inheriting shared metadata (`id`, `title`, `handle`, `description`, `avatarMediaId`, `createdAt`, `messageHistory`).
- **Polymorphism:** `MessageService.sendMessage(...)` and `ChatService.addMember(...)` load a base `Chat` reference and invoke `chat.canUserPost(...)` / `chat.canManageMembers(...)`, allowing each subclass to enforce its own rules dynamically (for example, `Channel` rejects `SUBSCRIBER` posts while `GroupChat` permits `MEMBER` posts).
- **Encapsulation:** Private/protected fields with controlled getters/setters, unmodifiable collection views (`Collections.unmodifiableList`), password hashes isolated inside `UserDao.UserAuthRecord` (never serialized to `User`), and proper `equals()`, `hashCode()`, and `toString()` overrides on every entity (`User`, `Chat`, `Message`, `ChatMember`, `ChatSummary`, `Contact`, `Story`).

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

## 4. Design Patterns Implemented

| Pattern | Location | Purpose in Obliviongram |
| :--- | :--- | :--- |
| **Singleton** | `DatabaseManager` | Manages a single thread-safe `HikariDataSource` pool and runs `schema.sql` initialization once per server instance. |
| **DAO / Repository** | `UserDao`, `ChatDao`, `MessageDao`, `ContactDao`, `StoryDao`, `MediaDao` | Isolates all SQL and JDBC logic behind clean Java interfaces so domain models remain persistence-agnostic. |
| **Factory Method** | `ChatFactory`, `MessageFactory` | Instantiates concrete `PrivateChat`, `GroupChat`, `Channel`, and typed `Message` objects (text, media, forwarded) cleanly. |
| **Command / Strategy** | `CommandHandler`, `CommandDispatcher` | Maps every `RequestType` enum to an isolated handler method in an `EnumMap`, replacing monolithic switch blocks and centralizing auth & error handling. |
| **Observer** | `ClientEventBus`, `MainView` | Decouples the background TCP socket reader thread from JavaFX UI components, automatically marshaling push events onto the FX Application Thread. |
| **Facade** | `ObliviongramApi` | Hides raw JSON/NDJSON packet construction and correlation behind strongly-typed `CompletableFuture<T>` methods for the UI layer. |

---

## 5. Database Design (PostgreSQL ER Diagram)

The schema (`obliviongram-server/src/main/resources/db/schema.sql`) uses 10 normalized tables with `UUID` primary keys, `ON DELETE CASCADE` referential integrity, `CHECK` constraints, and targeted indexes:

- **`private_chat_pairs`** stores `(user_low_id, user_high_id)` with `CHECK (user_low_id < user_high_id)` so two users can never accidentally create duplicate 1-on-1 conversations.
- **`chat_members`** unifies memberships across private chats, groups, and channels with role-based access (`OWNER`, `ADMIN`, `MODERATOR`, `MEMBER`, `SUBSCRIBER`) and per-user preferences (`pinned`, `muted`, `archived`).
- **`messages` + `message_receipts` + `message_reactions`** track text & media payloads, reply threading (`reply_to_id`), forwarding (`forwarded_from_id`), soft deletion, edit timestamps, per-recipient read receipts, and emoji reactions.
- **`media_files`** stores file metadata while raw bytes live safely in `storage/media/`.
- **`contacts`** and **`stories`** (with `expires_at` 24-hour TTL filtering) power social features.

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

## 6. Networking, Multithreading & Real-Time Sync (Sequence Diagram)

Every TCP connection exchanges **newline-delimited JSON (NDJSON)** envelopes (`Packet`):
- **Requests (`kind = "REQ"`)** carry a unique `requestId` UUID, a `RequestType action`, and a JSON `payload`.
- **Responses (`kind = "RES"`)** echo the same `requestId`, `ok: true/false`, and `payload` or `errorCode`/`errorMessage`.
- **Push Events (`kind = "EVENT"`)** carry an `EventType event` and `payload` pushed asynchronously to online members.

On the server, `SocketServer` delegates accepted sockets to an `ExecutorService` thread pool. Each `ClientSession` synchronizes outbound writes on a dedicated `writeLock` so concurrent response writes and push broadcasts from other threads can never corrupt JSON frames.

```mermaid
sequenceDiagram
    participant Alice as Alice (JavaFX Client)
    participant Server as CommandDispatcher + SocketServer
    participant DB as PostgreSQL (HikariCP)
    participant Bob as Bob (JavaFX Client)

    Alice->>Server: REQ(id=r1, SEND_MESSAGE, chatId, text)
    Server->>DB: Load Chat + MemberRole -> verify chat.canUserPost()
    Server->>DB: INSERT INTO messages
    Server->>DB: Check SessionRegistry -> Bob is online -> status = DELIVERED
    Server-->>Alice: RES(id=r1, ok=true, message[DELIVERED])
    Server-->>Bob: EVENT(MESSAGE_NEW, message)
    Bob->>Server: REQ(id=r2, MARK_READ, chatId)
    Server->>DB: UPSERT message_receipts (READ) + UPDATE messages
    Server-->>Bob: RES(id=r2, ok=true, markedCount=1)
    Server-->>Alice: EVENT(MESSAGE_STATUS_UPDATED, status=READ)
```

---

## 7. Conceptual End-to-End Encryption (E2EE) Design (Bonus)

To extend Obliviongram's private chats to full **End-to-End Encryption (E2EE)** (analogous to Telegram Secret Chats / Signal Protocol) without trusting the server with plaintext:

1. **Identity & Pre-Key Registration (Client-Side):**
   - Upon first login on a device, the client generates a long-term Curve25519 **Identity Key Pair** $(IK_{pub}, IK_{priv})$, a signed medium-term **Signed Pre-Key** $(SPK_{pub}, SPK_{priv})$, and a batch of one-time pre-keys $OPK_i$.
   - Private keys never leave local encrypted device storage; only public key bundles are uploaded to a `user_key_bundles` table on the server.
2. **Session Establishment (X3DH Key Agreement):**
   - When Alice initiates a Secret Chat with Bob, she fetches Bob's public key bundle from the server, generates an ephemeral key pair $EK_A$, and computes the shared master secret $SK$ via Extended Triple Diffie-Hellman (X3DH).
3. **Per-Message Forward Secrecy (Double Ratchet):**
   - Each message derives a fresh symmetric **AES-256-GCM** message key $MK_n$ via HKDF ratcheting, encrypting the plaintext + media keys along with an authentication tag and sequence number.
   - The server receives only `{chatId, ciphertextBase64, nonce, ratchetPublicKey}` in `messages.content`, storing and routing opaque bytes it cannot decrypt.
4. **Verification & Trade-offs:**
   - Both users compare a visual safety fingerprint (SHA-256 hash of $IK_{A,pub} \parallel IK_{B,pub}$) to prevent MITM attacks.
   - Because the server cannot read ciphertext, server-side `SEARCH_MESSAGES` is disabled for E2EE chats in favor of local client-side search over decrypted cache.

---

## 8. Key Challenges Faced & How They Were Solved

1. **Preventing Client/Server Protocol Mismatches:** Solved by introducing `obliviongram-shared` as a compiled Maven dependency of both `server` and `client` with enum-backed `RequestType`/`EventType` and a single `ProtocolCodec`.
2. **Thread Safety on Shared Socket Streams:** Solved by guarding `BufferedWriter` inside `ClientSession.send(...)` with a dedicated `writeLock` and storing active sessions in a `ConcurrentHashMap<UUID, Set<ClientSession>>` supporting multiple concurrent windows per user.
3. **JavaFX UI Threading:** Solved via `ClientEventBus` automatically wrapping listener notifications in `Platform.runLater(...)` while staying testable in headless JUnit environments.
4. **Media Transfer & Caching:** Solved by storing raw media files safely on disk (`storage/media/`) with PostgreSQL metadata (`media_files`) and an async `MediaCache` on the client that caches downloaded images/avatars in memory and temp disk.
5. **Private Chat Deduplication:** Solved at the database constraint level with `private_chat_pairs(user_low_id, user_high_id)` enforcing `user_low_id < user_high_id` inside a transaction.

---

## 9. Testing & Verification Strategy

Obliviongram includes automated JUnit 5 suites across all three modules executed via `mvn clean verify`:
- **`SharedModelsAndProtocolTest`** (`obliviongram-shared`): Verifies OOP polymorphism (`PrivateChat`, `GroupChat`, `Channel` permissions), `equals`/`hashCode`/`toString`, RegEx password/username validation, and NDJSON `Packet` round-trip serialization.
- **`ObliviongramServerIntegrationTest`** (`obliviongram-server`): Boots a real `ServerContext` against a live PostgreSQL 16 test database (`obliviongram_test`) and connects two concurrent TCP clients (`Alice` and `Bob`), verifying: auth guard, weak password rejection, BCrypt auth, PV deduplication, real-time `MESSAGE_NEW` push, `DELIVERED` → `READ` receipts, binary PNG upload/download byte-for-byte, edit, reactions, group creation, forwarding, public channel search, subscriber `FORBIDDEN` enforcement, admin promotion & posting, contacts, and 24-hour stories.
- **`ClientEventBusAndFormattingTest`** (`obliviongram-client`): Verifies Observer event subscription/unsubscription and privacy-aware presence formatting.
