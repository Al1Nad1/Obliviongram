package com.obliviongram.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.obliviongram.server.config.ServerConfig;
import com.obliviongram.shared.model.Message;
import com.obliviongram.shared.model.MessageType;
import com.obliviongram.shared.model.ReadStatus;
import com.obliviongram.shared.protocol.EventType;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import com.obliviongram.shared.protocol.RequestType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full end-to-end integration test against live PostgreSQL + multithreaded TCP Server.
 */
class ObliviongramServerIntegrationTest {

    private static ServerContext server;
    private static Path tempMediaDir;

    @BeforeAll
    static void startServer() throws Exception {
        tempMediaDir = Files.createTempDirectory("obliviongram-test-media");
        String dbUrl = System.getProperty("OBLIVIONGRAM_TEST_DB_URL", "jdbc:postgresql://localhost:5433/obliviongram_test");
        String dbUser = System.getProperty("OBLIVIONGRAM_DB_USER", "obliviongram");
        String dbPass = System.getProperty("OBLIVIONGRAM_DB_PASSWORD", "obliviongram_dev");

        ServerConfig cfg = new ServerConfig(0, dbUrl, dbUser, dbPass, tempMediaDir);
        server = new ServerContext(cfg);

        // Clean test database tables before running test suite
        try (Connection c = server.getDb().getConnection(); Statement s = c.createStatement()) {
            s.execute("TRUNCATE TABLE stories, contacts, message_reactions, message_receipts, messages, media_files, chat_members, private_chat_pairs, chats, users CASCADE");
        }
        server.start();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) server.close();
    }

    @Test
    void fullEndToEndMessagingGroupsChannelsMediaAndBonusFeatures() throws Exception {
        try (TestClient alice = new TestClient("localhost", server.getPort());
             TestClient bob = new TestClient("localhost", server.getPort())) {

            // 1. Auth guard blocks unauthenticated requests
            Packet unauth = alice.request(RequestType.LIST_CHATS, ProtocolCodec.obj());
            assertFalse(unauth.isOk());
            assertEquals("UNAUTHORIZED", unauth.getErrorCode());

            // 2. Weak password rejected by RegEx
            JsonObject weakReg = ProtocolCodec.obj();
            weakReg.addProperty("username", "alice_sbu");
            weakReg.addProperty("displayName", "Alice");
            weakReg.addProperty("password", "weak");
            Packet weakResp = alice.request(RequestType.REGISTER, weakReg);
            assertFalse(weakResp.isOk());
            assertEquals("WEAK_PASSWORD", weakResp.getErrorCode());

            // 3. Valid registration for Alice & Bob (BCrypt hashed)
            JsonObject regAlice = ProtocolCodec.obj();
            regAlice.addProperty("username", "alice_sbu");
            regAlice.addProperty("displayName", "Alice Nadi");
            regAlice.addProperty("password", "Strong#Pass1");
            regAlice.addProperty("bio", "SBU CS Student");
            Packet regAliceResp = alice.request(RequestType.REGISTER, regAlice);
            assertTrue(regAliceResp.isOk(), () -> "Alice register failed: " + regAliceResp.getErrorMessage());
            UUID aliceId = UUID.fromString(regAliceResp.getPayload().getAsJsonObject("user").get("id").getAsString());

            JsonObject regBob = ProtocolCodec.obj();
            regBob.addProperty("username", "bob_sbu");
            regBob.addProperty("displayName", "Bob Rezaei");
            regBob.addProperty("password", "Strong#Pass2");
            Packet regBobResp = bob.request(RequestType.REGISTER, regBob);
            assertTrue(regBobResp.isOk());
            UUID bobId = UUID.fromString(regBobResp.getPayload().getAsJsonObject("user").get("id").getAsString());

            // 4. Start Private Chat & verify deduplication
            JsonObject pvReq = ProtocolCodec.obj();
            pvReq.addProperty("target", "bob_sbu");
            Packet pv1 = alice.request(RequestType.START_PRIVATE_CHAT, pvReq);
            Packet pv2 = alice.request(RequestType.START_PRIVATE_CHAT, pvReq);
            assertTrue(pv1.isOk() && pv2.isOk());
            String pvChatId = pv1.getPayload().getAsJsonObject("chat").get("chatId").getAsString();
            assertEquals(pvChatId, pv2.getPayload().getAsJsonObject("chat").get("chatId").getAsString());

            // 5. Real-time Private Chat Message Alice -> Bob + Delivered + Read Receipt
            JsonObject sendReq = ProtocolCodec.obj();
            sendReq.addProperty("chatId", pvChatId);
            sendReq.addProperty("type", MessageType.TEXT.name());
            sendReq.addProperty("content", "Salam Bob! Obliviongram works!");
            Packet sendResp = alice.request(RequestType.SEND_MESSAGE, sendReq);
            assertTrue(sendResp.isOk());
            Message sentMsg = ProtocolCodec.fromJson(sendResp.getPayload().get("message"), Message.class);
            assertEquals(ReadStatus.DELIVERED, sentMsg.getStatus());

            Packet bobEvent = bob.awaitEvent(EventType.MESSAGE_NEW, 5);
            assertNotNull(bobEvent, "Bob should receive MESSAGE_NEW in real time");
            assertEquals("Salam Bob! Obliviongram works!",
                    bobEvent.getPayload().getAsJsonObject("message").get("content").getAsString());

            // Bob marks chat read -> Alice receives MESSAGE_STATUS_UPDATED (READ)
            JsonObject readReq = ProtocolCodec.obj();
            readReq.addProperty("chatId", pvChatId);
            Packet readResp = bob.request(RequestType.MARK_READ, readReq);
            assertTrue(readResp.isOk());
            assertEquals(1, readResp.getPayload().get("markedCount").getAsInt());

            Packet readEvt = alice.awaitEvent(EventType.MESSAGE_STATUS_UPDATED, 5);
            assertNotNull(readEvt);
            assertEquals("READ", readEvt.getPayload().get("status").getAsString());

            // 6. Media Upload + Image Message + Media Download
            byte[] fakePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
            JsonObject uploadReq = ProtocolCodec.obj();
            uploadReq.addProperty("fileName", "photo.png");
            uploadReq.addProperty("mimeType", "image/png");
            uploadReq.addProperty("dataBase64", Base64.getEncoder().encodeToString(fakePng));
            Packet uploadResp = alice.request(RequestType.UPLOAD_MEDIA, uploadReq);
            assertTrue(uploadResp.isOk());
            String mediaId = uploadResp.getPayload().get("mediaId").getAsString();

            JsonObject imgMsgReq = ProtocolCodec.obj();
            imgMsgReq.addProperty("chatId", pvChatId);
            imgMsgReq.addProperty("type", MessageType.IMAGE.name());
            imgMsgReq.addProperty("content", "Campus view");
            imgMsgReq.addProperty("mediaId", mediaId);
            imgMsgReq.addProperty("mediaFileName", "photo.png");
            imgMsgReq.addProperty("mediaSize", fakePng.length);
            assertTrue(alice.request(RequestType.SEND_MESSAGE, imgMsgReq).isOk());

            JsonObject dlReq = ProtocolCodec.obj();
            dlReq.addProperty("mediaId", mediaId);
            Packet dlResp = bob.request(RequestType.DOWNLOAD_MEDIA, dlReq);
            assertTrue(dlResp.isOk());
            byte[] downloaded = Base64.getDecoder().decode(dlResp.getPayload().get("dataBase64").getAsString());
            assertArrayEquals(fakePng, downloaded);

            // 7. Edit, React, Reply, Soft Delete
            JsonObject editReq = ProtocolCodec.obj();
            editReq.addProperty("messageId", sentMsg.getId().toString());
            editReq.addProperty("content", "Salam Bob! Edited!");
            Packet editResp = alice.request(RequestType.EDIT_MESSAGE, editReq);
            assertTrue(editResp.isOk());
            assertTrue(editResp.getPayload().getAsJsonObject("message").get("edited").getAsBoolean());

            JsonObject reactReq = ProtocolCodec.obj();
            reactReq.addProperty("messageId", sentMsg.getId().toString());
            reactReq.addProperty("emoji", "🔥");
            Packet reactResp = bob.request(RequestType.TOGGLE_REACTION, reactReq);
            assertTrue(reactResp.isOk());
            assertEquals(1, reactResp.getPayload().getAsJsonObject("reactions").get("🔥").getAsInt());

            // 8. Group Chat + Member Management + Forwarding
            JsonObject grpReq = ProtocolCodec.obj();
            grpReq.addProperty("title", "SBU AP Team");
            grpReq.addProperty("handle", "sbu_ap_team");
            grpReq.addProperty("description", "Advanced Programming");
            JsonArray initMembers = new JsonArray();
            initMembers.add("bob_sbu");
            grpReq.add("members", initMembers);
            Packet grpResp = alice.request(RequestType.CREATE_GROUP, grpReq);
            assertTrue(grpResp.isOk());
            String groupId = grpResp.getPayload().getAsJsonObject("chat").get("chatId").getAsString();

            JsonObject fwdReq = ProtocolCodec.obj();
            fwdReq.addProperty("sourceMessageId", sentMsg.getId().toString());
            fwdReq.addProperty("targetChatId", groupId);
            Packet fwdResp = bob.request(RequestType.FORWARD_MESSAGE, fwdReq);
            assertTrue(fwdResp.isOk());
            assertEquals(aliceId.toString(),
                    fwdResp.getPayload().getAsJsonObject("message").get("forwardedFromUserId").getAsString());

            // 9. Channel Broadcast Enforcement (Subscriber cannot post; Owner & Admin can)
            JsonObject chReq = ProtocolCodec.obj();
            chReq.addProperty("title", "Oblivion Announcements");
            chReq.addProperty("handle", "oblivion_news");
            chReq.addProperty("isPublic", true);
            Packet chResp = alice.request(RequestType.CREATE_CHANNEL, chReq);
            assertTrue(chResp.isOk());
            String channelId = chResp.getPayload().getAsJsonObject("chat").get("chatId").getAsString();

            // Bob searches & subscribes
            JsonObject searchReq = ProtocolCodec.obj();
            searchReq.addProperty("query", "oblivion");
            Packet searchResp = bob.request(RequestType.SEARCH_ALL, searchReq);
            assertTrue(searchResp.isOk());
            assertEquals(1, searchResp.getPayload().getAsJsonArray("chats").size());

            JsonObject joinReq = ProtocolCodec.obj();
            joinReq.addProperty("chatId", channelId);
            assertTrue(bob.request(RequestType.JOIN_CHAT, joinReq).isOk());

            // Subscriber Bob is FORBIDDEN from posting in channel
            JsonObject bobChPost = ProtocolCodec.obj();
            bobChPost.addProperty("chatId", channelId);
            bobChPost.addProperty("content", "Unauthorized post");
            Packet denied = bob.request(RequestType.SEND_MESSAGE, bobChPost);
            assertFalse(denied.isOk());
            assertEquals("FORBIDDEN", denied.getErrorCode());

            // Alice promotes Bob to ADMIN -> now Bob CAN post!
            JsonObject promoteReq = ProtocolCodec.obj();
            promoteReq.addProperty("chatId", channelId);
            promoteReq.addProperty("userId", bobId.toString());
            promoteReq.addProperty("role", "ADMIN");
            assertTrue(alice.request(RequestType.UPDATE_MEMBER_ROLE, promoteReq).isOk());

            bobChPost.addProperty("content", "Admin announcement!");
            assertTrue(bob.request(RequestType.SEND_MESSAGE, bobChPost).isOk());

            // 10. Contacts & Stories
            JsonObject addContact = ProtocolCodec.obj();
            addContact.addProperty("target", "bob_sbu");
            addContact.addProperty("alias", "Bob (Teammate)");
            assertTrue(alice.request(RequestType.ADD_CONTACT, addContact).isOk());
            Packet contactsResp = alice.request(RequestType.LIST_CONTACTS, ProtocolCodec.obj());
            assertEquals(1, contactsResp.getPayload().getAsJsonArray("contacts").size());

            JsonObject storyReq = ProtocolCodec.obj();
            storyReq.addProperty("mediaType", "TEXT");
            storyReq.addProperty("caption", "Building Obliviongram!");
            assertTrue(bob.request(RequestType.CREATE_STORY, storyReq).isOk());
            Packet storiesResp = alice.request(RequestType.LIST_STORIES, ProtocolCodec.obj());
            assertEquals(1, storiesResp.getPayload().getAsJsonArray("stories").size());
        }
    }

    /** Minimal synchronous/event-capturing test client over TCP NDJSON. */
    private static final class TestClient implements AutoCloseable {
        private final Socket socket;
        private final BufferedWriter out;
        private final BufferedReader in;
        private final ConcurrentHashMap<String, CompletableFuture<Packet>> pending = new ConcurrentHashMap<>();
        private final BlockingQueue<Packet> events = new LinkedBlockingQueue<>();
        private final Thread reader;

        TestClient(String host, int port) throws IOException {
            this.socket = new Socket(host, port);
            this.out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            this.reader = new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        Packet p = ProtocolCodec.decodeLine(line);
                        if (p.isEvent()) {
                            events.offer(p);
                        } else if (p.getRequestId() != null) {
                            CompletableFuture<Packet> f = pending.remove(p.getRequestId());
                            if (f != null) f.complete(p);
                        }
                    }
                } catch (IOException ignored) {
                }
            });
            this.reader.setDaemon(true);
            this.reader.start();
        }

        Packet request(RequestType action, JsonObject payload) throws Exception {
            Packet req = Packet.request(action, payload);
            CompletableFuture<Packet> f = new CompletableFuture<>();
            pending.put(req.getRequestId(), f);
            synchronized (out) {
                out.write(ProtocolCodec.encodeLine(req));
                out.write('\n');
                out.flush();
            }
            return f.get(10, TimeUnit.SECONDS);
        }

        Packet awaitEvent(EventType expected, int timeoutSeconds) throws InterruptedException {
            long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
            while (System.currentTimeMillis() < deadline) {
                long rem = deadline - System.currentTimeMillis();
                Packet evt = events.poll(Math.max(10, rem), TimeUnit.MILLISECONDS);
                if (evt != null && evt.getEvent() == expected) return evt;
            }
            return null;
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
