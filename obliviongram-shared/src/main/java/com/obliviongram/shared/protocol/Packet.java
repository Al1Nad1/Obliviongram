package com.obliviongram.shared.protocol;

import com.google.gson.JsonObject;

import java.util.UUID;

/**
 * Canonical NDJSON wire envelope shared between Obliviongram client and server.
 *
 * <ul>
 *   <li>REQ: kind="REQ", requestId, action, payload</li>
 *   <li>RES: kind="RES", requestId, ok, payload (or errorCode/errorMessage)</li>
 *   <li>EVENT: kind="EVENT", event, payload</li>
 * </ul>
 */
public class Packet {
    public static final String KIND_REQ = "REQ";
    public static final String KIND_RES = "RES";
    public static final String KIND_EVENT = "EVENT";

    private String kind;
    private String requestId;
    private RequestType action;
    private EventType event;
    private boolean ok;
    private String errorCode;
    private String errorMessage;
    private JsonObject payload;
    private long timestamp;

    public Packet() {
    }

    public static Packet request(RequestType action, JsonObject payload) {
        Packet p = new Packet();
        p.kind = KIND_REQ;
        p.requestId = UUID.randomUUID().toString();
        p.action = action;
        p.payload = payload == null ? new JsonObject() : payload;
        p.timestamp = System.currentTimeMillis();
        return p;
    }

    public static Packet ok(String requestId, JsonObject payload) {
        Packet p = new Packet();
        p.kind = KIND_RES;
        p.requestId = requestId;
        p.ok = true;
        p.payload = payload == null ? new JsonObject() : payload;
        p.timestamp = System.currentTimeMillis();
        return p;
    }

    public static Packet error(String requestId, String errorCode, String errorMessage) {
        Packet p = new Packet();
        p.kind = KIND_RES;
        p.requestId = requestId;
        p.ok = false;
        p.errorCode = errorCode;
        p.errorMessage = errorMessage;
        p.payload = new JsonObject();
        p.timestamp = System.currentTimeMillis();
        return p;
    }

    public static Packet event(EventType event, JsonObject payload) {
        Packet p = new Packet();
        p.kind = KIND_EVENT;
        p.event = event;
        p.ok = true;
        p.payload = payload == null ? new JsonObject() : payload;
        p.timestamp = System.currentTimeMillis();
        return p;
    }

    public boolean isRequest() { return KIND_REQ.equals(kind); }
    public boolean isResponse() { return KIND_RES.equals(kind); }
    public boolean isEvent() { return KIND_EVENT.equals(kind); }

    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }

    public RequestType getAction() { return action; }
    public void setAction(RequestType action) { this.action = action; }

    public EventType getEvent() { return event; }
    public void setEvent(EventType event) { this.event = event; }

    public boolean isOk() { return ok; }
    public void setOk(boolean ok) { this.ok = ok; }

    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String errorCode) { this.errorCode = errorCode; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public JsonObject getPayload() { return payload == null ? new JsonObject() : payload; }
    public void setPayload(JsonObject payload) { this.payload = payload; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
}
