package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.server.health.ServerBuildIdentity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Loader, build, and effective mod/datapack identity bound to each authority attestation. */
public record QuestAuthorityFingerprint(JsonObject document, String digest) {
    public static final String DOMAIN = "uc-attest/fingerprint/v1";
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
        String loaderVersion = FMLLoader.versionInfo().neoForgeVersion();
        String minecraftVersion = FMLLoader.versionInfo().mcVersion();

        JsonObject root = new JsonObject();
        root.addProperty("canonicalization", QuestAuthorityJson.CANONICALIZATION);
        root.addProperty("domain", DOMAIN);
        root.addProperty("build", build);
        JsonObject loader = new JsonObject();
        loader.addProperty("family", LOADER_FAMILY);
        loader.addProperty("version", loaderVersion);
        root.add("loader", loader);
        root.addProperty("minecraft_version", minecraftVersion);

        JsonArray mods = new JsonArray();
        ModList.get().getMods().stream()
                .sorted(Comparator.comparing(info -> info.getModId()))
                .forEach(info -> {
                    JsonObject mod = new JsonObject();
                    mod.addProperty("id", info.getModId());
                    mod.addProperty("version", info.getVersion().toString());
                    if (info.getModId().equals("minecraft") || info.getModId().equals("neoforge")) {
                        mod.add("file_sha256", JsonNull.INSTANCE);
                    } else {
                        mod.addProperty("file_sha256", hashPath(info.getOwningFile().getFile().getFilePath()));
                    }
                    mods.add(mod);
                });
        root.add("mods", mods);

        JsonArray packs = new JsonArray();
        // Pack order is behavior: a later pack can override an earlier recipe with the same id.
        // Preserve PackRepository's effective order instead of sorting it away.
        List<Pack> selected = List.copyOf(server.getPackRepository().getSelectedPacks());
        selected.forEach(selectedPack -> {
            JsonObject pack = new JsonObject();
            pack.addProperty("id", selectedPack.getId());
            String metadataDigest = packMetadataSha256(selectedPack);
            if (metadataDigest == null) pack.add("metadata_sha256", JsonNull.INSTANCE);
            else pack.addProperty("metadata_sha256", metadataDigest);
            packs.add(pack);
        });
        root.add("packs", packs);
        return new QuestAuthorityFingerprint(root, QuestAuthorityJson.sha256(root));
    }

    private static String hashPath(Path path) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (Files.isRegularFile(path)) {
                update(digest, path);
            } else if (Files.isDirectory(path)) {
                List<Path> files;
                try (var walked = Files.walk(path)) {
                    files = walked.filter(Files::isRegularFile)
                            .sorted(Comparator.comparing(file -> path.relativize(file).toString().replace('\\', '/')))
                            .toList();
                }
                for (Path file : files) {
                    digest.update(path.relativize(file).toString().replace('\\', '/')
                            .getBytes(StandardCharsets.UTF_8));
                    digest.update((byte) 0);
                    update(digest, file);
                }
            } else {
                throw new IllegalStateException("mod_file_unavailable");
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException failure) {
            throw new IllegalStateException("mod_file_unreadable", failure);
        }
    }

    private static void update(MessageDigest digest, Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[16 * 1024];
            for (int read; (read = input.read(buffer)) >= 0;) {
                if (read > 0) digest.update(buffer, 0, read);
            }
        }
    }

    private static String packMetadataSha256(Pack pack) {
        try (PackResources resources = pack.open()) {
            var metadata = resources.getRootResource(PackResources.PACK_META);
            if (metadata == null) return null;
            try (InputStream input = metadata.get()) {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] buffer = new byte[8 * 1024];
                for (int read; (read = input.read(buffer)) >= 0;) {
                    if (read > 0) digest.update(buffer, 0, read);
                }
                return HexFormat.of().formatHex(digest.digest());
            }
        } catch (IOException | NoSuchAlgorithmException unavailable) {
            return null;
        }
    }
}
