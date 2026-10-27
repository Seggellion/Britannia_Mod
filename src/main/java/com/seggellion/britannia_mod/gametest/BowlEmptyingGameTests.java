package com.seggellion.britannia_mod.gametest;

import com.mojang.authlib.GameProfile;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.block.DecorativeMultiblockBlock;
import com.seggellion.britannia_mod.block.WaterWellBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import com.seggellion.britannia_mod.block.entity.FlowerBlockEntity;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressNetwork;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressRelease;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import com.seggellion.britannia_mod.bowlpreparation.FilledPreparationBowlItem;
import com.seggellion.britannia_mod.client.gui.QuestScreenText;
import com.seggellion.britannia_mod.dye.item.DyeTubStateAccess;
import com.seggellion.britannia_mod.dirtgathering.DirtGatheringPolicy;
import com.seggellion.britannia_mod.item.UOMetalToolMaterial;
import com.seggellion.britannia_mod.farming.FarmingClimate;
import com.seggellion.britannia_mod.farming.FlowerPersistentState;
import com.seggellion.britannia_mod.farming.FlowerPlantingContext;
import com.seggellion.britannia_mod.farming.FlowerPlantingOrigin;
import com.seggellion.britannia_mod.farming.FlowerRegionProvenance;
import com.seggellion.britannia_mod.farming.FlowerRegistry;
import com.seggellion.britannia_mod.farming.FlowerSoilSnapshot;
import com.seggellion.britannia_mod.quest.action.QuestAction;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.registry.DyeItemRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.registry.ToolRegistry;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class BowlEmptyingGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private static final BlockPos STAND = new BlockPos(3, 2, 3);
    private static final BlockPos TARGET = new BlockPos(3, 1, 4);
    private static final BlockPos PACKET_STAND = new BlockPos(2, 2, 5);
    private static final BlockPos PACKET_TARGET = new BlockPos(2, 2, 2);
    private static final Field AWAITING_POSITION = privateField(
            ServerGamePacketListenerImpl.class, "awaitingPositionFromClient");
    private static final Field AWAITING_TELEPORT = privateField(
            ServerGamePacketListenerImpl.class, "awaitingTeleport");

    private BowlEmptyingGameTests() {
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void allThreeFilledBowlsCompleteThroughTheSixtyTickVanillaUse(GameTestHelper helper) {
        List<ServerPlayer> players = new ArrayList<>();
        Item[] bowls = {
                ItemRegistry.BOWL_OF_DIRT.get(),
                ItemRegistry.BOWL_OF_FERTILE_DIRT.get(),
                ItemRegistry.BOWL_OF_WATER.get()
        };
        List<ItemStack> existingEmptyBowls = new ArrayList<>();
        for (int index = 0; index < bowls.length; index++) {
            ServerPlayer player = player(helper, "empty-bowl-" + index);
            players.add(player);
            ItemStack existingEmptyBowlsStack = new ItemStack(ItemRegistry.EMPTY_BOWL.get(), 4);
            existingEmptyBowls.add(existingEmptyBowlsStack);
            player.getInventory().setItem(9, existingEmptyBowlsStack);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(bowls[index]));
            start(player);
            tickThrough(helper, player, 65);
            check(player.isUsingItem(), "supported bowl did not start vanilla item use");
            check(player.getUseItemRemainingTicks() == FilledPreparationBowlItem.EMPTYING_TICKS,
                    "filled bowl did not start an exact 60-tick use");
            check(player.getUseItem().getUseAnimation() == UseAnim.DRINK,
                    "filled bowl did not use the emptying animation");
        }

        helper.runAtTickTime(40, () -> {
            for (int index = 0; index < players.size(); index++) {
                check(players.get(index).getMainHandItem().is(bowls[index]),
                        "a filled bowl completed before 60 ticks");
            }
        });
        helper.runAtTickTime(65, () -> {
            try {
                for (int index = 0; index < players.size(); index++) {
                    ServerPlayer player = players.get(index);
                    check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()),
                            "completed hold did not return the Britannia empty bowl in hand: "
                                    + useState(player));
                    check(player.getMainHandItem().getCount() == 1
                                    && existingEmptyBowls.get(index).getCount() == 4,
                            "single-bowl hold merged output instead of filling the vacated hand");
                    check(player.getInventory().countItem(Items.BOWL) == 0,
                            "completed hold returned a vanilla bowl");
                    check(player.getInventory().countItem(ItemRegistry.EMPTY_PEWTER_BOWL.get()) == 0,
                            "completed hold returned a pewter bowl");
                    check(!player.isUsingItem(), "completed hold remained active");
                }
                helper.succeed();
            } finally {
                players.forEach(BowlEmptyingGameTests::disconnect);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void earlyReleaseChangesNothing(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-release");
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        start(player);
        tickThrough(helper, player, 65);
        helper.runAtTickTime(30, player::releaseUsingItem);
        helper.runAtTickTime(70, () -> {
            try {
                check(player.getMainHandItem() == original && original.getCount() == 1,
                        "releasing early changed the filled bowl");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                        "releasing early returned an empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 180)
    public static void changingTheSelectedSlotCancelsWithoutConversion(GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-slot", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
        ItemStack replacement = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, original);
        player.getInventory().setItem(1, replacement);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "slot-change control did not start its hold");
        helper.runAtTickTime(20, () -> player.connection.handleSetCarriedItem(
                new ServerboundSetCarriedItemPacket(1)));
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 94);
        helper.runAtTickTime(96, () -> {
            check(!player.isUsingItem(), "held retries restarted a hold after a slot change");
            check(player.getInventory().getItem(0) == original && original.getCount() == 1,
                    "slot change changed the original filled bowl during held retries");
            check(player.getInventory().getItem(1) == replacement && replacement.getCount() == 1,
                    "slot change emptied the newly selected bowl during held retries");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "slot-change held retries returned an empty bowl");
            releasePress(player, player);
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(), "fresh press did not start after slot-change cancellation");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 97, 160);
        helper.runAtTickTime(162, () -> {
            try {
                check(player.getInventory().getItem(0) == original && original.getCount() == 1,
                        "fresh slot-change hold changed the original filled bowl");
                check(player.getInventory().getItem(1).is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getInventory().getItem(1).getCount() == 1,
                        "fresh press did not empty the newly selected bowl exactly once");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh slot-change hold did not return exactly one empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 180)
    public static void movingTheSameBowlToAnotherSelectedSlotCancelsAndCannotResume(
            GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-moved-slot", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, original);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "moved-slot control did not start its hold");
        helper.runAtTickTime(20, () -> {
            player.getInventory().setItem(0, ItemStack.EMPTY);
            player.getInventory().setItem(1, original);
            player.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(1));
        });
        helper.runAtTickTime(25, () -> {
            player.getInventory().setItem(1, ItemStack.EMPTY);
            player.getInventory().setItem(0, original);
            player.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(0));
        });
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 99);
        helper.runAtTickTime(101, () -> {
            check(!player.isUsingItem(), "held retries resumed a hold after moving the bowl");
            check(player.getInventory().getItem(0) == original && original.getCount() == 1,
                    "moving the bowl changed it during held retries");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "moving-bowl held retries returned an empty bowl");
            releasePress(player, player);
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(), "fresh press did not start after moving-bowl cancellation");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 102, 165);
        helper.runAtTickTime(167, () -> {
            try {
                check(player.getInventory().getItem(0).is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getInventory().getItem(0).getCount() == 1,
                        "fresh press did not empty the moved bowl exactly once");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh moved-bowl hold did not return exactly one empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 180)
    public static void replacingWithTheSameItemCannotInheritProgress(GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-replace", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get());
        ItemStack replacement = new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "replacement control did not start its hold");
        helper.runAtTickTime(20, () -> player.setItemInHand(InteractionHand.MAIN_HAND, replacement));
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 94);
        helper.runAtTickTime(96, () -> {
            check(!player.isUsingItem(), "held retries restarted a hold on the replacement stack");
            check(player.getMainHandItem() == replacement && replacement.getCount() == 1,
                    "replacement stack was emptied during held retries");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "replacement held retries produced an empty bowl");
            releasePress(player, player);
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(), "fresh press did not start on the replacement stack");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 97, 160);
        helper.runAtTickTime(162, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getMainHandItem().getCount() == 1,
                        "fresh press did not empty the replacement stack exactly once");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh replacement hold did not return exactly one empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 180)
    public static void droppingTheActiveBowlCancelsWithoutEmptyingItOrAReplacement(
            GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-drop", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get());
        ItemStack replacement = new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get());
        ItemEntity[] dropped = new ItemEntity[1];
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "drop control did not start its hold");
        helper.runAtTickTime(20, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            dropped[0] = player.drop(original, false);
            player.setItemInHand(InteractionHand.MAIN_HAND, replacement);
        });
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 94);
        helper.runAtTickTime(96, () -> {
            check(!player.isUsingItem(), "held retries restarted a hold after dropping the bowl");
            check(dropped[0] != null
                            && dropped[0].getItem().is(ItemRegistry.BOWL_OF_FERTILE_DIRT.get())
                            && dropped[0].getItem().getCount() == 1,
                    "the dropped filled bowl was lost or emptied");
            check(player.getMainHandItem() == replacement && replacement.getCount() == 1,
                    "the replacement bowl was emptied during held retries after a drop");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "drop held retries produced an empty bowl");
            releasePress(player, player);
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(), "fresh press did not start after drop cancellation");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 97, 160);
        helper.runAtTickTime(162, () -> {
            try {
                check(dropped[0] != null
                                && dropped[0].getItem().is(ItemRegistry.BOWL_OF_FERTILE_DIRT.get())
                                && dropped[0].getItem().getCount() == 1,
                        "fresh replacement hold changed the dropped bowl");
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getMainHandItem().getCount() == 1,
                        "fresh press did not empty the post-drop replacement exactly once");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh post-drop hold did not return exactly one empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 180)
    public static void consumingFromTheActiveStackInPlaceCancelsWithoutConversion(
            GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-consumed-stack", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "in-place-consumption control did not start its hold");
        helper.runAtTickTime(20, () -> original.shrink(1));
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 94);
        helper.runAtTickTime(96, () -> {
            check(!player.isUsingItem(), "held retries restarted after in-place consumption");
            check(player.getMainHandItem() == original && original.getCount() == 2,
                    "in-place consumption removed more than the external debit during held retries");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "in-place-consumption held retries produced an empty bowl");
            releasePress(player, player);
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(), "fresh press did not start after in-place consumption");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 97, 160);
        helper.runAtTickTime(162, () -> {
            try {
                check(player.getMainHandItem() == original && original.getCount() == 1,
                        "fresh press did not remove exactly one of the two remaining filled bowls");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh in-place-consumption hold did not return exactly one empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 180)
    public static void consumingTheActiveStackToZeroThenReplacingRequiresAFreshPress(
            GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-consumed-zero", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        ItemStack replacement = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "zero-consumption control did not start its hold");
        helper.runAtTickTime(20, () -> {
            original.shrink(1);
            player.setItemInHand(InteractionHand.MAIN_HAND, replacement);
        });
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 94);
        helper.runAtTickTime(96, () -> {
            check(!player.isUsingItem(), "held retries restarted after consuming the active stack to zero");
            check(original.isEmpty(), "external zero-count consumption did not consume the original bowl");
            check(player.getMainHandItem() == replacement && replacement.getCount() == 1,
                    "replacement after zero-count consumption was emptied during held retries");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "zero-count-consumption held retries produced an empty bowl");
            releasePress(player, player);
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(), "fresh press did not start after zero-count consumption");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 97, 160);
        helper.runAtTickTime(162, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getMainHandItem().getCount() == 1,
                        "fresh press did not empty the zero-count replacement exactly once");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh zero-count replacement hold did not return exactly one empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void oneStackedBowlIsConvertedInSurvivalAndCreative(GameTestHelper helper) {
        ServerPlayer survival = player(helper, "empty-bowl-stack-survival");
        ServerPlayer creative = player(helper, "empty-bowl-stack-creative");
        creative.setGameMode(GameType.CREATIVE);
        survival.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.BOWL_OF_DIRT.get(), 3));
        creative.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.BOWL_OF_DIRT.get(), 3));
        start(survival);
        start(creative);
        tickThrough(helper, survival, 65);
        tickThrough(helper, creative, 65);
        helper.runAtTickTime(65, () -> {
            try {
                for (ServerPlayer player : List.of(survival, creative)) {
                    check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_DIRT.get())
                                    && player.getMainHandItem().getCount() == 2,
                            "completed hold did not remove exactly one filled bowl: "
                                    + useState(player));
                    check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                            "completed hold did not return exactly one empty bowl");
                }
                helper.succeed();
            } finally {
                disconnect(survival);
                disconnect(creative);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void fullInventoryDropsExactlyOneFreshEmptyBowl(GameTestHelper helper) {
        TrackedPlayer tracked = trackedPlayer(helper, "empty-bowl-full");
        ServerPlayer player = tracked.player();
        tracked.translationKeys();
        for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
            player.getInventory().items.set(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        ItemStack filled = new ItemStack(ItemRegistry.BOWL_OF_WATER.get(), 2);
        filled.set(DataComponents.CUSTOM_NAME, Component.literal("Do not copy"));
        player.setItemInHand(InteractionHand.MAIN_HAND, filled);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        List<ItemStack> tossed = new ArrayList<>();
        Consumer<ItemTossEvent> tossListener = event -> {
            if (event.getPlayer() == player) {
                tossed.add(event.getEntity().getItem().copy());
            }
        };
        NeoForge.EVENT_BUS.addListener(tossListener);
        start(player);
        tickThrough(helper, player, 60);
        helper.runAtTickTime(61, () -> {
            try {
                check(player.getMainHandItem() == filled && filled.getCount() == 1,
                        "full inventory did not debit exactly one filled bowl: " + useState(player));
                check(tossed.size() == 1 && tossed.getFirst().is(ItemRegistry.EMPTY_BOWL.get())
                                && tossed.getFirst().getCount() == 1,
                        "full inventory lost or duplicated the returned bowl: " + tossed);
                check(!tossed.getFirst().has(DataComponents.CUSTOM_NAME),
                        "returned empty bowl carried data from the filled bowl");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                        "full inventory inserted the returned bowl instead of dropping it");
                check(tracked.translationKeys().contains(QuestScreenText.INVENTORY_FULL_DROPPED),
                        "full-inventory drop was not announced");
                helper.succeed();
            } finally {
                NeoForge.EVENT_BUS.unregister(tossListener);
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void disconnectBeforeCompletionChangesNothing(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-disconnect");
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        start(player);
        tickThrough(helper, player, 20);
        helper.runAtTickTime(20, () -> disconnect(player));
        helper.runAtTickTime(70, () -> {
            check(player.getMainHandItem() == original && original.getCount() == 1,
                    "disconnect changed the filled bowl");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "disconnect returned an empty bowl");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void deathBeforeCompletionCannotReturnAnEmptyBowl(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-death");
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        start(player);
        tickThrough(helper, player, 65);
        helper.runAtTickTime(55, () -> player.die(player.damageSources().generic()));
        helper.runAtTickTime(70, () -> {
            try {
                check(original.getCount() == 1, "death consumed the filled bowl");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                        "death returned an empty bowl to inventory");
                AABB area = new AABB(player.blockPosition()).inflate(4.0D);
                check(helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream()
                                .noneMatch(entity -> entity.getOwner() == player
                                        && entity.getItem().is(ItemRegistry.EMPTY_BOWL.get())),
                        "death dropped an empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE)
    public static void emptyAndFoodBowlsCannotStartAnEmptyingHold(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-unsupported");
        try {
            for (Item item : List.of(ItemRegistry.EMPTY_BOWL.get(), Items.BOWL,
                    ItemRegistry.EMPTY_PEWTER_BOWL.get(),
                    ItemRegistry.WOODEN_BOWL_OF_CARROTS.get())) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                start(player);
                check(!player.isUsingItem(), item + " started an emptying hold");
            }
            helper.succeed();
        } finally {
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void modifierAssistedRightClickCannotStartAnEmptyingHold(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-modifier");
        try {
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_WATER.get()));
            start(player);
            check(!player.isUsingItem(), "modifier-assisted right-click started emptying");
            check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get()),
                    "modifier-assisted right-click changed the bowl");
            helper.succeed();
        } finally {
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void occupiedOppositeHandRejectsInvalidPairsForTheFullDuration(
            GameTestHelper helper) {
        ServerPlayer dry = player(helper, "empty-bowl-invalid-dry");
        ServerPlayer finalMix = player(helper, "empty-bowl-invalid-final");
        ServerPlayer offhand = player(helper, "empty-bowl-invalid-offhand");
        ItemStack dryBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        ItemStack wrongDryIngredient = new ItemStack(ItemRegistry.DIRT.get());
        ItemStack fertileBowl = new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get());
        ItemStack wrongWater = new ItemStack(Items.WATER_BUCKET);
        ItemStack occupiedMainHand = new ItemStack(Items.STONE);
        ItemStack offhandWaterBowl = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
        dry.setItemInHand(InteractionHand.MAIN_HAND, dryBowl);
        dry.setItemInHand(InteractionHand.OFF_HAND, wrongDryIngredient);
        finalMix.setItemInHand(InteractionHand.MAIN_HAND, fertileBowl);
        finalMix.setItemInHand(InteractionHand.OFF_HAND, wrongWater);
        offhand.setItemInHand(InteractionHand.MAIN_HAND, occupiedMainHand);
        offhand.setItemInHand(InteractionHand.OFF_HAND, offhandWaterBowl);

        start(dry);
        start(finalMix);
        useItem(offhand, InteractionHand.OFF_HAND);
        check(!dry.isUsingItem() && !finalMix.isUsingItem() && !offhand.isUsingItem(),
                "an occupied opposite hand started an emptying hold");
        tickThrough(helper, dry, 65);
        tickThrough(helper, finalMix, 65);
        tickThrough(helper, offhand, 65);
        helper.runAtTickTime(65, () -> {
            try {
                check(dry.getMainHandItem() == dryBowl
                                && dry.getOffhandItem() == wrongDryIngredient,
                        "invalid dry pair changed after a full hold duration");
                check(finalMix.getMainHandItem() == fertileBowl
                                && finalMix.getOffhandItem() == wrongWater,
                        "invalid final-mix pair changed after a full hold duration");
                check(offhand.getMainHandItem() == occupiedMainHand
                                && offhand.getOffhandItem() == offhandWaterBowl,
                        "symmetric offhand attempt changed after a full hold duration");
                check(dry.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0
                                && finalMix.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0
                                && offhand.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                        "an occupied-hand attempt returned an empty bowl");
                helper.succeed();
            } finally {
                disconnect(dry);
                disconnect(finalMix);
                disconnect(offhand);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 190)
    public static void occupiedOppositeHandBlocksEmptyingUntilThePressIsReleased(
            GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-press-latch");
        ItemStack filledBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        player.getFoodData().setFoodLevel(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, filledBowl);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.APPLE));

        useBothHandsLikeVanilla(player);
        check(player.isUsingItem() && player.getUsedItemHand() == InteractionHand.OFF_HAND,
                "occupied-hand refusal did not preserve vanilla offhand food use");
        for (int tick = 1; tick <= 105; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                player.doTick();
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    useBothHandsLikeVanilla(player);
                }
            });
        }
        helper.runAtTickTime(110, () -> {
            check(player.getOffhandItem().isEmpty(), "offhand food was not consumed normally");
            check(player.getMainHandItem() == filledBowl && filledBowl.getCount() == 1,
                    "continuous held-button retries emptied the bowl after food finished");
            check(!player.isUsingItem(), "a retry started emptying during the rejected press");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "the rejected press returned an empty bowl");

            BowlEmptyingPressState.release(player);
            useBothHandsLikeVanilla(player);
            check(player.isUsingItem(), "a new press after release did not start emptying");
        });
        for (int tick = 111; tick <= 175; tick++) {
            helper.runAtTickTime(tick, player::doTick);
        }
        helper.runAtTickTime(180, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()),
                        "the new press did not complete emptying");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160)
    public static void consumedBlockUseBlocksOffhandEmptyingUntilThePressIsReleased(
            GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-block-press-latch");
        ItemStack filledBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        helper.setBlock(TARGET, Blocks.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
        player.setItemInHand(InteractionHand.OFF_HAND, filledBowl);

        useBlockLikeVanilla(helper, player, TARGET);
        check(player.getMainHandItem().isEmpty(), "block use did not consume the main-hand item");
        check(helper.getLevel().getBlockState(helper.absolutePos(TARGET.above())).is(Blocks.DIRT),
                "block use did not place the main-hand item");
        check(!player.isUsingItem(), "the consuming block use started offhand emptying");
        useItem(player, InteractionHand.OFF_HAND);
        check(!player.isUsingItem(),
                "a same-tick offhand retry started emptying after a consuming block use");
        for (int tick = 1; tick <= 70; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                player.doTick();
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    useBlockLikeVanilla(helper, player, TARGET);
                }
            });
        }
        helper.runAtTickTime(75, () -> {
            check(player.getOffhandItem() == filledBowl && filledBowl.getCount() == 1,
                    "continuous block-use retries emptied the offhand bowl");
            check(!player.isUsingItem(), "a block-use retry started emptying during the rejected press");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "the rejected block-use press returned an empty bowl");

            BowlEmptyingPressState.release(player);
            useItem(player, InteractionHand.OFF_HAND);
            check(player.isUsingItem(), "a new press after block-use release did not start emptying");
        });
        for (int tick = 76; tick <= 140; tick++) {
            helper.runAtTickTime(tick, player::doTick);
        }
        helper.runAtTickTime(145, () -> {
            try {
                check(player.getOffhandItem().is(ItemRegistry.EMPTY_BOWL.get()),
                        "the new offhand press did not complete emptying");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160)
    public static void consumedBlockInteractionWithBowlHandRequiresAFreshPress(
            GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-block-hand-press-latch");
        ItemStack filledBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        helper.setBlock(TARGET, Blocks.LEVER);
        player.setItemInHand(InteractionHand.MAIN_HAND, filledBowl);

        InteractionResult blockResult = useOn(helper, player, TARGET);
        check(blockResult.consumesAction(),
                "the lever interaction with the bowl hand was not consumed");
        check(!player.isUsingItem(), "the consumed block interaction started emptying");
        useItem(player, InteractionHand.MAIN_HAND);
        check(!player.isUsingItem(),
                "a same-tick retry started emptying after the consuming lever interaction");
        for (int tick = 1; tick <= 70; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                player.doTick();
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    useItem(player, InteractionHand.MAIN_HAND);
                }
            });
        }
        helper.runAtTickTime(75, () -> {
            check(player.getMainHandItem() == filledBowl && filledBowl.getCount() == 1,
                    "air-use retries emptied the bowl during the consumed block press");
            check(!player.isUsingItem(),
                    "an air-use retry started emptying during the consumed block press");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "the consumed block press returned an empty bowl");

            BowlEmptyingPressState.release(player);
            start(player);
            check(player.isUsingItem(), "a fresh press after block use did not start emptying");
        });
        for (int tick = 76; tick <= 140; tick++) {
            helper.runAtTickTime(tick, player::doTick);
        }
        helper.runAtTickTime(145, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()),
                        "the fresh press after block use did not complete emptying");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE)
    public static void consumingLeverBlocksSameTickOffhandRetryWithEmptyMainHand(
            GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-lever-empty-main");
        ItemStack filledBowl = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
        helper.setBlock(TARGET, Blocks.LEVER);
        player.setItemInHand(InteractionHand.OFF_HAND, filledBowl);

        try {
            InteractionResult blockResult = useOn(
                    helper, player, TARGET, InteractionHand.MAIN_HAND);
            check(blockResult.consumesAction(),
                    "the empty-main-hand lever interaction was not consumed");
            check(player.getMainHandItem().isEmpty(),
                    "the lever interaction unexpectedly populated the main hand");
            useItem(player, InteractionHand.OFF_HAND);
            check(!player.isUsingItem(),
                    "a same-tick retry started offhand emptying after the consuming lever");
            check(player.getOffhandItem() == filledBowl && filledBowl.getCount() == 1,
                    "the consuming lever interaction changed the offhand bowl");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "the consuming lever interaction returned an empty bowl");
            helper.succeed();
        } finally {
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void passThroughBlockTargetsAllowLaterFallbackAndOneEmptyBowl(
            GameTestHelper helper) {
        ServerPlayer stonePlayer = player(helper, "empty-bowl-pass-through-stone");
        ServerPlayer dirtPlayer = player(helper, "empty-bowl-pass-through-dirt");
        ServerPlayer emptyMainPlayer = player(helper, "empty-bowl-pass-through-empty-main");
        ItemStack stoneBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        ItemStack dirtBowl = new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get());
        ItemStack offhandBowl = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
        stonePlayer.setItemInHand(InteractionHand.MAIN_HAND, stoneBowl);
        dirtPlayer.setItemInHand(InteractionHand.MAIN_HAND, dirtBowl);
        emptyMainPlayer.setItemInHand(InteractionHand.OFF_HAND, offhandBowl);

        helper.setBlock(TARGET, Blocks.STONE);
        check(useOn(helper, stonePlayer, TARGET) == InteractionResult.PASS,
                "stone did not return PASS for the filled bowl");
        check(useOn(helper, emptyMainPlayer, TARGET, InteractionHand.MAIN_HAND)
                        == InteractionResult.PASS,
                "stone did not return PASS for the empty main hand");
        check(useOn(helper, emptyMainPlayer, TARGET, InteractionHand.OFF_HAND)
                        == InteractionResult.PASS,
                "stone did not return PASS for the offhand filled bowl");
        helper.setBlock(TARGET, Blocks.DIRT);
        check(useOn(helper, dirtPlayer, TARGET) == InteractionResult.PASS,
                "dirt did not return PASS for the filled bowl");

        check(!stonePlayer.isUsingItem() && !dirtPlayer.isUsingItem()
                        && !emptyMainPlayer.isUsingItem(),
                "a PASS block interaction started an item use before fallback");
        helper.runAtTickTime(2, () -> {
            useItem(stonePlayer, InteractionHand.MAIN_HAND);
            useItem(dirtPlayer, InteractionHand.MAIN_HAND);
            useItem(emptyMainPlayer, InteractionHand.OFF_HAND);
            check(stonePlayer.getUseItem() == stoneBowl,
                    "the later stone fallback did not start the expected bowl use");
            check(dirtPlayer.getUseItem() == dirtBowl,
                    "the later dirt fallback did not start the expected bowl use");
            check(emptyMainPlayer.getUseItem() == offhandBowl,
                    "the later empty-main-hand fallback did not start the offhand bowl use");
        });
        for (int tick = 3; tick <= 67; tick++) {
            helper.runAtTickTime(tick, () -> {
                stonePlayer.doTick();
                dirtPlayer.doTick();
                emptyMainPlayer.doTick();
            });
        }
        helper.runAtTickTime(70, () -> {
            try {
                check(stonePlayer.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && stonePlayer.getInventory().countItem(
                                        ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "the later stone fallback did not return exactly one empty bowl");
                check(dirtPlayer.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && dirtPlayer.getInventory().countItem(
                                        ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "the later dirt fallback did not return exactly one empty bowl");
                check(emptyMainPlayer.getOffhandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && emptyMainPlayer.getInventory().countItem(
                                        ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "the later empty-main-hand fallback did not return exactly one empty bowl");
                helper.succeed();
            } finally {
                disconnect(stonePlayer);
                disconnect(dirtPlayer);
                disconnect(emptyMainPlayer);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void heldDryPreparationPressCannotEmptyItsNewBowl(GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-held-dry", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemRegistry.DIRT.get()));
        BowlEmptyingPressRelease.markUseClickSeen(player);

        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_DIRT.get())
                        && player.getOffhandItem().isEmpty(),
                "packet-path dry preparation did not create exactly one bowl_of_dirt");
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 72);

        helper.runAtTickTime(76, () -> {
            check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_DIRT.get())
                            && player.getMainHandItem().getCount() == 1,
                    "held dry-preparation press emptied the bowl it had just created");
            check(!player.isUsingItem(),
                    "held dry-preparation press left an emptying hold active");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "held dry-preparation press returned an empty bowl");

            releasePress(player, player);
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(),
                    "fresh press after dry preparation did not start emptying");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 77, 142);
        helper.runAtTickTime(147, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getInventory().countItem(
                                        ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh press after dry preparation did not empty exactly one bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void heldStillWaterFillPressCannotEmptyItsNewBowl(GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-held-source", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        BlockPos source = helper.absolutePos(PACKET_TARGET);
        helper.getLevel().setBlock(source, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(source));
        BowlEmptyingPressRelease.markUseClickSeen(player);

        checkPacketSetup(helper, player, source);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get()),
                "packet-path source-water fill did not create bowl_of_water");
        heldUseItemRetries(helper, player, source,
                InteractionHand.MAIN_HAND, sequence, 1, 72);

        helper.runAtTickTime(76, () -> {
            check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get())
                            && player.getMainHandItem().getCount() == 1,
                    "held source-water press emptied the bowl it had just filled");
            check(!player.isUsingItem(), "held source-water press left an emptying hold active");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                    "held source-water press returned an empty bowl");

            releasePress(player, player);
            player.setXRot(-90.0F);
            checkPacketSetup(helper, player, source);
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(),
                    "fresh air press after source-water fill did not start emptying");
        });
        tickPlayer(helper, player, source, 77, 142);
        helper.runAtTickTime(147, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getInventory().countItem(
                                        ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "fresh press after source-water fill did not empty exactly one bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 180)
    public static void waterWellFillReleaseAllowsTheVeryNextEmptyingPress(GameTestHelper helper) {
        ServerPlayer serverPlayer = packetPlayer(helper, "empty-bowl-held-well-server", PACKET_STAND);
        ServerPlayer clientPlayer = player(helper, "empty-bowl-held-well-client");
        AtomicInteger sequence = new AtomicInteger(1);
        WaterWellBlock well = BlockRegistry.WATER_WELL.get();
        Direction facing = Direction.NORTH;
        BlockPos anchor = helper.absolutePos(PACKET_TARGET);
        placeWell(helper.getLevel(), well, anchor, facing);
        DecorativeMultiblockBlock.Cell root = well.cells().stream()
                .filter(cell -> well.isRoot(well.stateFor(facing, cell)))
                .findFirst()
                .orElseThrow();
        BlockPos wellPart = well.worldPosition(anchor, facing, root);
        serverPlayer.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
        clientPlayer.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
        BowlEmptyingPressRelease.onUseClick(clientPlayer);

        checkPacketSetup(helper, serverPlayer, wellPart);
        sendUseItemOnPacket(serverPlayer, InteractionHand.MAIN_HAND, wellPart, sequence);
        check(serverPlayer.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get()),
                "packet-path Water Well fill did not create bowl_of_water");
        heldWellRetries(helper, serverPlayer, wellPart, sequence, 1, 72);

        helper.runAtTickTime(76, () -> {
            check(serverPlayer.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get())
                            && !serverPlayer.isUsingItem(),
                    "held Water Well press changed or started emptying the filled bowl");
            check(BowlEmptyingPressState.isRejected(serverPlayer),
                    "Water Well fill did not establish the server press latch");

            AtomicInteger releasesSent = new AtomicInteger();
            boolean released = BowlEmptyingPressRelease.process(
                    false,
                    clientPlayer,
                    () -> {
                        releasesSent.incrementAndGet();
                        BowlEmptyingPressNetwork.handleRelease(
                                BowlEmptyingPressNetwork.ReleasePayload.INSTANCE, serverPlayer);
                    });
            boolean duplicateRelease = BowlEmptyingPressRelease.process(
                    false, clientPlayer, releasesSent::incrementAndGet);
            check(released && !duplicateRelease && releasesSent.get() == 1,
                    "normal release after an empty-bowl Water Well click did not send exactly one payload");
            check(!BowlEmptyingPressState.isRejected(serverPlayer),
                    "normal Water Well release left the server press latch set");
            checkPacketSetup(helper, serverPlayer, wellPart);
            sendUseItemPacket(serverPlayer, InteractionHand.MAIN_HAND, sequence);
            check(serverPlayer.isUsingItem(),
                    "very next press after Water Well release did not start emptying");
        });
        tickPlayer(helper, serverPlayer, wellPart, 77, 142);
        helper.runAtTickTime(147, () -> {
            try {
                check(serverPlayer.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && serverPlayer.getInventory().countItem(
                                        ItemRegistry.EMPTY_BOWL.get()) == 1,
                        "very next press after Water Well release did not empty the bowl");
                helper.succeed();
            } finally {
                disconnect(clientPlayer);
                disconnect(serverPlayer);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void reservedPressPostsNoInteractionEvent(GameTestHelper helper) {
        helper.setBlock(PACKET_TARGET, Blocks.STONE);
        ServerPlayer player = packetPlayer(helper, "empty-bowl-packet-events", PACKET_STAND);
        Vec3 stand = packetStand(helper, PACKET_STAND);
        BlockPos target = helper.absolutePos(PACKET_TARGET);
        Villager entity = EntityType.VILLAGER.create(helper.getLevel());
        check(entity != null, "TEST SETUP: could not create packet event target");
        entity.setPos(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D);
        entity.setNoAi(true);
        check(helper.getLevel().addFreshEntity(entity),
                "TEST SETUP: could not add packet event target");
        AtomicInteger sequence = new AtomicInteger(1);
        AtomicInteger blocks = new AtomicInteger();
        AtomicInteger items = new AtomicInteger();
        AtomicInteger entities = new AtomicInteger();
        AtomicInteger specifics = new AtomicInteger();
        Consumer<PlayerInteractEvent.RightClickBlock> blockListener = event -> {
            if (event.getEntity() == player) blocks.incrementAndGet();
        };
        Consumer<PlayerInteractEvent.RightClickItem> itemListener = event -> {
            if (event.getEntity() == player) items.incrementAndGet();
        };
        Consumer<PlayerInteractEvent.EntityInteract> entityListener = event -> {
            if (event.getEntity() == player) entities.incrementAndGet();
        };
        Consumer<PlayerInteractEvent.EntityInteractSpecific> specificListener = event -> {
            if (event.getEntity() == player) specifics.incrementAndGet();
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, blockListener);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, itemListener);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, entityListener);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, specificListener);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            checkPacketSetup(player, stand, target);
            sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, target, sequence);
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                    entity, false, InteractionHand.MAIN_HAND));
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                    entity, false, InteractionHand.MAIN_HAND, new Vec3(0.0D, 1.0D, 0.0D)));
            check(blocks.get() == 1, "PACKET-PATH CONTROL: UseItemOn did not post RightClickBlock");
            check(items.get() == 1, "PACKET-PATH CONTROL: UseItem did not post RightClickItem");
            check(entities.get() == 1, "PACKET-PATH CONTROL: interact did not post EntityInteract");
            check(specifics.get() == 1,
                    "PACKET-PATH CONTROL: interact-at did not post EntityInteractSpecific");

            blocks.set(0); items.set(0); entities.set(0); specifics.set(0);
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
            player.getInventory().setItem(1, new ItemStack(Items.STICK));
            BowlEmptyingPressRelease.markUseClickSeen(player);
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(), "TEST SETUP: reserved event control did not start emptying");
            player.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(1));
            check(!player.isUsingItem(), "TEST SETUP: slot change did not cancel the hold");
            blocks.set(0); items.set(0); entities.set(0); specifics.set(0);
            checkPacketSetup(player, stand, target);
            sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, target, sequence);
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                    entity, false, InteractionHand.MAIN_HAND));
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                    entity, false, InteractionHand.MAIN_HAND, new Vec3(0.0D, 1.0D, 0.0D)));
            check(blocks.get() == 0 && items.get() == 0
                            && entities.get() == 0 && specifics.get() == 0,
                    "RESERVED-PRESS VIOLATION: packet hooks posted interaction events while reserved"
                            + " [block=" + blocks + ", item=" + items
                            + ", entity=" + entities + ", specific=" + specifics + "]");

            releasePress(player, player);
            checkPacketSetup(player, stand, target);
            blocks.set(0); items.set(0); entities.set(0); specifics.set(0);
            sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, target, sequence);
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                    entity, false, InteractionHand.MAIN_HAND));
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                    entity, false, InteractionHand.MAIN_HAND, new Vec3(0.0D, 1.0D, 0.0D)));
            check(blocks.get() == 1 && items.get() == 1
                            && entities.get() == 1 && specifics.get() == 1,
                    "fresh press after release did not restore every packet interaction event");
            helper.succeed();
        } finally {
            NeoForge.EVENT_BUS.unregister(blockListener);
            NeoForge.EVENT_BUS.unregister(itemListener);
            NeoForge.EVENT_BUS.unregister(entityListener);
            NeoForge.EVENT_BUS.unregister(specificListener);
            entity.discard();
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void completedHoldCannotWaterFarmTrellisOrFlowerUntilRelease(
            GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(2, 1, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        BlockPos farmTarget = new BlockPos(1, 2, 2);
        BlockPos trellisTarget = new BlockPos(2, 3, 2);
        BlockPos trellisSoilTarget = trellisTarget.below();
        BlockPos flowerTarget = new BlockPos(3, 2, 2);
        helper.setBlock(farmTarget, BlockRegistry.FARMING_BLOCK.get());
        helper.setBlock(trellisSoilTarget, BlockRegistry.FARMING_BLOCK.get());
        helper.setBlock(trellisTarget, BlockRegistry.TRELLIS_BLOCK.get());
        helper.setBlock(flowerTarget, BlockRegistry.FLOWER_BLOCK.get());
        FarmingBlockEntity farm = (FarmingBlockEntity) helper.getBlockEntity(farmTarget);
        FarmingBlockEntity trellisFarm =
                (FarmingBlockEntity) helper.getBlockEntity(trellisSoilTarget);
        FlowerBlockEntity flower = (FlowerBlockEntity) helper.getBlockEntity(flowerTarget);
        farm.setHydration(0);
        trellisFarm.setHydration(0);

        ServerPlayer farmPlayer = packetPlayer(
                helper, "empty-bowl-post-hold-farm", new BlockPos(1, 2, 3));
        ServerPlayer trellisPlayer = packetPlayer(
                helper, "empty-bowl-post-hold-trellis", new BlockPos(2, 2, 3));
        ServerPlayer flowerPlayer = packetPlayer(
                helper, "empty-bowl-post-hold-flower", new BlockPos(3, 2, 3));
        FlowerRegistry flowerRegistry = FlowerRegistry.initial();
        var definition = flowerRegistry.byId(FlowerRegistry.POPPY).orElseThrow();
        var color = flowerRegistry.color(definition.fallbackColorId()).orElseThrow().color();
        check(flower.initialize(FlowerPersistentState.newlyPlanted(
                        definition,
                        color,
                        new FlowerPlantingContext(
                                FlowerSoilSnapshot.privateSoil(0, 0, 0, 0, 0),
                                new FlowerRegionProvenance("Test", FarmingClimate.TEMPERATE),
                                FarmingClimate.TEMPERATE,
                                helper.absolutePos(flowerTarget).getY(),
                                FlowerPlantingOrigin.PLAYER,
                                true),
                        Optional.of(flowerPlayer.getUUID()),
                        flowerRegistry)),
                "flower reservation control could not initialize its target");
        List<ServerPlayer> players = List.of(farmPlayer, trellisPlayer, flowerPlayer);
        players.forEach(player -> player.setNoGravity(true));
        List<BlockPos> targets = List.of(farmTarget, trellisTarget, flowerTarget);
        List<Vec3> stands = List.of(
                packetStand(helper, new BlockPos(1, 2, 3)),
                packetStand(helper, new BlockPos(2, 2, 3)),
                packetStand(helper, new BlockPos(3, 2, 3)));
        List<AtomicInteger> sequences = List.of(
                new AtomicInteger(1), new AtomicInteger(1), new AtomicInteger(1));
        for (int index = 0; index < players.size(); index++) {
            ServerPlayer player = players.get(index);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_WATER.get(), 2));
            BowlEmptyingPressRelease.markUseClickSeen(player);
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequences.get(index));
            check(player.isUsingItem(), "watering reservation control did not start emptying");
            checkPacketSetup(player, stands.get(index), helper.absolutePos(targets.get(index)));
        }
        for (int tick = 1; tick <= 136; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                for (int index = 0; index < players.size(); index++) {
                    ServerPlayer player = players.get(index);
                    tickPacketPlayer(player, stands.get(index));
                    if (currentTick % 4 == 0 && !player.isUsingItem()) {
                        checkPacketSetup(player, stands.get(index),
                                helper.absolutePos(targets.get(index)));
                        sendUseItemOnPacket(player, InteractionHand.MAIN_HAND,
                                helper.absolutePos(targets.get(index)), sequences.get(index));
                    }
                }
            });
        }
        helper.runAtTickTime(140, () -> {
            try {
                check(farm.getHydration() == 0
                                && trellisFarm.getHydration() == 0
                                && flower.hydration() == 0,
                        "RESERVED-PRESS VIOLATION: completed hold watered a farm, trellis, or flower");
                for (ServerPlayer player : players) {
                    check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get())
                                    && player.getMainHandItem().getCount() == 1
                                    && player.getInventory().countItem(
                                            ItemRegistry.EMPTY_BOWL.get()) == 1,
                            "held watering retries consumed a second bowl or changed conservation");
                }
                for (int index = 0; index < players.size(); index++) {
                    ServerPlayer player = players.get(index);
                    releasePress(player, player);
                    checkPacketSetup(player, stands.get(index),
                            helper.absolutePos(targets.get(index)));
                    sendUseItemOnPacket(player, InteractionHand.MAIN_HAND,
                            helper.absolutePos(targets.get(index)), sequences.get(index));
                }
                check(farm.getHydration() == 1
                                && trellisFarm.getHydration() == 1
                                && flower.hydration() == 1,
                        "fresh presses after release did not water every target once");
                for (ServerPlayer player : players) {
                    check(player.getInventory().countItem(ItemRegistry.BOWL_OF_WATER.get()) == 0
                                    && player.getInventory().countItem(
                                            ItemRegistry.EMPTY_BOWL.get()) == 2,
                            "fresh watering press did not return the second empty bowl");
                }
                helper.succeed();
            } finally {
                players.forEach(BowlEmptyingGameTests::disconnect);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void completedHoldCannotRefillFromStillWaterUntilRelease(GameTestHelper helper) {
        BlockPos stand = new BlockPos(2, 2, 3);
        helper.setBlock(stand.below(), Blocks.STONE);
        ServerPlayer player = packetPlayer(
                helper, "empty-bowl-post-hold-source", stand);
        player.setNoGravity(true);
        Vec3 packetStand = packetStand(helper, stand);
        AtomicInteger sequence = new AtomicInteger(1);
        BlockPos source = helper.absolutePos(PACKET_TARGET);
        helper.getLevel().setBlock(source, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        var sourceBefore = helper.getLevel().getBlockState(source);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(source));
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "still-water reservation control did not start emptying");
        checkPacketSetup(player, packetStand, source);
        for (int tick = 1; tick <= 136; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, packetStand);
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    checkPacketSetup(player, packetStand, source);
                    player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(source));
                    sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
                }
            });
        }
        helper.runAtTickTime(140, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getMainHandItem().getCount() == 1,
                        "RESERVED-PRESS VIOLATION: completed hold refilled its empty bowl from still water");
                check(helper.getLevel().getBlockState(source).equals(sourceBefore)
                                && helper.getLevel().getFluidState(source).isSource(),
                        "held post-completion retries changed the still-water source");
                releasePress(player, player);
                checkPacketSetup(player, packetStand, source);
                player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(source));
                sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
                check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get()),
                        "fresh press after release did not fill from still water");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void completedHoldCannotRefillFromWaterWellUntilRelease(GameTestHelper helper) {
        helper.setBlock(PACKET_STAND.below(), Blocks.STONE);
        ServerPlayer player = packetPlayer(helper, "empty-bowl-post-hold-well", PACKET_STAND);
        player.setNoGravity(true);
        AtomicInteger sequence = new AtomicInteger(1);
        WaterWellBlock well = BlockRegistry.WATER_WELL.get();
        Direction facing = Direction.NORTH;
        BlockPos anchor = helper.absolutePos(PACKET_TARGET);
        placeWell(helper.getLevel(), well, anchor, facing);
        DecorativeMultiblockBlock.Cell root = well.cells().stream()
                .filter(cell -> well.isRoot(well.stateFor(facing, cell)))
                .findFirst()
                .orElseThrow();
        BlockPos wellPart = well.worldPosition(anchor, facing, root);
        Vec3 wellStand = new Vec3(
                wellPart.getX() + 0.5D, wellPart.getY(), wellPart.getZ() + 2.5D);
        player.setPos(wellStand.x, wellStand.y, wellStand.z);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "Water Well reservation control did not start emptying");
        checkPacketSetup(player, wellStand, wellPart);
        for (int tick = 1; tick <= 136; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, wellStand);
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    checkPacketSetup(player, wellStand, wellPart);
                    sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, wellPart, sequence);
                }
            });
        }

        helper.runAtTickTime(140, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                                && player.getMainHandItem().getCount() == 1,
                        "RESERVED-PRESS VIOLATION: completed hold refilled its empty bowl at the Water Well");
                releasePress(player, player);
                checkPacketSetup(player, wellStand, wellPart);
                sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, wellPart, sequence);
                check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get()),
                        "fresh press after release did not fill at the Water Well");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120)
    public static void cancelledHoldCannotOpenDoorUntilRelease(GameTestHelper helper) {
        BlockPos stand = new BlockPos(2, 2, 3);
        helper.setBlock(stand.below(), Blocks.STONE);
        ServerPlayer player = packetPlayer(helper, "empty-bowl-post-cancel-door", stand);
        player.setNoGravity(true);
        Vec3 packetStand = packetStand(helper, stand);
        AtomicInteger sequence = new AtomicInteger(1);
        BlockPos door = PACKET_TARGET;
        helper.setBlock(door.below(), Blocks.STONE);
        var lower = Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.NORTH)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)
                .setValue(DoorBlock.OPEN, false)
                .setValue(DoorBlock.POWERED, false);
        helper.setBlock(door, lower);
        helper.setBlock(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "door reservation control did not start emptying");
        checkPacketSetup(player, packetStand, helper.absolutePos(door));
        for (int tick = 1; tick <= 10; tick++) {
            helper.runAtTickTime(tick, () -> tickPacketPlayer(player, packetStand));
        }
        helper.runAtTickTime(11, () -> player.connection.handleSetCarriedItem(
                new ServerboundSetCarriedItemPacket(1)));
        for (int tick = 12; tick <= 84; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, packetStand);
                if (currentTick % 4 == 0) {
                    checkPacketSetup(player, packetStand, helper.absolutePos(door));
                    sendUseItemOnPacket(player, InteractionHand.MAIN_HAND,
                            helper.absolutePos(door), sequence);
                }
            });
        }
        helper.runAtTickTime(88, () -> {
            try {
                check(!player.isUsingItem(), "slot change did not cancel the emptying hold");
                check(!helper.getBlockState(door).getValue(DoorBlock.OPEN),
                        "RESERVED-PRESS VIOLATION: cancelled hold opened the door");
                check(player.getInventory().getItem(0).is(ItemRegistry.BOWL_OF_DIRT.get()),
                        "cancelled door control changed the filled bowl");
                releasePress(player, player);
                checkPacketSetup(player, packetStand, helper.absolutePos(door));
                sendUseItemOnPacket(player, InteractionHand.MAIN_HAND,
                        helper.absolutePos(door), sequence);
                check(helper.getBlockState(door).getValue(DoorBlock.OPEN),
                        "fresh press after release did not open the door");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120)
    public static void cancelledHoldBlocksHighestPriorityDirtGatheringUntilRelease(
            GameTestHelper helper) {
        helper.setBlock(PACKET_TARGET, Blocks.DIRT);
        ServerPlayer player = packetPlayer(
                helper, "empty-bowl-post-cancel-dirt-gather", PACKET_STAND);
        player.setNoGravity(true);
        Vec3 packetStand = packetStand(helper, PACKET_STAND);
        BlockPos dirt = helper.absolutePos(PACKET_TARGET);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack shovel = ToolRegistry.createShovel(UOMetalToolMaterial.IRON, 3);
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
        player.getInventory().setItem(1, shovel);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "dirt-gather reservation control did not start emptying");
        checkPacketSetup(player, packetStand, dirt);
        for (int tick = 1; tick <= 10; tick++) {
            helper.runAtTickTime(tick, () -> tickPacketPlayer(player, packetStand));
        }
        helper.runAtTickTime(11, () -> player.connection.handleSetCarriedItem(
                new ServerboundSetCarriedItemPacket(1)));
        for (int tick = 12; tick <= 84; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, packetStand);
                if (currentTick % 4 == 0) {
                    checkPacketSetup(player, packetStand, dirt);
                    check(DirtGatheringPolicy.evaluate(
                                    helper.getLevel(), dirt, player).allowed(),
                            "TEST SETUP: dirt-gather policy rejects the packet gesture");
                    sendUseItemOnPacket(player, InteractionHand.MAIN_HAND,
                            dirt, sequence);
                }
            });
        }
        helper.runAtTickTime(88, () -> {
            try {
                check(!player.isUsingItem(), "slot change did not cancel the emptying hold");
                check(player.getInventory().countItem(ItemRegistry.DIRT.get()) == 0,
                        "RESERVED-PRESS VIOLATION: reserved press reached the earlier HIGHEST dirt-gather handler");
                check(shovel.getDamageValue() == 0,
                        "RESERVED-PRESS VIOLATION: reserved press damaged the shovel through dirt gathering");
                releasePress(player, player);
                checkPacketSetup(player, packetStand, dirt);
                check(DirtGatheringPolicy.evaluate(helper.getLevel(), dirt, player).allowed(),
                        "TEST SETUP: dirt-gather policy rejects the after-release gesture");
                sendUseItemOnPacket(player, InteractionHand.MAIN_HAND,
                        dirt, sequence);
                check(player.getInventory().countItem(ItemRegistry.DIRT.get()) == 1,
                        "fresh press after release did not gather dirt");
                check(shovel.getDamageValue() == 1,
                        "fresh dirt-gather press did not damage the shovel exactly once");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void cancelledHoldCannotPlaceGrabbyChairUntilRelease(GameTestHelper helper) {
        helper.setBlock(PACKET_TARGET, Blocks.STONE);
        ServerPlayer player = packetPlayer(helper, "empty-bowl-post-cancel-chair", PACKET_STAND);
        Vec3 stand = packetStand(helper, PACKET_STAND);
        BlockPos floor = helper.absolutePos(PACKET_TARGET);
        BlockPos chairPosition = floor.above();
        AtomicInteger sequence = new AtomicInteger(1);
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
        player.getInventory().setItem(1, new ItemStack(ItemRegistry.WOODEN_CHAIR_ITEM.get()));
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "TEST SETUP: chair control did not start emptying");
        player.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(1));
        checkPacketSetup(player, stand, floor);
        sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, floor, sequence);
        check(helper.getLevel().getBlockState(chairPosition).isAir(),
                "RESERVED-PRESS VIOLATION: cancelled hold placed a chair");
        check(player.getMainHandItem().is(ItemRegistry.WOODEN_CHAIR_ITEM.get())
                        && player.getMainHandItem().getCount() == 1,
                "RESERVED-PRESS VIOLATION: cancelled hold consumed the chair item");
        releasePress(player, player);
        checkPacketSetup(player, stand, floor);
        sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, floor, sequence);
        check(helper.getLevel().getBlockState(chairPosition).is(BlockRegistry.WOODEN_CHAIR.get()),
                "fresh press after release did not place the chair");
        check(player.getMainHandItem().isEmpty(),
                "fresh chair press did not consume exactly one chair item");
        try {
            helper.succeed();
        } finally {
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120)
    public static void completedHoldCannotGatherDirtUntilRelease(GameTestHelper helper) {
        helper.setBlock(PACKET_TARGET, Blocks.DIRT);
        ServerPlayer player = packetPlayer(helper, "empty-bowl-post-complete-dirt", PACKET_STAND);
        Vec3 stand = packetStand(helper, PACKET_STAND);
        BlockPos dirt = helper.absolutePos(PACKET_TARGET);
        AtomicInteger sequence = new AtomicInteger(1);
        ItemStack shovel = ToolRegistry.createShovel(UOMetalToolMaterial.IRON, 3);
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
        player.getInventory().setItem(1, shovel);
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "TEST SETUP: completed dirt control did not start emptying");
        for (int tick = 1; tick <= 65; tick++) {
            helper.runAtTickTime(tick, () -> tickPacketPlayer(player, stand));
        }
        helper.runAtTickTime(66, () -> {
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                    "TEST SETUP: completed dirt control did not finish the 60-tick hold");
            player.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(1));
            checkPacketSetup(player, stand, dirt);
            check(DirtGatheringPolicy.evaluate(helper.getLevel(), dirt, player).allowed(),
                    "TEST SETUP: completed dirt policy rejects the packet gesture");
            sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, dirt, sequence);
            check(player.getInventory().countItem(ItemRegistry.DIRT.get()) == 0,
                    "RESERVED-PRESS VIOLATION: completed hold gathered dirt");
            check(shovel.getDamageValue() == 0,
                    "RESERVED-PRESS VIOLATION: completed hold damaged the shovel");
            releasePress(player, player);
            checkPacketSetup(player, stand, dirt);
            sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, dirt, sequence);
            check(player.getInventory().countItem(ItemRegistry.DIRT.get()) == 1,
                    "fresh press after release did not gather dirt after completed hold");
            check(shovel.getDamageValue() == 1,
                    "fresh press after completed hold did not damage the shovel exactly once");
            try {
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void completedHoldCannotTradeWithVillagerUntilRelease(GameTestHelper helper) {
        BlockPos stand = new BlockPos(2, 2, 3);
        helper.setBlock(stand.below(), Blocks.STONE);
        ServerPlayer player = packetPlayer(helper, "empty-bowl-post-hold-villager", stand);
        player.setNoGravity(true);
        Vec3 packetStand = packetStand(helper, stand);
        Villager villager = EntityType.VILLAGER.create(helper.getLevel());
        check(villager != null, "villager reservation control could not create its target");
        BlockPos target = helper.absolutePos(PACKET_TARGET);
        villager.setPos(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D);
        villager.setNoAi(true);
        villager.getOffers().add(new MerchantOffer(
                new ItemCost(Items.EMERALD), new ItemStack(Items.BREAD), 10, 2, 0.05F));
        check(helper.getLevel().addFreshEntity(villager),
                "villager reservation control could not add its target");
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, new AtomicInteger(1));
        check(player.isUsingItem(), "villager reservation control did not start emptying");
        checkPacketSetup(player, packetStand, target);
        for (int tick = 1; tick <= 136; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, packetStand);
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    checkPacketSetup(player, packetStand, target);
                    player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                            villager, false, InteractionHand.MAIN_HAND,
                            new Vec3(0.0D, 1.0D, 0.0D)));
                    player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                            villager, false, InteractionHand.MAIN_HAND));
                }
            });
        }
        helper.runAtTickTime(140, () -> {
            try {
                check(!(player.containerMenu instanceof MerchantMenu)
                                && villager.getTradingPlayer() == null,
                        "RESERVED-PRESS VIOLATION: completed hold opened a villager trade");
                releasePress(player, player);
                checkPacketSetup(player, packetStand, target);
                player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                        villager, false, InteractionHand.MAIN_HAND));
                check(player.containerMenu instanceof MerchantMenu
                                && villager.getTradingPlayer() == player,
                        "fresh press after release did not open the villager trade");
                helper.succeed();
            } finally {
                villager.discard();
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 250)
    public static void heldPressEmptiesOnlyOneBowlFromAStack(GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-held-stack", PACKET_STAND);
        AtomicInteger sequence = new AtomicInteger(1);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.BOWL_OF_WATER.get(), 2));
        BowlEmptyingPressRelease.markUseClickSeen(player);

        checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
        check(player.isUsingItem(), "stack control did not start its first emptying hold");
        heldUseItemRetries(helper, player, helper.absolutePos(PACKET_TARGET),
                InteractionHand.MAIN_HAND, sequence, 1, 140);

        helper.runAtTickTime(145, () -> {
            check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get())
                            && player.getMainHandItem().getCount() == 1,
                    "one held press emptied more than one bowl from the stack");
            check(player.getOffhandItem().isEmpty(),
                    "first stacked-bowl output unexpectedly occupied the opposite hand");
            check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 1,
                    "first stacked-bowl hold did not return exactly one empty bowl");
            check(!player.isUsingItem(),
                    "held retries started another stacked-bowl hold in the same press");

            releasePress(player, player);
            if (!player.getOffhandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            }
            checkPacketSetup(helper, player, helper.absolutePos(PACKET_TARGET));
            sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
            check(player.isUsingItem(),
                    "fresh press did not start the second stacked-bowl hold");
        });
        tickPlayer(helper, player, helper.absolutePos(PACKET_TARGET), 146, 211);
        helper.runAtTickTime(216, () -> {
            try {
                check(player.getInventory().countItem(ItemRegistry.BOWL_OF_WATER.get()) == 0,
                        "fresh press left the second filled bowl unchanged");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 2,
                        "two fresh holds did not conserve exactly two empty bowls");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void fastRejectedClickReleaseClearsBothLatchesAndNextPressEmpties(
            GameTestHelper helper) {
        ServerPlayer clientPlayer = player(helper, "empty-bowl-fast-click-client");
        ServerPlayer serverPlayer = player(helper, "empty-bowl-fast-click-server");
        ItemStack filledBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        serverPlayer.setItemInHand(InteractionHand.MAIN_HAND, filledBowl);
        BowlEmptyingPressRelease.markUseClickSeen(clientPlayer);
        BowlEmptyingPressState.reject(clientPlayer);
        BowlEmptyingPressState.reject(serverPlayer);
        AtomicBoolean releasePayloadHandled = new AtomicBoolean();

        // The click began and ended between client-tick samples, so the first sample is key-up.
        boolean released = BowlEmptyingPressRelease.process(
                false,
                clientPlayer,
                () -> {
                    releasePayloadHandled.set(true);
                    BowlEmptyingPressNetwork.handleRelease(
                            BowlEmptyingPressNetwork.ReleasePayload.INSTANCE, serverPlayer);
                });
        check(released && releasePayloadHandled.get(),
                "the key-up sample did not run the release payload's server handler");
        check(!BowlEmptyingPressState.isRejected(clientPlayer),
                "the key-up sample left the client rejection latch set");
        check(!BowlEmptyingPressState.isRejected(serverPlayer),
                "the release payload handler left the server rejection latch set");

        start(serverPlayer);
        check(serverPlayer.isUsingItem(),
                "the first fresh press after the fast click did not start emptying");
        tickThrough(helper, serverPlayer, 65);
        helper.runAtTickTime(70, () -> {
            try {
                check(serverPlayer.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()),
                        "the first fresh press after the fast click did not empty the bowl");
                helper.succeed();
            } finally {
                disconnect(clientPlayer);
                disconnect(serverPlayer);
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void occupyingOppositeHandMidHoldCancelsWithoutConversion(
            GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-mid-hold-offhand");
        ItemStack original = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        ItemStack interruption = new ItemStack(Items.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        start(player);
        tickThrough(helper, player, 65);
        helper.runAtTickTime(20, () -> player.setItemInHand(InteractionHand.OFF_HAND, interruption));
        helper.runAtTickTime(70, () -> {
            try {
                check(!player.isUsingItem(), "occupied opposite hand did not cancel the hold");
                check(player.getMainHandItem() == original && original.getCount() == 1,
                        "opposite-hand interruption changed the filled bowl");
                check(player.getOffhandItem() == interruption,
                        "opposite-hand interruption changed the occupying item");
                check(player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get()) == 0,
                        "opposite-hand interruption returned an empty bowl");
                helper.succeed();
            } finally {
                disconnect(player);
            }
        });
    }

    @GameTest(template = TEMPLATE)
    public static void trellisWateringKeepsPrecedenceWithoutStartingAHold(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-trellis");
        try {
            helper.setBlock(TARGET, BlockRegistry.FARMING_BLOCK.get());
            helper.setBlock(TARGET.above(), BlockRegistry.TRELLIS_BLOCK.get());
            FarmingBlockEntity soil = (FarmingBlockEntity) helper.getBlockEntity(TARGET);
            soil.setHydration(0);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_WATER.get()));

            InteractionResult result = useOn(helper, player, TARGET.above());

            check(result.consumesAction(), "trellis watering did not consume the interaction");
            check(soil.getHydration() == 1, "trellis watering did not hydrate its farm");
            check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                            && player.getMainHandItem().getCount() == 1,
                    "trellis watering did not return exactly one empty bowl");
            check(player.getInventory().countItem(ItemRegistry.BOWL_OF_WATER.get()) == 0,
                    "trellis watering retained a bowl of water");
            check(!player.isUsingItem(), "trellis watering started an emptying hold");
            helper.succeed();
        } finally {
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 70)
    public static void activeHoldBlocksFoodConsumptionAndEffects(GameTestHelper helper) {
        ServerPlayer blocked = player(helper, "empty-bowl-food-block");
        ServerPlayer control = player(helper, "empty-bowl-food-control");
        ItemStack filledBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        ItemStack blockedFood = new ItemStack(Items.GOLDEN_APPLE);
        blocked.getFoodData().setFoodLevel(10);
        control.getFoodData().setFoodLevel(10);
        blocked.removeAllEffects();
        control.removeAllEffects();
        blocked.setItemInHand(InteractionHand.MAIN_HAND, filledBowl);
        start(blocked);
        check(blocked.isUsingItem(), "food guard control did not start an emptying hold");

        blocked.setItemInHand(InteractionHand.OFF_HAND, blockedFood);
        InteractionResult blockedResult = blocked.gameMode.useItem(
                blocked, blocked.level(), blockedFood, InteractionHand.OFF_HAND);
        check(blockedResult.consumesAction(), "active hold did not own the food attempt");
        check(blocked.isUsingItem() && blocked.getUsedItemHand() == InteractionHand.MAIN_HAND,
                "food attempt replaced the active emptying hold");

        control.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
        useItem(control, InteractionHand.MAIN_HAND);
        check(control.isUsingItem(), "food control could not start eating");
        for (int tick = 1; tick <= 40; tick++) {
            helper.runAtTickTime(tick, blocked::doTick);
            helper.runAtTickTime(tick, control::doTick);
        }
        helper.runAtTickTime(45, () -> {
            try {
                check(blocked.getOffhandItem() == blockedFood && blockedFood.getCount() == 1,
                        "active hold consumed the attempted food");
                check(!blocked.hasEffect(MobEffects.REGENERATION)
                                && !blocked.hasEffect(MobEffects.ABSORPTION),
                        "active hold allowed the attempted food effects");
                check(blocked.getFoodData().getFoodLevel() == 10,
                        "active hold applied the attempted food nutrition");
                check(blocked.getMainHandItem() == filledBowl && filledBowl.getCount() == 1,
                        "blocked food attempt changed the filled bowl");
                check(control.getMainHandItem().isEmpty(),
                        "food control did not consume the golden apple");
                check(control.hasEffect(MobEffects.REGENERATION)
                                && control.hasEffect(MobEffects.ABSORPTION),
                        "food control did not apply the golden-apple effects");
                check(control.getFoodData().getFoodLevel() > 10,
                        "food control did not apply nutrition");
                helper.succeed();
            } finally {
                disconnect(blocked);
                disconnect(control);
            }
        });
    }

    @GameTest(template = TEMPLATE)
    public static void activeHoldBlocksFillingAnotherEmptyBowl(GameTestHelper helper) {
        ServerPlayer blocked = player(helper, "empty-bowl-fill-block");
        ServerPlayer control = player(helper, "empty-bowl-fill-control");
        BlockPos source = helper.absolutePos(TARGET);
        helper.setBlock(TARGET, Blocks.WATER);
        var sourceBefore = helper.getLevel().getBlockState(source);
        ItemStack filledBowl = new ItemStack(ItemRegistry.BOWL_OF_DIRT.get());
        ItemStack emptyBowl = new ItemStack(ItemRegistry.EMPTY_BOWL.get());
        blocked.setItemInHand(InteractionHand.MAIN_HAND, filledBowl);
        start(blocked);
        check(blocked.isUsingItem(), "fill guard control did not start an emptying hold");

        blocked.setItemInHand(InteractionHand.OFF_HAND, emptyBowl);
        blocked.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(source));
        InteractionResult blockedResult = blocked.gameMode.useItem(
                blocked, blocked.level(), emptyBowl, InteractionHand.OFF_HAND);
        check(blockedResult.consumesAction(), "active hold did not own the bowl-fill attempt");
        check(blocked.isUsingItem() && blocked.getUsedItemHand() == InteractionHand.MAIN_HAND,
                "bowl-fill attempt replaced the active emptying hold");
        check(blocked.getOffhandItem() == emptyBowl && emptyBowl.getCount() == 1,
                "active hold filled or consumed the other empty bowl");
        check(blocked.getMainHandItem() == filledBowl && filledBowl.getCount() == 1,
                "blocked bowl-fill attempt changed the filled bowl");
        check(helper.getLevel().getBlockState(source).equals(sourceBefore)
                        && helper.getLevel().getFluidState(source).isSource(),
                "blocked bowl-fill attempt consumed or changed the water source");

        control.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
        control.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(source));
        useItem(control, InteractionHand.MAIN_HAND);
        check(control.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get())
                        && control.getMainHandItem().getCount() == 1,
                "bowl-fill control did not produce a bowl of water");
        check(helper.getLevel().getBlockState(source).equals(sourceBefore)
                        && helper.getLevel().getFluidState(source).isSource(),
                "bowl-fill control consumed or changed the source water");
        try {
            helper.succeed();
        } finally {
            disconnect(blocked);
            disconnect(control);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void activeHoldBlocksRecipesWateringAndBlockActivation(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-active-guard");
        try {
            ItemStack water = new ItemStack(ItemRegistry.BOWL_OF_WATER.get());
            ItemStack fertileDirt = new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, water);
            start(player);
            check(player.isUsingItem(), "guard control did not start an emptying hold");

            player.setItemInHand(InteractionHand.OFF_HAND, fertileDirt);
            useItem(player, InteractionHand.MAIN_HAND);
            check(player.getMainHandItem() == water && player.getOffhandItem() == fertileDirt,
                    "active hold allowed the final mix");
            check(player.getInventory().countItem(ItemRegistry.FERTILIZED_DIRT.get()) == 0,
                    "active hold produced final-mix output");
            player.doTick();
            check(!player.isUsingItem(),
                    "occupying the opposite hand did not cancel the original hold");

            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            BowlEmptyingPressState.release(player);
            start(player);
            check(player.isUsingItem(), "guard control did not restart with an empty offhand");
            helper.setBlock(TARGET, BlockRegistry.FARMING_BLOCK.get());
            FarmingBlockEntity soil = (FarmingBlockEntity) helper.getBlockEntity(TARGET);
            soil.setHydration(0);
            useOn(helper, player, TARGET);
            check(soil.getHydration() == 0 && player.getMainHandItem() == water,
                    "active hold watered the farm");

            helper.setBlock(TARGET, Blocks.CRAFTING_TABLE);
            useOn(helper, player, TARGET);
            check(player.containerMenu == player.inventoryMenu,
                    "active hold activated a block menu");
            check(player.isUsingItem(), "blocked interactions canceled the original hold");
            helper.succeed();
        } finally {
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void recipesWateringAndBlockInteractionKeepPrecedence(GameTestHelper helper) {
        ServerPlayer player = player(helper, "empty-bowl-precedence");
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_DIRT.get()));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemRegistry.DUNG.get()));
            useItem(player, InteractionHand.MAIN_HAND);
            check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_FERTILE_DIRT.get())
                            && !player.isUsingItem(),
                    "dry preparation lost precedence to emptying");

            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get()));
            player.setItemInHand(InteractionHand.OFF_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_WATER.get()));
            useItem(player, InteractionHand.MAIN_HAND);
            check(player.getInventory().countItem(ItemRegistry.FERTILIZED_DIRT.get()) == 1
                            && !player.isUsingItem(),
                    "final mix lost precedence to emptying");

            ItemStack tub = new ItemStack(DyeItemRegistry.DYE_TUB.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tub);
            player.setItemInHand(InteractionHand.OFF_HAND,
                    new ItemStack(DyeItemRegistry.MADDER_RED.get()));
            useItem(player, InteractionHand.MAIN_HAND);
            check(DyeTubStateAccess.read(tub).pigmentId().isPresent() && !player.isUsingItem(),
                    "dye-tub recipe started an item hold");

            helper.setBlock(TARGET, BlockRegistry.FARMING_BLOCK.get());
            FarmingBlockEntity soil = (FarmingBlockEntity) helper.getBlockEntity(TARGET);
            soil.setHydration(0);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_WATER.get()));
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            useOn(helper, player, TARGET);
            check(soil.getHydration() == 1
                            && player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())
                            && !player.isUsingItem(),
                    "watering lost precedence to emptying");

            helper.setBlock(TARGET, Blocks.CRAFTING_TABLE);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ItemRegistry.BOWL_OF_WATER.get()));
            useOn(helper, player, TARGET);
            check(player.getMainHandItem().is(ItemRegistry.BOWL_OF_WATER.get())
                            && !player.isUsingItem(),
                    "a consuming block interaction started an emptying hold");
            helper.succeed();
        } finally {
            disconnect(player);
        }
    }

    @GameTest(template = TEMPLATE, batch = "bowl_emptying_quest_actions", timeoutTicks = 100)
    public static void completedEmptyingReportsNoQuestAction(GameTestHelper helper) {
        ServerPlayer player = packetPlayer(helper, "empty-bowl-no-action", STAND);
        Vec3 packetStand = packetStand(helper, STAND);
        QuestActionTestSupport.RecordingRails rails = QuestActionTestSupport.install(
                helper.getLevel().getServer(), QuestActionTestSupport.Answer.IRRELEVANT);
        QuestActionTestSupport.subscribeToEveryAction(player);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ItemRegistry.BOWL_OF_FERTILE_DIRT.get()));
        BowlEmptyingPressRelease.markUseClickSeen(player);
        sendUseItemPacket(player, InteractionHand.MAIN_HAND, new AtomicInteger(1));
        checkPacketSetup(player, packetStand, helper.absolutePos(STAND));
        tickPacketThrough(helper, player, packetStand, 65);
        helper.runAtTickTime(65, () -> {
            try {
                check(player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()),
                        "quest-action control did not complete emptying: " + useState(player));
                check(rails.count() == 0, "emptying reported a quest action");
                for (QuestAction action : List.of(QuestAction.BOWL_PREPARE,
                        QuestAction.BOWL_WATER_FILL, QuestAction.FERTILE_DIRT_MIX,
                        QuestAction.WATER_CONTAINER_FILL)) {
                    check(rails.forAction(action).isEmpty(),
                            "emptying reported " + action.wireName());
                }
                helper.succeed();
            } finally {
                QuestActionTestSupport.disconnect(player);
                QuestActionTestSupport.uninstall(helper.getLevel().getServer());
            }
        });
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = ManagedResourceTestPlayers.survival(helper.getLevel(), name);
        player.getInventory().clearContent();
        BlockPos stand = helper.absolutePos(STAND);
        player.setPos(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D);
        return player;
    }

    private static ServerPlayer packetPlayer(
            GameTestHelper helper, String name, BlockPos relativeStand) {
        ServerPlayer player = ManagedResourceTestPlayers.survival(helper.getLevel(), name);
        player.getInventory().clearContent();
        player.setGameMode(GameType.ADVENTURE);
        BlockPos stand = helper.absolutePos(relativeStand);
        player.connection.teleport(
                stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D, 0.0F, 0.0F);
        acknowledgePendingTeleport(player);
        return player;
    }

    private static Field privateField(Class owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static boolean awaitingTeleport(ServerPlayer player) {
        try {
            return Objects.nonNull(AWAITING_POSITION.get(player.connection));
        } catch (IllegalAccessException exception) {
            throw new GameTestAssertException("TEST SETUP: could not inspect pending teleport state");
        }
    }

    private static void acknowledgePendingTeleport(ServerPlayer player) {
        if (!awaitingTeleport(player)) {
            return;
        }
        try {
            int teleportId = AWAITING_TELEPORT.getInt(player.connection);
            player.connection.handleAcceptTeleportPacket(
                    new ServerboundAcceptTeleportationPacket(teleportId));
        } catch (IllegalAccessException exception) {
            throw new GameTestAssertException("TEST SETUP: could not acknowledge pending teleport");
        }
    }

    private static Vec3 packetStand(GameTestHelper helper, BlockPos relativeStand) {
        BlockPos stand = helper.absolutePos(relativeStand);
        return new Vec3(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D);
    }

    private static void tickPacketPlayer(ServerPlayer player, Vec3 stand) {
        player.doTick();
        acknowledgePendingTeleport(player);
        player.setPos(stand.x, stand.y, stand.z);
        player.setGameMode(GameType.ADVENTURE);
    }

    private static void checkPacketSetup(ServerPlayer player, Vec3 stand, BlockPos target) {
        check(player.position().distanceToSqr(stand) < 0.01D,
                "TEST SETUP: packet player left its stand");
        check(!awaitingTeleport(player),
                "TEST SETUP: packet player has an unacknowledged teleport");
        check(player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE,
                "TEST SETUP: packet player is not in Adventure mode");
        check(player.canInteractWithBlock(target, 0.0D),
                "TEST SETUP: packet target is out of reach");
        check(player.level().mayInteract(player, target),
                "TEST SETUP: world policy rejects the packet target");
    }

    private static void checkPacketSetup(
            GameTestHelper helper, ServerPlayer player, BlockPos target) {
        checkPacketSetup(player, packetStand(helper, PACKET_STAND), target);
    }

    private static TrackedPlayer trackedPlayer(GameTestHelper helper, String name) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        BlockPos stand = helper.absolutePos(STAND);
        player.setPos(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D);
        return new TrackedPlayer(player, channel);
    }

    private static void start(ServerPlayer player) {
        useItem(player, InteractionHand.MAIN_HAND);
    }

    private static void useItem(ServerPlayer player, InteractionHand hand) {
        player.gameMode.useItem(player, player.level(), player.getItemInHand(hand), hand);
    }

    private static void sendUseItemPacket(
            ServerPlayer player, InteractionHand hand, AtomicInteger sequence) {
        player.connection.handleUseItem(new ServerboundUseItemPacket(
                hand, sequence.getAndIncrement(), player.getYRot(), player.getXRot()));
    }

    private static void sendUseItemOnPacket(
            ServerPlayer player,
            InteractionHand hand,
            BlockPos target,
            AtomicInteger sequence) {
        BlockHitResult hit = new BlockHitResult(
                Vec3.atCenterOf(target), Direction.UP, target, false);
        player.connection.handleUseItemOn(
                new ServerboundUseItemOnPacket(hand, hit, sequence.getAndIncrement()));
    }

    private static void heldUseItemRetries(
            GameTestHelper helper,
            ServerPlayer player,
            BlockPos target,
            InteractionHand hand,
            AtomicInteger sequence,
            int firstTick,
            int lastTick) {
        Vec3 stand = packetStand(helper, PACKET_STAND);
        for (int tick = firstTick; tick <= lastTick; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, stand);
                checkPacketSetup(player, stand, target);
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    sendUseItemPacket(player, hand, sequence);
                }
            });
        }
    }

    private static void heldWellRetries(
            GameTestHelper helper,
            ServerPlayer player,
            BlockPos wellPart,
            AtomicInteger sequence,
            int firstTick,
            int lastTick) {
        Vec3 stand = packetStand(helper, PACKET_STAND);
        for (int tick = firstTick; tick <= lastTick; tick++) {
            int currentTick = tick;
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, stand);
                checkPacketSetup(player, stand, wellPart);
                if (currentTick % 4 == 0 && !player.isUsingItem()) {
                    sendUseItemOnPacket(player, InteractionHand.MAIN_HAND, wellPart, sequence);
                    if (!player.isUsingItem()) {
                        sendUseItemPacket(player, InteractionHand.MAIN_HAND, sequence);
                    }
                }
            });
        }
    }

    private static void tickPlayer(
            GameTestHelper helper,
            ServerPlayer player,
            BlockPos target,
            int firstTick,
            int lastTick) {
        Vec3 stand = packetStand(helper, PACKET_STAND);
        for (int tick = firstTick; tick <= lastTick; tick++) {
            helper.runAtTickTime(tick, () -> {
                tickPacketPlayer(player, stand);
                checkPacketSetup(player, stand, target);
            });
        }
    }

    private static void releasePress(ServerPlayer clientPlayer, ServerPlayer serverPlayer) {
        boolean released = BowlEmptyingPressRelease.process(
                false,
                clientPlayer,
                () -> BowlEmptyingPressNetwork.handleRelease(
                        BowlEmptyingPressNetwork.ReleasePayload.INSTANCE, serverPlayer));
        check(released, "normal use-key release did not send the release payload");
        check(!BowlEmptyingPressState.isRejected(serverPlayer),
                "release payload did not clear the server press latch");
    }

    private static void useBothHandsLikeVanilla(ServerPlayer player) {
        if (!player.gameMode.useItem(
                        player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND)
                .consumesAction()) {
            player.gameMode.useItem(
                    player, player.level(), player.getOffhandItem(), InteractionHand.OFF_HAND);
        }
    }

    private static void useBlockLikeVanilla(
            GameTestHelper helper, ServerPlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.gameMode.useItemOn(player, helper.getLevel(), stack, hand, hit)
                    .consumesAction()) {
                return;
            }
            if (!stack.isEmpty()
                    && player.gameMode.useItem(player, player.level(), stack, hand).consumesAction()) {
                return;
            }
        }
    }

    private static InteractionResult useOn(
            GameTestHelper helper, ServerPlayer player, BlockPos relative) {
        return useOn(helper, player, relative, InteractionHand.MAIN_HAND);
    }

    private static InteractionResult useOn(
            GameTestHelper helper,
            ServerPlayer player,
            BlockPos relative,
            InteractionHand hand) {
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return player.gameMode.useItemOn(
                player, helper.getLevel(), player.getItemInHand(hand), hand, hit);
    }

    private static void placeWell(
            ServerLevel level, WaterWellBlock well, BlockPos anchor, Direction facing) {
        well.duringMutation(() -> {
            for (DecorativeMultiblockBlock.Cell cell : well.cells()) {
                level.setBlock(
                        well.worldPosition(anchor, facing, cell),
                        well.stateFor(facing, cell),
                        Block.UPDATE_ALL);
            }
            return null;
        });
    }

    /** The harness does not advance embedded players through the living-entity tick path. */
    private static void tickThrough(GameTestHelper helper, ServerPlayer player, int lastTick) {
        for (int tick = 1; tick <= lastTick; tick++) {
            helper.runAtTickTime(tick, player::doTick);
        }
    }

    private static void tickPacketThrough(
            GameTestHelper helper, ServerPlayer player, Vec3 stand, int lastTick) {
        for (int tick = 1; tick <= lastTick; tick++) {
            helper.runAtTickTime(tick, () -> tickPacketPlayer(player, stand));
        }
    }

    private static void disconnect(ServerPlayer player) {
        if (player.server.getPlayerList().getPlayer(player.getUUID()) != null) {
            player.server.getPlayerList().remove(player);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    private static String useState(ServerPlayer player) {
        return "hand=" + player.getMainHandItem()
                + ", using=" + player.isUsingItem()
                + ", remaining=" + player.getUseItemRemainingTicks();
    }

    private record TrackedPlayer(ServerPlayer player, EmbeddedChannel channel) {
        List<String> translationKeys() {
            channel.flushOutbound();
            List<String> keys = new ArrayList<>();
            Object message;
            while ((message = channel.outboundMessages().poll()) != null) {
                collectTranslationKeys(message, keys);
            }
            return keys;
        }

        private static void collectTranslationKeys(Object message, List<String> keys) {
            if (message instanceof ClientboundBundlePacket bundle) {
                for (Packet<?> packet : bundle.subPackets()) {
                    collectTranslationKeys(packet, keys);
                }
            } else if (message instanceof ClientboundSystemChatPacket chat
                    && chat.content().getContents() instanceof TranslatableContents text) {
                keys.add(text.getKey());
            }
        }
    }
}
