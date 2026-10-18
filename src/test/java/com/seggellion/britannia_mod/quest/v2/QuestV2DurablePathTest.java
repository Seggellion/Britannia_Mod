package com.seggellion.britannia_mod.quest.v2;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2DurablePathTest {
    @TempDir Path temp;

    @Test
    void genuinelyAbsentRootDirectoriesAndFilesAreEmptyWithoutCreatingAnything() throws Exception {
        Path root = temp.resolve("absent");
        for (String store : List.of("queue", "followups", "notices", "modes")) {
            assertDoesNotThrow(() -> open(store, root.resolve(store), false));
        }
        assertFalse(Files.exists(root), "classification must not create the durable root");
    }

    @Test
    void regularFileReplacingDurableRootFailsEveryStoreClosedWithoutChangingBytes() throws Exception {
        Path root = temp.resolve("blocked-root");
        byte[] sentinel = "durable-root-sentinel".getBytes(StandardCharsets.UTF_8);
        Files.write(root, sentinel);

        for (String store : List.of("queue", "followups", "notices", "modes")) {
            assertThrows(IOException.class, () -> open(store, root.resolve(store), false), store);
            assertArrayEquals(sentinel, Files.readAllBytes(root), store);
        }
    }

    @Test
    void regularFileReplacingEachStoreDirectoryFailsClosedWithoutChangingBytes() throws Exception {
        Path root = temp.resolve("blocked-stores");
        Files.createDirectories(root);
        for (String store : List.of("queue", "followups", "notices", "modes")) {
            Path directory = root.resolve(store);
            byte[] sentinel = (store + "-sentinel").getBytes(StandardCharsets.UTF_8);
            Files.write(directory, sentinel);
            assertThrows(IOException.class, () -> open(store, directory, false), store);
            assertArrayEquals(sentinel, Files.readAllBytes(directory), store);
        }
    }

    @Test
    void nonRegularStoreFilesFailClosed() throws Exception {
        Path root = temp.resolve("wrong-file-types");
        for (String store : List.of("queue", "followups", "notices", "modes")) {
            Path directory = root.resolve(store);
            Files.createDirectories(storeFile(store, directory));
            assertThrows(IOException.class, () -> open(store, directory, false), store);
        }
    }

    @Test
    void injectedOtherNonRegularStoreFileTypeFailsClosed() throws Exception {
        BasicFileAttributes other = new BasicFileAttributes() {
            @Override public FileTime lastModifiedTime() { return FileTime.fromMillis(0); }
            @Override public FileTime lastAccessTime() { return FileTime.fromMillis(0); }
            @Override public FileTime creationTime() { return FileTime.fromMillis(0); }
            @Override public boolean isRegularFile() { return false; }
            @Override public boolean isDirectory() { return false; }
            @Override public boolean isSymbolicLink() { return false; }
            @Override public boolean isOther() { return true; }
            @Override public long size() { return 0; }
            @Override public Object fileKey() { return null; }
        };
        for (String store : List.of("queue", "followups", "notices", "modes")) {
            Path directory = temp.resolve("other-type").resolve(store);
            Files.createDirectories(directory);
            Path file = storeFile(store, directory);
            Object operations = operations((method, path) -> {
                if (!method.equals("readAttributes")) throw new AssertionError("unexpected read " + method);
                return path.equals(file) ? other : Files.readAttributes(path, BasicFileAttributes.class);
            });
            assertThrows(IOException.class, () -> openWithOperations(store, directory, operations), store);
        }
    }

    @Test
    void injectedAttributeErrorsAndIndeterminateAttributesFailEveryStoreClosed() throws Exception {
        for (String mode : List.of("access-error", "indeterminate")) {
            Object operations = operations((method, path) -> {
                if (method.equals("readAttributes")) {
                    if (mode.equals("access-error")) throw new AccessDeniedException(path.toString());
                    return null;
                }
                throw new AssertionError("unexpected read after " + mode + ": " + method);
            });
            for (String store : List.of("queue", "followups", "notices", "modes")) {
                Path root = temp.resolve(mode + "-" + store);
                IOException failure = assertThrows(IOException.class,
                        () -> openWithOperations(store, root.resolve(store), operations), store);
                assertFalse(Files.exists(root), "failed classification must not create " + store);
                assertTrue(failure.getMessage() != null && !failure.getMessage().isBlank());
            }
        }
    }

    @Test
    void injectedFileReadErrorsFailEveryStoreClosedAndPreserveBytes() throws Exception {
        for (String store : List.of("queue", "followups", "notices", "modes")) {
            Path directory = temp.resolve("read-error").resolve(store);
            Files.createDirectories(directory);
            Path file = storeFile(store, directory);
            byte[] bytes = validBytes(store);
            Files.write(file, bytes);
            Object operations = operations((method, path) -> {
                if (method.equals("readAttributes")) {
                    return Files.readAttributes(path, BasicFileAttributes.class);
                }
                throw new IOException("injected read failure for " + path);
            });

            assertThrows(IOException.class, () -> openWithOperations(store, directory, operations), store);
            assertArrayEquals(bytes, Files.readAllBytes(file), store);
        }
    }

    private static Object open(String store, Path directory, boolean createDirectories) throws Exception {
        return switch (store) {
            case "queue" -> new QuestV2QueueStore(directory, createDirectories);
            case "followups" -> new QuestV2FollowupStore(directory, createDirectories);
            case "notices" -> new QuestV2NoticeStore(directory, createDirectories);
            case "modes" -> new QuestV2ModeStore(directory, createDirectories);
            default -> throw new AssertionError(store);
        };
    }

    private static Object openWithOperations(String store, Path directory, Object operations) throws Exception {
        Class<?> operationType = Class.forName(
                "com.seggellion.britannia_mod.quest.v2.QuestV2DurablePaths$Operations");
        Class<?> type;
        Class<?>[] parameters;
        Object[] arguments;
        if (store.equals("queue") || store.equals("followups")) {
            type = store.equals("queue") ? QuestV2QueueStore.class : QuestV2FollowupStore.class;
            parameters = new Class<?>[]{Path.class, boolean.class, operationType};
            arguments = new Object[]{directory, false, operations};
        } else {
            type = store.equals("notices") ? QuestV2NoticeStore.class : QuestV2ModeStore.class;
            parameters = new Class<?>[]{Path.class, boolean.class, QuestV2AtomicFile.Operations.class, operationType};
            arguments = new Object[]{directory, false, null, operations};
        }
        Constructor<?> constructor = type.getDeclaredConstructor(parameters);
        constructor.setAccessible(true);
        try {
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() instanceof Exception exception) throw exception;
            throw failure;
        }
    }

    private static Object operations(ReadOperation operation) throws Exception {
        Class<?> type = Class.forName(
                "com.seggellion.britannia_mod.quest.v2.QuestV2DurablePaths$Operations");
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (ignored, method, arguments) -> {
            if (method.getDeclaringClass() == Object.class) return method.invoke(operation, arguments);
            return operation.apply(method.getName(), (Path) arguments[0]);
        });
    }

    private static Path storeFile(String store, Path directory) {
        return directory.resolve(switch (store) {
            case "queue", "followups" -> "pending.json";
            case "notices" -> "delivered.log";
            case "modes" -> "players.log";
            default -> throw new AssertionError(store);
        });
    }

    private static byte[] validBytes(String store) {
        return switch (store) {
            case "queue", "followups" -> "[]".getBytes(StandardCharsets.UTF_8);
            case "notices" -> (UUID.randomUUID() + " " + UUID.randomUUID() + "\n")
                    .getBytes(StandardCharsets.UTF_8);
            case "modes" -> (UUID.randomUUID() + "\n").getBytes(StandardCharsets.UTF_8);
            default -> throw new AssertionError(store);
        };
    }

    @FunctionalInterface
    private interface ReadOperation {
        Object apply(String method, Path path) throws Exception;
    }
}
