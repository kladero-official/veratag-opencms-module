package com.kladero.veratag.opencms.json;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.SerializableString;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.io.CharacterEscapes;
import com.fasterxml.jackson.core.io.SerializedString;
import com.kladero.veratag.opencms.model.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;

public final class JsonCodec {
    private final JsonFactory factory =
            JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

    public JsonValue parse(byte[] utf8) {
        try (JsonParser parser = factory.createParser(utf8)) {
            if (parser.nextToken() == null) throw invalid();
            JsonValue value = read(parser);
            if (parser.nextToken() != null) throw invalid();
            return value;
        } catch (IOException failure) {
            throw new ModelFailure("invalid_json", 400, "Invalid JSON.", failure);
        }
    }

    private static ModelFailure invalid() {
        return new ModelFailure("invalid_json", 400, "Invalid JSON.");
    }

    private JsonValue read(JsonParser p) throws IOException {
        JsonToken token = p.currentToken();
        if (token == null) throw invalid();
        return switch (token) {
            case START_OBJECT -> {
                var values = new LinkedHashMap<String, JsonValue>();
                while (p.nextToken() != JsonToken.END_OBJECT) {
                    if (p.currentToken() != JsonToken.FIELD_NAME) throw invalid();
                    String key = p.currentName();
                    if (p.nextToken() == null || values.containsKey(key)) throw invalid();
                    values.put(key, read(p));
                }
                yield new JsonObject(values);
            }
            case START_ARRAY -> {
                var values = new ArrayList<JsonValue>();
                while (p.nextToken() != JsonToken.END_ARRAY) {
                    if (p.currentToken() == null) throw invalid();
                    values.add(read(p));
                }
                yield new JsonArray(values);
            }
            case VALUE_STRING -> new JsonString(p.getText());
            case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT -> new JsonNumber(p.getDecimalValue());
            case VALUE_TRUE -> new JsonBoolean(true);
            case VALUE_FALSE -> new JsonBoolean(false);
            case VALUE_NULL -> JsonNull.INSTANCE;
            default -> throw invalid();
        };
    }

    public byte[] encode(JsonValue value) {
        return encode(value, false);
    }

    public String encodeHtmlSafe(JsonValue value) {
        return new String(encode(value, true), StandardCharsets.UTF_8);
    }

    private byte[] encode(JsonValue value, boolean html) {
        var output = new ByteArrayOutputStream();
        try (JsonGenerator g = factory.createGenerator(output)) {
            if (html) g.setCharacterEscapes(new HtmlEscapes());
            write(g, value);
        } catch (IOException failure) {
            throw new ModelFailure("json_encoding", 500, "Unable to encode JSON.", failure);
        }
        return output.toByteArray();
    }

    private void write(JsonGenerator g, JsonValue value) throws IOException {
        switch (value) {
            case JsonObject o -> {
                g.writeStartObject();
                for (var e : o.values().entrySet()) {
                    g.writeFieldName(e.getKey());
                    write(g, e.getValue());
                }
                g.writeEndObject();
            }
            case JsonArray a -> {
                g.writeStartArray();
                for (var e : a.values()) write(g, e);
                g.writeEndArray();
            }
            case JsonString s -> g.writeString(s.value());
            case JsonNumber n -> g.writeNumber(n.value());
            case JsonBoolean b -> g.writeBoolean(b.value());
            case JsonNull n -> g.writeNull();
        }
    }

    private static final class HtmlEscapes extends CharacterEscapes {
        private static final long serialVersionUID = 1L;
        private final int[] escapes = CharacterEscapes.standardAsciiEscapesForJSON();

        private HtmlEscapes() {
            for (char c : new char[] {'<', '>', '&', '\'', '"'}) escapes[c] = ESCAPE_CUSTOM;
        }

        @Override
        public int[] getEscapeCodesForAscii() {
            return escapes.clone();
        }

        @Override
        public SerializableString getEscapeSequence(int ch) {
            return new SerializedString(String.format("\\u%04x", ch));
        }
    }
}
