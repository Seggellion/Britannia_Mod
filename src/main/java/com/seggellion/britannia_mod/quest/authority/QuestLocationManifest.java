package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Exact Rails location manifest plus detector-schema-v1 membership evaluation. */
public final class QuestLocationManifest {
    public static final String DOMAIN = "uc-attest/location-manifest/v1";
    public static final int DETECTOR_SCHEMA_VERSION = 1;
    public static final int MAX_ENTRIES = 4_096;

    public static final int MAX_RADIUS = 30_000_000;
    private static final Pattern DIGEST = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern UUID_TEXT = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    public record Location(String publicId, long revision, String definitionDigest, String key,
                           String dimension, long x, long y, long z, long radius) {
        public Location {
            if (publicId == null || !UUID_TEXT.matcher(publicId).matches()
                    || !UUID.fromString(publicId).toString().equals(publicId)) {
                throw new IllegalArgumentException("invalid location public_id");
            }
            QuestAuthorityLimits.requireString(publicId, QuestAuthorityLimits.MAX_STRING_BYTES,
                    "location public_id");
            if (revision <= 0L) throw new IllegalArgumentException("invalid location revision");
            if (definitionDigest == null || !DIGEST.matcher(definitionDigest).matches()) {
                throw new IllegalArgumentException("invalid location digest");
            }
            if (key == null || key.isBlank()) throw new IllegalArgumentException("invalid location key");
            QuestAuthorityLimits.requireString(key, QuestAuthorityLimits.MAX_STRING_BYTES, "location key");
            QuestAuthorityLimits.requireString(dimension, QuestAuthorityLimits.MAX_STRING_BYTES,
                    "location dimension");
            if (dimension == null || dimension.indexOf(':') <= 0
                    || !ResourceLocation.parse(dimension).toString().equals(dimension)) {
                throw new IllegalArgumentException("invalid location dimension");
            }
            if (radius <= 0L || radius > MAX_RADIUS) {
                throw new IllegalArgumentException("invalid location geometry");
            }
        }
    }

    private final JsonObject exactDocument;
    private final byte[] canonicalBytes;
    private final String digest;
    private final Map<String, Location> locations;

    private QuestLocationManifest(JsonObject exactDocument, byte[] canonicalBytes, List<Location> locations) {
        this.exactDocument = exactDocument.deepCopy();
        this.canonicalBytes = canonicalBytes.clone();
        this.digest = QuestAuthorityJson.digest(DOMAIN, canonicalBytes);
        Map<String, Location> indexed = new HashMap<>();
        for (Location location : locations) {
            if (indexed.put(location.publicId(), location) != null) {
                throw new IllegalArgumentException("duplicate location public_id: " + location.publicId());
            }
        }
        this.locations = Map.copyOf(indexed);
    }

