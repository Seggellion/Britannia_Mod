package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.Grain;
import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.farming.CropRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.skill.SkillManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class GrainHarvestGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private static final BlockPos P = new BlockPos(3, 2, 3);

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void existingSoilReadinessFailureAndToolCostsRemainIntact(GameTestHelper h) {
        GameplayHarvestGameTests.everySoilSpeciesRefusesBelowThresholdAndChargesSuccessOrDestructiveFailureOnce(h);
    }

    @GameTest(template = TEMPLATE)
    public static void existingOwnershipAndCreativeBoundaryRemainsIntact(GameTestHelper h) {
        GameplayHarvestGameTests.wrongToolImmaturityForeignOwnerAndCreativeCostsUseLiveSoil(h);
    }

    @GameTest(template = TEMPLATE)
    public static void existingTallCropRaceAndSavedPaidFailureRemainIntact(GameTestHelper h) {
        GameplayHarvestGameTests.ordinaryTallAndTrellisDispatchSerializesTwoPlayersAndRetainsFiniteUsesAfterReload(h);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void soilSuccessFailureAndRepeatedCornSegmentConserveOneSheaf(GameTestHelper h) {
        var level = h.getLevel();
        var player = ManagedResourceTestPlayers.survival(level, "GrainHarvestContract");
        var pos = h.absolutePos(P);
        player.setPos(pos.getX()+.5, pos.getY()+1, pos.getZ()-2);
        try {
            for (String id : new String[]{"barley", "oats", "rye", "corn", "wheat"}) {
                var crop = CropRegistry.byId(id).orElseThrow();
                for (boolean success : new boolean[]{false, true}) {
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(5)).forEach(ItemEntity::discard);
                    var soil = GameplayHarvestGameTests.soil(h, crop, player);
                    SkillManager.applyConfirmedValue(player, "farming", crop.minimumFarmingSkill());
                    var tool = new ItemStack(id.equals("corn") ? ItemRegistry.SCISSORS.get() : Items.IRON_SWORD);
                    tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 3);
                    player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                    GameplayHarvestGameTests.seedOutcome(level, success);
                    FarmingBlock.tryHarvestCrop(soil, level.getBlockState(pos), level, pos, player, tool, InteractionHand.MAIN_HAND, "grain_contract");
                    int count = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(5)).stream()
                            .filter(e -> Grain.fromSheaf(e.getItem()).isPresent()).mapToInt(e -> e.getItem().getCount()).sum();
                    h.assertTrue(count == (success ? 1 : 0), "grain yield/fortune/failure: " + id);
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(5));
                    int straw = drops.stream().filter(e -> e.getItem().is(ItemRegistry.STRAW.get()))
                            .mapToInt(e -> e.getItem().getCount()).sum();
                    h.assertTrue(straw == (success && !id.equals("corn") ? 1 : 0), "straw changed: " + id);
                    int seeds = drops.stream().filter(e -> e.getItem().is(crop.seedItem().get()))
                            .mapToInt(e -> e.getItem().getCount()).sum();
                    h.assertTrue(seeds >= 0 && seeds <= (success ? 1 : 0), "seed multiplication: " + id);
                    h.assertTrue(soil.getRemainingFertileHarvests() == 4 && !soil.isMature(), "failure lifecycle changed: " + id);
                    if (id.equals("wheat") && success) {
                        var wheat = drops.stream().map(ItemEntity::getItem)
                                .filter(s -> Grain.fromSheaf(s).orElse(null) == Grain.BRITANNIA_WHEAT).findFirst().orElseThrow();
                        var restored = ItemStack.parse(level.registryAccess(), wheat.save(level.registryAccess())).orElseThrow();
                        h.assertTrue(ItemStack.matches(wheat, restored)
                                && Grain.fromSheaf(restored).orElse(null) == Grain.BRITANNIA_WHEAT, "saved custom wheat lost provenance");
                        h.assertTrue(restored.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents name
                                && name.getKey().equals("item.britannia_mod.britannia_wheat_sheaf"), "custom wheat presentation");
                    }
                    FarmingBlock.harvestTallCropFromSegment(level, pos.above(), player, InteractionHand.MAIN_HAND, tool);
                    int after = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(5)).stream()
                            .filter(e -> Grain.fromSheaf(e.getItem()).isPresent()).mapToInt(e -> e.getItem().getCount()).sum();
                    h.assertTrue(after == count, "repeat upper segment duplicated " + id);
                }
            }
        } finally { level.getServer().getPlayerList().remove(player); }
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void vanillaMatureWheatIsOneWithOrWithoutFortuneAndImmatureIsNoSheaf(GameTestHelper h) {
        var level = h.getLevel(); var pos = h.absolutePos(P);
        var mature = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
        for (int fortune : new int[]{0, 3}) {
            var tool = new ItemStack(Items.IRON_HOE);
            if (fortune > 0) tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), fortune);
            for (int trial = 0; trial < 32; trial++) {
                var drops = Block.getDrops(mature, level, pos, null, null, tool);
                h.assertTrue(drops.stream().filter(s -> s.is(Items.WHEAT)).mapToInt(ItemStack::getCount).sum() == 1, "vanilla wheat quantity changed");
                h.assertTrue(drops.stream().filter(s -> s.is(Items.WHEAT)).allMatch(s -> Grain.fromSheaf(s).orElse(null) == Grain.WHEAT
                        && s.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents name
                        && name.getKey().equals("item.britannia_mod.wheat_sheaf")), "vanilla wheat identity/name");
            }
        }
        var named=new ItemStack(Items.WHEAT);named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Owner's wheat"));
        h.assertTrue(named.getHoverName().getString().equals("Owner's wheat"),"anvil name was replaced");
        h.assertTrue(Block.getDrops(Blocks.WHEAT.defaultBlockState(), level, pos, null).stream().noneMatch(s -> s.is(Items.WHEAT)), "immature wheat emitted sheaf");
        h.succeed();
    }
}
