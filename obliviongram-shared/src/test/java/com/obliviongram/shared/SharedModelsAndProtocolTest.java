package com.obliviongram.shared;

import com.google.gson.JsonObject;
import com.obliviongram.shared.model.*;
import com.obliviongram.shared.protocol.EventType;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import com.obliviongram.shared.protocol.RequestType;
import com.obliviongram.shared.util.PasswordValidator;
import com.obliviongram.shared.util.UsernameValidator;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SharedModelsAndProtocolTest {

    @Test
    void chatPolymorphismEnforcesPermissionsCorrectly() {
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();

        Chat pv = new PrivateChat(UUID.randomUUID(), ownerId, memberId, Instant.now());
        Chat group = new GroupChat(UUID.randomUUID(), "SBU AP", "sbu_ap", "Class group", null, ownerId, true, Instant.now());
        Chat channel = new Channel(UUID.randomUUID(), "Tech News", "technews", "Daily updates", null, ownerId, true, Instant.now());

        // Polymorphic dispatch through base Chat reference
        List<Chat> allChats = List.of(pv, group, channel);
        assertEquals(List.of(ChatType.PRIVATE, ChatType.GROUP, ChatType.CHANNEL),
                allChats.stream().map(Chat::getChatType).toList());

        // PrivateChat: only participants can post; nobody manages members
        assertTrue(pv.canUserPost(ownerId, MemberRole.MEMBER));
        assertTrue(pv.canUserPost(memberId, MemberRole.MEMBER));
        assertFalse(pv.canUserPost(strangerId, MemberRole.MEMBER));
        assertFalse(pv.canManageMembers(MemberRole.OWNER));

        // GroupChat: any member can post; owner/admin/mod manage members
        assertTrue(group.canUserPost(memberId, MemberRole.MEMBER));
        assertFalse(group.canUserPost(strangerId, null));
        assertTrue(group.canManageMembers(MemberRole.ADMIN));
        assertFalse(group.canManageMembers(MemberRole.MEMBER));

        // Channel: only owner & admin can post; subscribers are read-only
        assertTrue(channel.canUserPost(ownerId, MemberRole.OWNER));
        assertTrue(channel.canUserPost(memberId, MemberRole.ADMIN));
        assertFalse(channel.canUserPost(memberId, MemberRole.SUBSCRIBER));
    }

    @Test
    void equalsHashCodeAndToStringWorkProperly() {
        UUID sharedId = UUID.randomUUID();
        User u1 = new User(sharedId, "ali_nadi", "Ali", "CS Student", null, UserStatus.ONLINE, Instant.now(), false, Instant.now());
        User u2 = new User(sharedId, "ali_nadi", "Ali Updated", "New bio", null, UserStatus.OFFLINE, Instant.now(), false, Instant.now());
        assertEquals(u1, u2);
        assertEquals(u1.hashCode(), u2.hashCode());
        assertTrue(u1.toString().contains("@ali_nadi"));

        Message m1 = new Message(sharedId, UUID.randomUUID(), sharedId, MessageType.IMAGE, "sunset", Instant.now());
        Message m2 = new Message(sharedId, UUID.randomUUID(), sharedId, MessageType.TEXT, "other", Instant.now());
        assertEquals(m1, m2);
        assertEquals("[Photo] sunset", m1.getPreviewText());
    }

    @Test
    void passwordAndUsernameValidatorsUseRegexCorrectly() {
        assertTrue(PasswordValidator.isStrong("Oblivion#2025"));
        assertFalse(PasswordValidator.isStrong("weakpass"));
        assertFalse(PasswordValidator.isStrong("NoSymbol123"));
        assertFalse(PasswordValidator.isStrong("Short1!"));

        assertTrue(UsernameValidator.isValid("Ali_Nadi99"));
        assertEquals("ali_nadi99", UsernameValidator.normalize("  Ali_Nadi99 "));
        assertFalse(UsernameValidator.isValid("ab"));
        assertFalse(UsernameValidator.isValid("9invalid"));
        assertFalse(UsernameValidator.isValid("bad user!"));
    }

    @Test
    void protocolCodecRoundTripsPacketsAndInstants() {
        JsonObject payload = ProtocolCodec.obj();
        payload.addProperty("username", "ali_nadi");
        Packet req = Packet.request(RequestType.LOGIN, payload);

        String line = ProtocolCodec.encodeLine(req);
        assertFalse(line.contains("\n"));

        Packet decoded = ProtocolCodec.decodeLine(line);
        assertTrue(decoded.isRequest());
        assertEquals(req.getRequestId(), decoded.getRequestId());
        assertEquals(RequestType.LOGIN, decoded.getAction());
        assertEquals("ali_nadi", ProtocolCodec.getString(decoded.getPayload(), "username"));

        Packet evt = Packet.event(EventType.MESSAGE_NEW, payload);
        Packet decodedEvt = ProtocolCodec.decodeLine(ProtocolCodec.encodeLine(evt));
        assertTrue(decodedEvt.isEvent());
        assertEquals(EventType.MESSAGE_NEW, decodedEvt.getEvent());
    }
}
