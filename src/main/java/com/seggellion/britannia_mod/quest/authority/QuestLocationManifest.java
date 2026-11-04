package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Exact Rails location manifest plus detector-schema-v1 membership evaluation. */
public final class QuestLocationManifest {
    public static final String DOMAIN = "uc-attest/location-manifest/v1";
    public static final int DETECTOR_SCHEMA_VERSION = 1;
    public static final int MAX_ENTRIES = 4_096;

    public static final int MAX_RADIUS = 30_000_000;

    public record Location(String publicId, String dimension, long x, long y, long z, long radius) {
        public Location {
            if (publicId == null || publicId.isBlank()) {
                throw new IllegalArgumentException("invalid location public_id");
            }
            QuestAuthorityLimits.requireString(publicId, QuestAuthorityLimits.MAX_STRING_BYTES,
                    "location public_id");
            QuestAuthorityLimits.requireString(dimension, QuestAuthorityLimits.MAX_STRING_BYTES,
                    "location dimension");
            ResourceLocation.parse(dimension);
            if (radius <= 0L || radius > MAX_RADIUS) {
                throw new IllegalArgumentException("invalid location geometry");
            }
        }
    }

    private final JsonObject exactDocument;
    private final byte[] canonicalBytes;
    private final String digest;
    private final Map<String, Location> locations;

    private QuestLocationManifest(JsonObject exactDocument, List<Location> locations) {
        this.exactDocument = exactDocument.deepCopy();
        this.canonicalBytes = QuestAuthorityJson.canonicalBytes(exactDocument);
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
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        } catch (RuntimeException malformed) {
            throw new IllegalArgumentException("location manifest is not JSON", malformed);
        }
        if (!parsed.isJsonObject()) throw new IllegalArgumentException("location manifest must be an object");
        JsonObject root = parsed.getAsJsonObject();
        requireKeys(root, "canonicalization", "detector_schema_version", "domain", "entries");
        requireString(root, "canonicalization", QuestAuthorityJson.CANONICALIZATION);
        requireString(root, "domain", DOMAIN);
        if (requiredInteger(root, "detector_schema_version") != DETECTOR_SCHEMA_VERSION) {
            throw new IllegalArgumentException("unsupported location detector schema");
        }
        JsonElement entriesValue = root.get("entries");
        if (entriesValue == null || !entriesValue.isJsonArray()) {
            throw new IllegalArgumentException("location entries must be an array");
        }
        JsonArray entries = entriesValue.getAsJsonArray();
        if (entries.size() > MAX_ENTRIES) throw new IllegalArgumentException("too many location entries");
        List<Location> locations = new ArrayList<>();
        String previous = null;
        for (JsonElement element : entries) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("location entry must be an object");
            JsonObject entry = element.getAsJsonObject();
            requireKeys(entry, "dimension", "public_id", "radius", "x", "y", "z");
            String publicId = requiredString(entry, "public_id");
            if (previous != null && previous.compareTo(publicId) >= 0) {
                throw new IllegalArgumentException("location entries must be uniquely sorted by public_id");
            }
            previous = publicId;
            locations.add(new Location(publicId, requiredString(entry, "dimension"), requiredInteger(entry, "x"),
                    requiredInteger(entry, "y"), requiredInteger(entry, "z"), requiredInteger(entry, "radius")));
        }
        return new QuestLocationManifest(root, locations);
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
}