    public static QuestLocationManifest parse(byte[] bytes) {
        if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("location manifest is empty");
        JsonObject root;
        try {
            root = QuestAuthorityJson.parseObject(bytes);
        } catch (RuntimeException malformed) {
            throw new IllegalArgumentException("location manifest is not JSON", malformed);
        }
        byte[] canonicalBytes = QuestAuthorityJson.canonicalBytes(root);
        if (!Arrays.equals(bytes, canonicalBytes)) {
            throw new IllegalArgumentException("location manifest bytes are not canonical");
        }
        requireKeys(root, "definitions", "detector_schema_version", "schema");
        requireString(root, "schema", DOMAIN);
        if (requiredInteger(root, "detector_schema_version") != DETECTOR_SCHEMA_VERSION) {
            throw new IllegalArgumentException("unsupported location detector schema");
        }
        JsonElement definitionsValue = root.get("definitions");
        if (definitionsValue == null || !definitionsValue.isJsonArray()) {
            throw new IllegalArgumentException("location definitions must be an array");
        }
        JsonArray definitions = definitionsValue.getAsJsonArray();
        if (definitions.size() == 0 || definitions.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("invalid location definition count");
        }
        List<Location> locations = new ArrayList<>();
        String previous = null;
        for (JsonElement element : definitions) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("location definition must be an object");
            JsonObject definition = element.getAsJsonObject();
            requireKeys(definition, "digest", "entry", "public_id", "revision");
            String publicId = requiredString(definition, "public_id");
            if (previous != null && previous.compareTo(publicId) >= 0) {
                throw new IllegalArgumentException("location definitions must be uniquely sorted by public_id");
            }
            previous = publicId;
            JsonElement entryValue = definition.get("entry");
            if (entryValue == null || !entryValue.isJsonObject()) {
                throw new IllegalArgumentException("location entry must be an object");
            }
            JsonObject entry = entryValue.getAsJsonObject();
            requireKeys(entry, "center", "dimension_key", "key", "radius");
            JsonElement centerValue = entry.get("center");
            if (centerValue == null || !centerValue.isJsonObject()) {
                throw new IllegalArgumentException("location center must be an object");
            }
            JsonObject center = centerValue.getAsJsonObject();
            requireKeys(center, "x", "y", "z");
            locations.add(new Location(publicId, requiredPositiveInteger(definition, "revision"),
                    requiredString(definition, "digest"), requiredString(entry, "key"),
                    requiredString(entry, "dimension_key"), requiredInteger(center, "x"),
                    requiredInteger(center, "y"), requiredInteger(center, "z"),
                    requiredInteger(entry, "radius")));
        }
        return new QuestLocationManifest(root, canonicalBytes, locations);
    }

    /** Schema v1: same dimension, horizontal X/Z distance, inclusive radius. Y is deliberately ignored. */
    public boolean contains(String publicId, ResourceKey<Level> dimension, Vec3 position) {
        Objects.requireNonNull(dimension, "dimension");
        Objects.requireNonNull(position, "position");
        Location location = locations.get(publicId);
        if (location == null || !location.dimension().equals(dimension.location().toString())) return false;
        double dx = position.x - location.x();
        double dz = position.z - location.z();
        return dx * dx + dz * dz <= location.radius() * location.radius();
    }

    public List<Location> locations() {
        return locations.values().stream().sorted(Comparator.comparing(Location::publicId)).toList();
    }
    public JsonObject exactDocument() { return exactDocument.deepCopy(); }
    public byte[] canonicalBytes() { return canonicalBytes.clone(); }
    public String digest() { return digest; }

    private static void requireKeys(JsonObject object, String... expected) {
        List<String> actual = object.keySet().stream().sorted().toList();
        List<String> wanted = java.util.Arrays.stream(expected).sorted().toList();
        if (!actual.equals(wanted)) throw new IllegalArgumentException("location manifest has an unknown or missing field");
    }

    private static void requireString(JsonObject object, String name, String expected) {
        if (!expected.equals(requiredString(object, name))) throw new IllegalArgumentException("invalid " + name);
    }

    private static String requiredString(JsonObject object, String name) {
        JsonElement value = object.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank()) throw new IllegalArgumentException("invalid " + name);
        return value.getAsString();
    }

    private static long requiredInteger(JsonObject object, String name) {
        JsonElement value = object.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("invalid " + name);
        }
        String token = value.getAsString();
        if (!token.matches("-?(0|[1-9][0-9]*)") || token.equals("-0")) {
            throw new IllegalArgumentException("invalid " + name);
        }
        try {
            long number = Long.parseLong(token);
            if (number < -QuestAuthorityJson.MAX_INTEGER || number > QuestAuthorityJson.MAX_INTEGER) {
                throw new IllegalArgumentException("invalid " + name);
            }
            return number;
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("invalid " + name, invalid);
        }
    }

    private static long requiredPositiveInteger(JsonObject object, String name) {
        long value = requiredInteger(object, name);
        if (value <= 0L) throw new IllegalArgumentException("invalid " + name);
        return value;
    }
}
