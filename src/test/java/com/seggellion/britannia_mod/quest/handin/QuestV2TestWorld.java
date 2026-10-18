package com.seggellion.britannia_mod.quest.handin;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.*;
import net.minecraft.server.dedicated.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.util.datafix.DataFixers;
import sun.misc.Unsafe;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Minimal server shell, following QuestV2RuntimeTest's allocation seam. Inventory, NBT,
 * SavedData, proof and all hand-in/delivery logic are real. No mocking dependency or game process. */
public final class QuestV2TestWorld {
    public final TestServer server;
    public TestPlayer player;
    public final UUID owner = UUID.randomUUID();
    public final Path directory;
    public final Queue<Runnable> callbacks = new ConcurrentLinkedQueue<>();
    public QuestV2TestWorld(Path directory) throws Exception {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); this.directory = directory;
        Files.createDirectories(directory.resolve("data"));
        server = allocate(TestServer.class); server.tasks = callbacks;
        server.directory = directory;
        server.players = allocate(TestPlayers.class);
        var level = allocate(TestLevel.class); level.server = server;
        put(MinecraftServer.class, "levels", server, Map.of(Level.OVERWORLD, level));
        reloadStorage(); makePlayer(new CompoundTag());
    }
    public void reloadStorage() {
        ((TestLevel) server.overworld()).storage = new DimensionDataStorage(directory.resolve("data").toFile(),
                DataFixers.getDataFixer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }
    public void makePlayer(CompoundTag saved) throws Exception {
        player = allocate(TestPlayer.class); player.id = owner;
        player.data = saved.getCompound("Persistent"); player.inventory = new Inventory(player);
        put(ServerPlayer.class, "server", player, server);
        put(Player.class, "inventoryMenu", player, allocate(TestMenu.class));
        player.inventory.load(saved.getList("Inventory", Tag.TAG_COMPOUND));
        server.players.player = player;
    }
    public void savePlayer() throws Exception {
        CompoundTag saved = new CompoundTag(); saved.put("Persistent", player.data.copy());
        saved.put("Inventory", player.inventory.save(new ListTag()));
        NbtIo.writeCompressed(saved, directory.resolve("player.dat"));
    }
    public void saveDeliveryPlayer() throws Exception {
        CompoundTag saved = new CompoundTag(); saved.put("NeoForgeData", player.data.copy());
        saved.put("Inventory", player.inventory.save(new ListTag()));
        Path playerDirectory = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR);
        Files.createDirectories(playerDirectory);
        NbtIo.writeCompressed(saved, playerDirectory.resolve(owner + ".dat"));
    }
    public void restorePlayer() throws Exception {
        makePlayer(NbtIo.readCompressed(directory.resolve("player.dat"), NbtAccounter.unlimitedHeap()));
    }
    public void drain() { Runnable task; while ((task = callbacks.poll()) != null) task.run(); }
    public static final class TestServer extends DedicatedServer {
        Queue<Runnable> tasks; TestPlayers players; Path directory;
        private TestServer() { super(null, null, null, null, null, null, null, null); }
        @Override public void execute(Runnable task) { tasks.add(task); }
        @Override public TestPlayers getPlayerList() { return players; }
        @Override public int getTickCount() { return 20; }
        @Override public Path getWorldPath(net.minecraft.world.level.storage.LevelResource resource) {
            return directory.resolve(resource.getId());
        }
    }
    public static final class TestPlayers extends DedicatedPlayerList {
        TestPlayer player;
        private TestPlayers() { super(null, null, null); }
        @Override public ServerPlayer getPlayer(UUID id) { return player != null && player.id.equals(id) ? player : null; }
        @Override public List<ServerPlayer> getPlayers() { return player == null ? List.of() : List.of(player); }
    }
    static final class TestLevel extends ServerLevel {
        TestServer server; DimensionDataStorage storage;
        private TestLevel() { super(null, null, null, null, null, null, null, false, 0, null, false, null); }
        @Override public MinecraftServer getServer() { return server; }
        @Override public DimensionDataStorage getDataStorage() { return storage; }
    }
    public static final class TestPlayer extends ServerPlayer {
        UUID id; CompoundTag data; Inventory inventory;
        private TestPlayer() { super(null, null, null, null); }
        @Override public UUID getUUID() { return id; }
        @Override public String getStringUUID() { return id.toString(); }
        @Override public CompoundTag getPersistentData() { return data; }
        @Override public Inventory getInventory() { return inventory; }
        @Override public boolean isDeadOrDying() { return false; }
        @Override public RegistryAccess registryAccess() { return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY); }
        @Override public void sendSystemMessage(Component message) {}
    }
    static final class TestMenu extends InventoryMenu {
        private TestMenu() { super(null, false, null); }
        @Override public void broadcastChanges() {}
        @Override public void broadcastFullState() {}
    }
    private static Unsafe unsafe() throws Exception {
        var field = Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true); return (Unsafe) field.get(null);
    }
    private static <T> T allocate(Class<T> type) throws Exception { return type.cast(unsafe().allocateInstance(type)); }
    private static void put(Class<?> type, String name, Object instance, Object value) throws Exception {
        var field = type.getDeclaredField(name); unsafe().putObject(instance, unsafe().objectFieldOffset(field), value);
    }
}
