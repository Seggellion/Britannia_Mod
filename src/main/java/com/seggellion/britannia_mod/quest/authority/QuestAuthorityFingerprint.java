package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.server.health.ServerBuildIdentity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Loader, build, mod files, and effective selected datapack bytes bound to an attestation. */
public record QuestAuthorityFingerprint(JsonObject document, String digest) {
    public static final String DOMAIN = "uc-attest/fingerprint/v1";
    public static final String DATAPACK_FILES_DOMAIN = "uc-attest/datapack-files/v1";
    public static final String LOADER_FAMILY = "neoforge";

    public QuestAuthorityFingerprint {
        document = Objects.requireNonNull(document).deepCopy();
        if (digest == null || !digest.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("invalid fingerprint digest");
        }
    }

    @Override public JsonObject document() { return document.deepCopy(); }

    public static QuestAuthorityFingerprint capture(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        String build = ServerBuildIdentity.fromClasspath()
                .orElseThrow(() -> new IllegalStateException("build_identity_unavailable"));
        QuestAuthorityLimits.requireString(build, QuestAuthorityLimits.MAX_STRING_BYTES, "build");

        JsonObject root = new JsonObject();
        root.addProperty("schema", DOMAIN);
        JsonObject loader = new JsonObject();
        loader.addProperty("family", bounded(LOADER_FAMILY, "loader family"));
        loader.addProperty("version", bounded(FMLLoader.versionInfo().neoForgeVersion(), "loader version"));
        root.add("loader", loader);
        root.addProperty("minecraft_version", bounded(FMLLoader.versionInfo().mcVersion(), "minecraft version"));

        var modInfos = ModList.get().getMods().stream()
                .sorted(Comparator.comparing(info -> info.getModId())).toList();
        if (modInfos.size() > QuestAuthorityLimits.MAX_MODS) {
            throw new IllegalStateException("mod count limit exceeded");
        }
        var ucInfo = modInfos.stream().filter(info -> info.getModId().equals(BritanniaMod.MODID)).findFirst()
                .orElseThrow(() -> new IllegalStateException("uc_mod_unavailable"));
        JsonObject ucMod = new JsonObject();
        ucMod.addProperty("mod_id", bounded(BritanniaMod.MODID, "uc mod id"));
        ucMod.addProperty("version", bounded(ucInfo.getVersion().toString(), "uc mod version"));
        ucMod.addProperty("build", build);
        ucMod.addProperty("file_sha256", hashModPath(ucInfo.getOwningFile().getFile().getFilePath()));
        root.add("uc_mod", ucMod);

        JsonArray mods = new JsonArray();
        modInfos.forEach(info -> {
            JsonObject mod = new JsonObject();
            mod.addProperty("mod_id", bounded(info.getModId(), "mod id"));
            mod.addProperty("version", bounded(info.getVersion().toString(), "mod version"));
            if (info.getModId().equals("minecraft") || info.getModId().equals("neoforge")) {
                mod.add("file_sha256", JsonNull.INSTANCE);
            } else {
                mod.addProperty("file_sha256", hashModPath(info.getOwningFile().getFile().getFilePath()));
            }
            mods.add(mod);
        });
        root.add("mods", mods);

        JsonArray datapacks = new JsonArray();
        List<Pack> selectedPacks = List.copyOf(server.getPackRepository().getSelectedPacks());
        if (selectedPacks.size() > QuestAuthorityLimits.MAX_SELECTED_PACKS) {
            throw new IllegalStateException("selected pack count limit exceeded");
        }
        for (Pack selectedPack : selectedPacks) {
            datapacks.add(hashPack(selectedPack));
        }
        root.add("datapacks", datapacks);
        return new QuestAuthorityFingerprint(root, QuestAuthorityJson.digest(DOMAIN, root));
    }

