package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/** The approved {@code uc-attest-json/v1} canonical profile and domain-separated SHA-256. */
public final class QuestAuthorityJson {
    public static final String CANONICALIZATION = "uc-attest-json/v1";
    public static final long MAX_INTEGER = (1L << 53) - 1L;
    public static final int MAX_DEPTH = 32;
    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9_]{0,63}");
    private static final Pattern INTEGER = Pattern.compile("-?(0|[1-9][0-9]*)");

    private QuestAuthorityJson() {}

    /** Encodes only a top-level object, as required by the approved profile. */
    public static byte[] canonicalBytes(JsonElement value) {
        if (value == null || !value.isJsonObject()) {
            throw new IllegalArgumentException("top_level_not_object");
        }
        StringBuilder out = new StringBuilder();
        append(value, 1, out);
        return out.toString().getBytes(StandardCharsets.US_ASCII);
    }

    public static String canonicalString(JsonElement value) {
        return new String(canonicalBytes(value), StandardCharsets.US_ASCII);
    }

    /** Parses a canonical-profile document so callers can validate and re-serialize received bytes. */
    public static JsonObject parseObject(byte[] bytes) {
        if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("document_is_empty");
        try {
            JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.US_ASCII));
            if (!parsed.isJsonObject()) throw new IllegalArgumentException("top_level_not_object");
            // Re-encoding also applies the profile's key, string, integer and depth validation.
            canonicalBytes(parsed);
            return parsed.getAsJsonObject();
        } catch (IllegalArgumentException invalid) {
            throw invalid;
        } catch (RuntimeException malformed) {
            throw new IllegalArgumentException("invalid_json", malformed);
        }
    }

    public static String digest(String domain, JsonElement value) {
        return digest(domain, canonicalBytes(value));
    }

    public static String digest(String domain, byte[] canonicalBytes) {
        if (domain == null || domain.isEmpty() || !isPrintableAscii(domain)) {
            throw new IllegalArgumentException("invalid_digest_domain");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(domain.getBytes(StandardCharsets.US_ASCII));
            digest.update((byte) 0);
            digest.update(canonicalBytes);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    /** Raw SHA-256 is used only for opaque file and transport bytes, never canonical documents. */
    public static String rawSha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static void append(JsonElement value, int depth, StringBuilder out) {
        if (value == null || value instanceof JsonNull) {
            out.append("null");
        } else if (value instanceof JsonObject object) {
            if (depth > MAX_DEPTH) throw new IllegalArgumentException("nesting_too_deep");
            appendObject(object, depth, out);
        } else if (value instanceof JsonArray array) {
            if (depth > MAX_DEPTH) throw new IllegalArgumentException("nesting_too_deep");
            appendArray(array, depth, out);
        } else if (value instanceof JsonPrimitive primitive) {
            appendPrimitive(primitive, out);
        } else {
            throw new IllegalArgumentException("unsupported_value");
        }
    }

    private static void appendObject(JsonObject object, int depth, StringBuilder out) {
        List<String> names = new ArrayList<>(object.keySet());
        names.sort(Comparator.naturalOrder());
        out.append('{');
        boolean comma = false;
        for (String name : names) {
            if (!KEY.matcher(name).matches()) throw new IllegalArgumentException("invalid_key");
            if (comma) out.append(',');
            appendString(name, out);
            out.append(':');
            append(object.get(name), depth + 1, out);
            comma = true;
        }
        out.append('}');
    }

    private static void appendArray(JsonArray array, int depth, StringBuilder out) {
        out.append('[');
        for (int index = 0; index < array.size(); index++) {
            if (index > 0) out.append(',');
            append(array.get(index), depth + 1, out);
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
        if (!primitive.isNumber()) throw new IllegalArgumentException("unsupported_value");
        String token = primitive.getAsString();
        if (!INTEGER.matcher(token).matches() || token.equals("-0")) {
            throw new IllegalArgumentException("non_integer_number");
        }
        BigInteger integer = new BigInteger(token);
        if (integer.abs().compareTo(BigInteger.valueOf(MAX_INTEGER)) > 0) {
            throw new IllegalArgumentException("integer_out_of_range");
        }
        out.append(token);
    }

    private static void appendString(String value, StringBuilder out) {
        if (!isPrintableAscii(value)) throw new IllegalArgumentException("string_not_printable_ascii");
        out.append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character == '"' || character == '\\') out.append('\\');
            out.append(character);
        }
        out.append('"');
    }

    private static boolean isPrintableAscii(String value) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character < 0x20 || character > 0x7e) return false;
        }
        return true;
    }
}
