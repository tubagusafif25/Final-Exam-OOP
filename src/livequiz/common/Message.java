package livequiz.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One protocol message: a type plus named fields. On the wire it is a single
 * line of JSON whose {@code "t"} field names the type, for example
 * {@code {"t":"ANSWER","index":2,"choice":1}}.
 */
public final class Message {

    private static final String TYPE_FIELD = "t";

    private final MessageType type;
    private final Map<String, Object> fields;

    private Message(MessageType type, Map<String, Object> fields) {
        this.type = type;
        this.fields = fields;
    }

    public static Message of(MessageType type) {
        return new Message(type, new LinkedHashMap<>());
    }

    /** Builder-style setter: {@code Message.of(JOIN).with("pin", "4821").with("name", "ana")}. */
    public Message with(String key, Object value) {
        if (TYPE_FIELD.equals(key)) {
            throw new IllegalArgumentException("'t' is reserved for the message type");
        }
        fields.put(key, value);
        return this;
    }

    public MessageType type() {
        return type;
    }

    public boolean has(String key) {
        return fields.get(key) != null;
    }

    public Map<String, Object> fields() {
        return Collections.unmodifiableMap(fields);
    }

    // ------------------------------------------------------------ typed getters

    public String getString(String key) {
        Object value = fields.get(key);
        return value == null ? null : value.toString();
    }

    public String getString(String key, String fallback) {
        String value = getString(key);
        return value == null ? fallback : value;
    }

    public long getLong(String key, long fallback) {
        Object value = fields.get(key);
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    public int getInt(String key, int fallback) {
        long value = getLong(key, fallback);
        if (value > Integer.MAX_VALUE || value < Integer.MIN_VALUE) {
            return fallback;
        }
        return (int) value;
    }

    public boolean getBool(String key, boolean fallback) {
        Object value = fields.get(key);
        return value instanceof Boolean b ? b : fallback;
    }

    @SuppressWarnings("unchecked")
    public List<Object> getList(String key) {
        Object value = fields.get(key);
        return value instanceof List ? (List<Object>) value : new ArrayList<>();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getMap(String key) {
        Object value = fields.get(key);
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<>();
    }

    /** Returns the list field as a list of JSON objects, skipping anything that is not an object. */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> getObjects(String key) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : getList(key)) {
            if (item instanceof Map) {
                result.add((Map<String, Object>) item);
            }
        }
        return result;
    }

    // --------------------------------------------------------------- wire format

    public String toLine() {
        Map<String, Object> wire = new LinkedHashMap<>();
        wire.put(TYPE_FIELD, type.name());
        wire.putAll(fields);
        return Json.write(wire);
    }

    /** Parses one line from the network. Throws {@link ProtocolException} if it is not a valid message. */
    public static Message parse(String line) {
        if (line == null || line.isBlank()) {
            throw new ProtocolException("Empty message");
        }
        if (line.length() > Protocol.MAX_LINE_LENGTH) {
            throw new ProtocolException("Message too long");
        }
        Map<String, Object> wire = Json.parseObject(line);
        Object typeName = wire.remove(TYPE_FIELD);
        if (!(typeName instanceof String name)) {
            throw new ProtocolException("Message has no type");
        }
        MessageType type;
        try {
            type = MessageType.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("Unknown message type '" + name + "'");
        }
        return new Message(type, new LinkedHashMap<>(wire));
    }

    @Override
    public String toString() {
        return toLine();
    }
}