    static JsonObject datapackFilesDocument(Map<String, String> fileDigests) {
        if (fileDigests.size() > QuestAuthorityLimits.MAX_FILES_PER_PACK) {
            throw new IllegalStateException("datapack file count limit exceeded");
        }
        JsonArray files = new JsonArray();
        fileDigests.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            JsonArray row = new JsonArray();
            row.add(QuestAuthorityLimits.requireString(entry.getKey(), QuestAuthorityLimits.MAX_DATA_PATH_BYTES,
                    "datapack path"));
            row.add(entry.getValue());
            files.add(row);
        });
        JsonObject document = new JsonObject();
        document.add("files", files);
        return document;
    }

    private static JsonObject hashPack(Pack pack) {
        try (PackResources resources = pack.open()) {
            TreeMap<String, String> files = new TreeMap<>();
            List<String> namespaces = resources.getNamespaces(PackType.SERVER_DATA).stream().sorted().toList();
            for (String namespace : namespaces) {
                resources.listResources(PackType.SERVER_DATA, namespace, "", (location, source) ->
                        addPackFile(files, location, source));
            }
            JsonObject entry = new JsonObject();
            entry.addProperty("id", bounded(pack.getId(), "pack id"));
            IoSupplier<InputStream> metadata = resources.getRootResource(PackResources.PACK_META);
            if (metadata == null) entry.add("metadata_sha256", JsonNull.INSTANCE);
            else try (InputStream input = metadata.get()) {
                entry.addProperty("metadata_sha256", rawSha256(input));
            }
            entry.addProperty("file_count", files.size());
            entry.addProperty("files_sha256", QuestAuthorityJson.digest(DATAPACK_FILES_DOMAIN,
                    datapackFilesDocument(files)));
            return entry;
        } catch (IllegalStateException failure) {
            if (String.valueOf(failure.getMessage()).contains("limit exceeded")) throw failure;
            throw new IllegalStateException("datapack_unenumerable", failure);
        } catch (RuntimeException | IOException failure) {
            throw new IllegalStateException("datapack_unenumerable", failure);
        }
    }

    private static void addPackFile(Map<String, String> files, ResourceLocation location,
                                    IoSupplier<InputStream> source) {
        String path = "data/" + location.getNamespace() + "/" + location.getPath();
        QuestAuthorityLimits.requireString(path, QuestAuthorityLimits.MAX_DATA_PATH_BYTES, "datapack path");
        if (files.containsKey(path)) throw new IllegalStateException("duplicate datapack path: " + path);
        if (files.size() >= QuestAuthorityLimits.MAX_FILES_PER_PACK) {
            throw new IllegalStateException("datapack file count limit exceeded");
        }
        try (InputStream input = source.get()) {
            files.put(path, rawSha256(input));
        } catch (IOException failure) {
            throw new IllegalStateException("unreadable datapack path: " + path, failure);
        }
    }

    private static String hashModPath(Path path) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (Files.isRegularFile(path)) {
                update(digest, path);
            } else if (Files.isDirectory(path)) {
                // Development and GameTest load exploded mod roots. Production loads a regular JAR.
                List<Path> files;
                try (var walked = Files.walk(path)) {
                    files = walked.filter(Files::isRegularFile)
                            .sorted(Comparator.comparing(file -> path.relativize(file).toString().replace('\\', '/')))
                            .toList();
                }
                for (Path file : files) {
                    digest.update(path.relativize(file).toString().replace('\\', '/')
                            .getBytes(StandardCharsets.US_ASCII));
                    digest.update((byte) 0);
                    update(digest, file);
                }
            } else {
                throw new IllegalStateException("mod_file_unhashable");
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException failure) {
            throw new IllegalStateException("mod_file_unhashable", failure);
        }
    }

    private static void update(MessageDigest digest, Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[16 * 1024];
            for (int read; (read = input.read(buffer)) >= 0;) if (read > 0) digest.update(buffer, 0, read);
        }
    }

    private static String rawSha256(InputStream input) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[16 * 1024];
            for (int read; (read = input.read(buffer)) >= 0;) if (read > 0) digest.update(buffer, 0, read);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static String bounded(String value, String kind) {
        return QuestAuthorityLimits.requireString(value, QuestAuthorityLimits.MAX_STRING_BYTES, kind);
    }
}
