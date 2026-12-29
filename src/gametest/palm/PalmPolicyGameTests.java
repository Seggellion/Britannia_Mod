package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.client.RegionCache;
import com.seggellion.britannia_mod.gametest.ManagedResourceTestPlayers;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.resource.extraction.ExtractionToolPredicates;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.util.RegionData;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_palm_tier1")
@PrefixGameTestTemplate(false)
public final class PalmPolicyGameTests {
    @GameTest(template="appliance_empty", timeoutTicks=3000, skyAccess=true, batch="palm-fidelity")
    public static void standingEstablishmentCreditsOfflineOriginalPlanter(GameTestHelper h) {
        var level=h.getLevel();
        var world=PalmWorld.get(level);
        var species=PalmSpecies.FISHTAIL;
        var root=h.absolutePos(new BlockPos(3,3,3)).atY(228);
        level.getChunk(root);
        level.setBlock(root.below(),Blocks.DIRT.defaultBlockState(),Block.UPDATE_ALL);
        var water=root.below().east(2);
        level.setBlock(water.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
        for (var dir:Direction.Plane.HORIZONTAL) level.setBlock(water.relative(dir),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
        level.setBlock(water,Blocks.WATER.defaultBlockState(),Block.UPDATE_ALL);

        var original=UUID.fromString("8bc0b81c-4fdc-48c8-a4b7-f520f344ab46");
        var other=UUID.fromString("953e1848-c5f3-45c4-8ee9-06b6321a54a3");
        var planter=ManagedResourceTestPlayers.survival(level,"PalmPlanter",original);
        planter.setGameMode(GameType.ADVENTURE);
        planter.setPos(root.getX()+.5,root.getY(),root.getZ()-1.5);
        planter.setOldPosAndRot();
        var seeds=new ItemStack(PalmBlocks.sapling(species));
        planter.setItemInHand(InteractionHand.MAIN_HAND,seeds);
        var soil=root.below();
        var coldRoot=root.east(7);
        level.getChunk(coldRoot);
        level.setBlock(coldRoot.below(),Blocks.DIRT.defaultBlockState(),Block.UPDATE_ALL);
        var coldSoil=coldRoot.below();
        var coldRegion=new RegionData("ineligible fixture","Ice",coldSoil.getX(),coldSoil.getX(),
                coldSoil.getY(),coldSoil.getY(),coldSoil.getZ(),coldSoil.getZ(),List.of());
        var suitableRegion=new RegionData("award fixture","Tropical",soil.getX(),soil.getX(),soil.getY(),
                soil.getY(),soil.getZ(),soil.getZ(),List.of());
        RegionCache.update(List.of(coldRegion,suitableRegion));
        planter.gameMode.useItemOn(planter,level,seeds,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atBottomCenterOf(root),Direction.UP,soil,false));
        var tree=world.root(root);
        h.assertTrue(tree!=null && seeds.isEmpty() && tree.planter.equals(original),"Adventure use must plant with original identity");

        planter.setPos(coldRoot.getX()+.5,coldRoot.getY(),coldRoot.getZ()-1.5);
        planter.setOldPosAndRot();
        var coldSeeds=new ItemStack(PalmBlocks.sapling(species));
        planter.setItemInHand(InteractionHand.MAIN_HAND,coldSeeds);
        planter.gameMode.useItemOn(planter,level,coldSeeds,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atBottomCenterOf(coldRoot),Direction.UP,coldSoil,false));
        var ineligible=world.root(coldRoot);
        h.assertTrue(ineligible!=null && !tree.id.equals(ineligible.id) && coldSeeds.isEmpty(),
                "the cold site must contain a separate planting from Adventure");
        PalmGrowth.tick(level,coldRoot);
        h.assertTrue(ineligible.form==0 && ineligible.eligibleTicks==0
                && world.save(new CompoundTag(),level.registryAccess()).getList("PendingEstablishmentAwards",10).isEmpty(),
                "ineligible climate must queue no reward");
        for (int form=1;form<=2;form++) {
            tree.eligibleTicks=species.ticksForForm(form)-PalmGrowth.SAMPLE_TICKS;
            PalmGrowth.tick(level,root);
            h.assertTrue(tree.form==form,"eligible threshold must advance planting");
        }
        var saved=world.save(new CompoundTag(),level.registryAccess());
        var pending=saved.getList("PendingEstablishmentAwards",10);
        h.assertTrue(pending.size()==1 && pending.getCompound(0).getUUID("Planter").equals(original)
                && pending.getCompound(0).getUUID("Identity").equals(tree.id),"establishment must queue original planter");
        var replay=PalmWorld.load(saved.copy(),level.registryAccess()).beginEstablishmentDelivery(level.getGameTime());
        h.assertTrue(replay!=null && replay.planting().equals(tree.id) && replay.planter().equals(original),"saved outbox must round trip");
        saved.remove("PendingEstablishmentAwards");
        h.assertTrue(PalmWorld.load(saved,level.registryAccess()).beginEstablishmentDelivery(level.getGameTime())==null,
                "historical establishment rows must not create a pending award");

        level.getServer().getPlayerList().remove(planter);
        h.assertTrue(level.getServer().getPlayerList().getPlayer(original)==null,"planter must be offline before delivery");
        level.getDataStorage().save();
        try {
            java.nio.file.Files.copy(PalmWorld.savedPath(level),java.nio.file.Path.of("queued-palms.dat"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException error) {
            throw new IllegalStateException("fixture could not retain the restart checkpoint",error);
        }
        ServerAuthRegistry.installForGameTesting(level.getServer(),ServerCredentials.forGameTesting(
                URI.create("http://127.0.0.1:55612"),null,"Palm Fidelity Test Shard"));
        System.out.printf("PALM_FIDELITY queued=%s planter=%s later_actor=%s offline=true%n",tree.id,original,other);
        h.succeedWhen(()->{
            var data=world.save(new CompoundTag(),level.registryAccess());
            h.assertTrue(data.getList("PendingEstablishmentAwards",10).isEmpty(),"await real Rails acknowledgement");
            h.assertTrue(world.root(root)==tree && level.getBlockState(root).equals(tree.cells.get(root)),
                    "the owner-approved +1/+1 award is triggered while the established palm stands");
            h.assertTrue(level.getServer().getPlayerList().getPlayer(original)==null,"the original planter stayed offline");
            PalmGrowth.tick(level,coldRoot);
            h.assertTrue(world.root(coldRoot)==ineligible && ineligible.form==0 && ineligible.eligibleTicks==0
                    && !data.getList("PendingEstablishmentAwards",10).stream().anyMatch(award -> ((CompoundTag)award).getUUID("Identity").equals(ineligible.id)),
                    "the separate ineligible planting still has no establishment award");
            System.out.printf("PALM_POLICY ineligible=%s planter=%s form=%s eligible_ticks=%s%n",
                    ineligible.id,original,ineligible.form,ineligible.eligibleTicks);
            System.out.printf("PALM_POLICY standing_acknowledged=%s planter=%s form=%s root=%s%n",tree.id,original,tree.form,root);
            level.getDataStorage().save();
            var cutter=ManagedResourceTestPlayers.survival(level,"PalmLaterActor",other);
            cutter.setGameMode(GameType.ADVENTURE);
            cutter.setPos(root.getX()+.5,root.getY(),root.getZ()-1.5);
            cutter.setOldPosAndRot();
            var axe=new ItemStack(ItemRegistry.TWO_HANDED_AXE.get());
            axe.set(DataComponents.CAN_BREAK,ExtractionToolPredicates.predicateFor(axe));
            cutter.setItemInHand(InteractionHand.MAIN_HAND,axe);
            cutter.gameMode.destroyBlock(root);
            h.assertTrue(world.root(root)==null,"later Adventure actor must complete the axe cut");
            h.assertTrue(world.save(new CompoundTag(),level.registryAccess()).getList("PendingEstablishmentAwards",10).isEmpty(),
                    "the later actor must never create a second establishment award");
            System.out.printf("PALM_POLICY later_felling=%s actor=%s pending=0%n",tree.id,other);
        });
    }

    @GameTest(template="appliance_empty", timeoutTicks=120, batch="palm-history")
    public static void historicalGalleryAndM8RecorderNeverQueueRetroactiveAwards(GameTestHelper h) throws java.io.IOException {
        var registry=h.getLevel().registryAccess();
        var originalIds=new java.util.HashSet<UUID>();
        for (var file : List.of("historical-gallery.dat","historical-established.dat")) {
            var archived=net.minecraft.nbt.NbtIo.readCompressed(java.nio.file.Path.of(file),
                net.minecraft.nbt.NbtAccounter.unlimitedHeap()).getCompound("data");
            var past=archived.getList("Establishments",10);
            h.assertTrue(archived.getList("PendingEstablishmentAwards",10).isEmpty(),"historical input must be the pre-award schema");
            var loaded=PalmWorld.load(archived,registry);
            var save=loaded.save(new CompoundTag(),registry);
            h.assertTrue(past.equals(save.getList("Establishments",10)),"existing recorder-only history must survive unchanged");
            h.assertTrue(save.getList("PendingEstablishmentAwards",10).isEmpty()
                    && loaded.beginEstablishmentDelivery(h.getLevel().getGameTime())==null,
                    "owner policy forbids a retroactive send when loading old records");
            if (file.equals("historical-gallery.dat")) {
                int claims=save.getList("Trees",10).stream().mapToInt(t->((CompoundTag)t).getList("Cells",10).size()).sum();
                h.assertTrue(save.getList("Trees",10).size()==192 && claims==1913,
                    "the qualified gallery must reopen with every planting and claim");
                for (var record : past) originalIds.add(((CompoundTag)record).getUUID("Identity"));
            } else {
                long qualificationRows=past.stream().map(t->((CompoundTag)t).getUUID("Identity"))
                    .filter(id->!originalIds.contains(id)).count();
                h.assertTrue(qualificationRows==30,"the historical M8 growth fixture must supply its 30 added recorder flags");
            }
            System.out.printf("PALM_POLICY historical=%s plantings=%d recorder=%d queued=0%n",
                file,save.getList("Trees",10).size(),past.size());
        }
        h.succeed();
    }

}
