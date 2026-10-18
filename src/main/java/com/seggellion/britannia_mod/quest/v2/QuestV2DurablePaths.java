package com.seggellion.britannia_mod.quest.v2;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Objects;

/** Positively distinguishes an absent v2 store from an unreadable or obstructed one. */
final class QuestV2DurablePaths {
    interface Operations {
        BasicFileAttributes readAttributes(Path path) throws IOException;
        List<String> readAllLines(Path path, Charset charset) throws IOException;
        byte[] readAllBytes(Path path) throws IOException;
    }

    private static final Operations REAL = new Operations() {
        @Override public BasicFileAttributes readAttributes(Path path) throws IOException {
            return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        }
        @Override public List<String> readAllLines(Path path, Charset charset) throws IOException {
            return Files.readAllLines(path, charset);
        }
        @Override public byte[] readAllBytes(Path path) throws IOException {
            return Files.readAllBytes(path);
        }
    };

    private QuestV2DurablePaths() {}

    static Operations realOperations() {
        return REAL;
    }

    /** Returns true only when the expected regular store file was positively observed. */
    static boolean prepare(Path directory, Path file, boolean createDirectories,
                           Operations operations) throws IOException {
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(operations, "operations");
        Path root = directory.getParent();
        if (root == null) throw new IOException("v2 store directory has no durable root: " + directory);

        boolean rootPresent = expectedDirectory(root, operations);
        if (!rootPresent) {
            if (!createDirectories) return false;
            createDirectories(directory);
            return expectedRegularFile(file, operations);
        }

        boolean directoryPresent = expectedDirectory(directory, operations);
        if (!directoryPresent) {
            if (!createDirectories) return false;
            createDirectories(directory);
        }
        return expectedRegularFile(file, operations);
    }

    static List<String> readAllLines(Path file, Charset charset, Operations operations) throws IOException {
        try {
            return Objects.requireNonNull(operations.readAllLines(file, charset),
                    "filesystem returned null lines");
        } catch (RuntimeException failure) {
            throw new IOException("unable to read v2 store file " + file, failure);
        }
    }

    static byte[] readAllBytes(Path file, Operations operations) throws IOException {
        try {
            return Objects.requireNonNull(operations.readAllBytes(file),
                    "filesystem returned null bytes");
        } catch (RuntimeException failure) {
            throw new IOException("unable to read v2 store file " + file, failure);
        }
    }

    private static boolean expectedDirectory(Path path, Operations operations) throws IOException {
        BasicFileAttributes attributes = attributes(path, operations);
        if (attributes == null) return false;
        if (!attributes.isDirectory()) {
            throw new IOException("v2 durable path is not a directory: " + path);
        }
        return true;
    }

    private static boolean expectedRegularFile(Path path, Operations operations) throws IOException {
        BasicFileAttributes attributes = attributes(path, operations);
        if (attributes == null) return false;
        if (!attributes.isRegularFile()) {
            throw new IOException("v2 store path is not a regular file: " + path);
        }
        return true;
    }

    /** Null means positively absent. An operation returning null is indeterminate and fails closed. */
    private static BasicFileAttributes attributes(Path path, Operations operations) throws IOException {
        try {
            BasicFileAttributes attributes = operations.readAttributes(path);
            if (attributes == null) throw new IOException("v2 durable path state is indeterminate: " + path);
            return attributes;
        } catch (NoSuchFileException missing) {
            if (missing.getFile() != null && Path.of(missing.getFile()).equals(path)) return null;
            throw missing;
        } catch (RuntimeException failure) {
            throw new IOException("unable to inspect v2 durable path " + path, failure);
        }
    }

    private static void createDirectories(Path directory) throws IOException {
        try {
            Files.createDirectories(directory);
        } catch (RuntimeException failure) {
            throw new IOException("unable to create v2 store directory " + directory, failure);
        }
    }
}
