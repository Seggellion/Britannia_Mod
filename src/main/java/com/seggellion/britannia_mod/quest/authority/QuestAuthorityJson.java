package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

/** Canonical bytes and SHA-256 used by every Quest authority document. */
public final class QuestAuthorityJson {
    public static final String CANONICALIZATION = "uc-attest-json/v1";

    private QuestAuthorityJson() {}

    public static byte[] canonicalBytes(JsonElement value) {
        StringBuilder out = new StringBuilder();
        append(requireValue(value), out);
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static String canonicalString(JsonElement value) {
        return new String(canonicalBytes(value), StandardCharsets.UTF_8);
    }

    public static String sha256(JsonElement value) {
        return sha256(canonicalBytes(value));
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static JsonElement requireValue(JsonElement value) {
        if (value == null) throw new IllegalArgumentException("canonical JSON value is null");
        return value;
    }

    private static void append(JsonElement value, StringBuilder out) {
        if (value instanceof JsonNull) {
            out.append("null");
        } else if (value instanceof JsonObject object) {
            appendObject(object, out);
        } else if (value instanceof JsonArray array) {
            appendArray(array, out);
        } else if (value instanceof JsonPrimitive primitive) {
            appendPrimitive(primitive, out);
        } else {
            throw new IllegalArgumentException("unsupported JSON value: " + value.getClass().getName());
        }
    }

    private static void appendObject(JsonObject object, StringBuilder out) {
        List<String> names = new ArrayList<>(object.keySet());
        names.sort(Comparator.naturalOrder());
        out.append('{');
        boolean comma = false;
        for (String name : names) {
            if (comma) out.append(',');
            appendString(name, out);
            out.append(':');
            append(requireValue(object.get(name)), out);
            comma = true;
        }
        out.append('}');
    }

    private static void appendArray(JsonArray array, StringBuilder out) {
        out.append('[');
        for (int index = 0; index < array.size(); index++) {
            if (index > 0) out.append(',');
            append(requireValue(array.get(index)), out);
        }
        out.append(']');
    }

    private static void appendPrimitive(JsonPrimitive primitive, StringBuilder out) {
        if (primitive.isString()) {
            appendString(primitive.getAsString(), out);
            return;
        }
        if (primitive.isBoolean()) {
            out.append(primitive.getAsBoolean() ? "true" : "false");
            return;
        }
        if (!primitive.isNumber()) throw new IllegalArgumentException("unsupported JSON primitive");
        BigDecimal number;
        try {
            number = new BigDecimal(primitive.getAsString());
        } catch (NumberFormatException malformed) {
            throw new IllegalArgumentException("non-finite or malformed JSON number", malformed);
        }
        if (number.signum() == 0) {
            out.append('0');
            return;
        }
        out.append(number.stripTrailingZeros().toPlainString());
    }

    private static void appendString(String value, StringBuilder out) {
        out.append('"');
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            offset += Character.charCount(codePoint);
            switch (codePoint) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (codePoint < 0x20) {
                        out.append("\\u").append("0000", 0, 4 - Integer.toHexString(codePoint).length())
                                .append(Integer.toHexString(codePoint));
                    } else if (Character.isSurrogate((char) codePoint)) {
                        throw new IllegalArgumentException("unpaired surrogate in JSON string");
                    } else {
                        out.appendCodePoint(codePoint);
                    }
                }
            }
        }
        out.append('"');
    }
}
