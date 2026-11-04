package com.seggellion.britannia_mod.gametest;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Narrow native mill scene in the existing Appliance disposable-world convention; excluded from jars. */
@EventBusSubscriber(modid="britannia_mod")
public final class GrainMillVisualFixture {
    private static final List<Direction> FACINGS=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
    private GrainMillVisualFixture() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("grainfixture").requires(s->s.hasPermission(2))
            .then(Commands.literal("prepare").executes(c->run(c.getSource().getPlayerOrException(),"prepare",0,"")))
            .then(Commands.literal("view").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                .then(Commands.argument("view",StringArgumentType.word()).executes(c->run(c.getSource().getPlayerOrException(),"view",
                    IntegerArgumentType.getInteger(c,"slot"),StringArgumentType.getString(c,"view"))))))
            .then(Commands.literal("fill").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                .then(Commands.argument("count",IntegerArgumentType.integer(0,40)).executes(c->run(c.getSource().getPlayerOrException(),"fill",
                    IntegerArgumentType.getInteger(c,"slot"),Integer.toString(IntegerArgumentType.getInteger(c,"count")))))))
            .then(Commands.literal("mode").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                .executes(c->run(c.getSource().getPlayerOrException(),"mode",IntegerArgumentType.getInteger(c,"slot"),""))))
            .then(Commands.literal("observe").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                .executes(c->run(c.getSource().getPlayerOrException(),"observe",IntegerArgumentType.getInteger(c,"slot"),""))))
            .then(Commands.literal("arm").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                .then(Commands.literal("crank").executes(c->run(c.getSource().getPlayerOrException(),"arm",IntegerArgumentType.getInteger(c,"slot"),"crank"))))));
    }
    private static int run(ServerPlayer player,String action,int slot,String argument) {
        var level=player.serverLevel();var server=level.getServer();
        boolean dedicated=Boolean.getBoolean("britannia.applianceDedicatedQualification") && server.isDedicatedServer()
                && "127.0.0.1".equals(server.getLocalIp()) && Files.isRegularFile(server.getWorldPath(LevelResource.ROOT).resolve("APPLIANCE_DISPOSABLE_TEST_WORLD"));
        if((!server.isSingleplayer() && !dedicated) || !server.getWorldData().getLevelName().startsWith("Appliance")
                || level.dimension()!=Level.OVERWORLD) {player.sendSystemMessage(Component.literal("Use an explicitly disposable Appliance qualification world."));return 0;}
        var data=level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Scene::new,Scene::load),"grain_mill_visual_fixture");
        if(data.owner!=null && !data.owner.equals(player.getUUID())) {player.sendSystemMessage(Component.literal("Only the scene owner can alter this fixture."));return 0;}
        if(action.equals("prepare")) {
            if(data.owner!=null) {registerHouses(level,data.owner);view(player,0,"oblique");return record(player,action,slot,argument);}
            // Fixed, above-terrain test volume. Refuse to overwrite any pre-existing cell or claim.
            for(int i=0;i<4;i++) {
                var root=root(i);var facing=FACINGS.get(i);
                for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) level.getChunk((root.getX()>>4)+dx,(root.getZ()>>4)+dz);
                for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++) for(int y=-1;y<=4;y++) {
                    var pos=root.offset(x,y,z);
                    if(!level.getBlockState(pos).isAir() || level.getBlockEntity(pos)!=null || MillStructures.get(level).at(pos)!=null) {
                        player.sendSystemMessage(Component.literal("Fixture requires a fresh empty scene above terrain at "+pos));return 0;
                    }
                }
            }
            data.owner=player.getUUID();data.setDirty();registerHouses(level,data.owner);
            for(int i=0;i<4;i++) {
                var root=root(i);
                for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++) level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
                player.setGameMode(GameType.ADVENTURE);player.setPos(root.getX()+.5,root.getY(),root.getZ()-3);
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));
                if(!MillService.place(player,root.below(),FACINGS.get(i))) throw new IllegalStateException("Native scene placement refused slot "+i);
            }
            view(player,0,"oblique");return record(player,action,slot,argument);
        }
        if(data.owner==null) {player.sendSystemMessage(Component.literal("Run /grainfixture prepare first."));return 0;}
        registerHouses(level,data.owner);
        var e=MillStructures.get(level).at(root(slot));
        if(e==null || !MillService.matchesAll(level,e)) {player.sendSystemMessage(Component.literal("Scene mill is unavailable."));return 0;}
        if(action.equals("view")) {view(player,slot,argument);return record(player,action,slot,argument);}
        if(action.equals("observe")) return record(player,action,slot,argument);
        if(action.equals("arm")) {
            if(!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty() || e.contents.busy()) return 0;
            player.setGameMode(GameType.ADVENTURE);
            var eye=MillGeometry.world(e.root,e.facing,new Vec3(1,1.65,-2.5));
            player.teleportTo(eye.x,eye.y-player.getEyeHeight(),eye.z);
            player.lookAt(EntityAnchorArgument.Anchor.EYES,MillGeometry.world(e.root,e.facing,new Vec3(1,.51,.27)));
            player.setOldPosAndRot();return record(player,action,slot,argument);
        }
        if(e.contents.busy() || !e.contents.output().isEmpty()) {player.sendSystemMessage(Component.literal("Finish and collect this scene mill first."));return 0;}
        if(action.equals("fill")) {
            while(!e.contents.firstInput().isEmpty()) e.contents.claimFirstInput(e.contents.firstInput());
            int count=Integer.parseInt(argument);if(count>0) e.contents.insert(new ItemStack(Items.WHEAT,count));
        } else if(action.equals("mode")) e.contents.toggle();
        MillStructures.get(level).setDirty();MillService.synchronize(level,e);
        player.sendSystemMessage(Component.literal("Mill scene "+slot+": "+e.contents.mode()+", "+e.contents.storedCount()+" inputs, fill "+e.contents.fillStage()));
        return record(player,action,slot,argument);
    }
    private static BlockPos root(int slot) {return new BlockPos(15+slot*32,79,15);}
    private static void registerHouses(ServerLevel level,UUID owner) {
        for(int i=0;i<4;i++) {
            var root=root(i);var box=new AABB(root).inflate(5);
            UUID house=UUID.nameUUIDFromBytes(("grain-mill-fixture-"+owner+"-"+i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var record=new StructureRecord(owner,box,box,house,"small","GRAIN_NATIVE_TEST",null,0,level.dimension());
            StructureRegionManager.registerStructure(record);
        }
    }
    private static void view(ServerPlayer player,int slot,String view) {
        Vec3 local=switch(view) {
            case "front"->new Vec3(1,1.65,-3);case "back"->new Vec3(1,2,6);
            case "side"->new Vec3(5,2.2,1.5);case "lever"->new Vec3(3.6,2.4,.5);
            case "inside"->new Vec3(1,5.5,1.5);case "boundary"->new Vec3(-3,4,6);
            case "edge"->new Vec3(1.55,2.3,-2.5);
            default->new Vec3(4.7,3.4,-3.2);
        };
        var camera=MillGeometry.world(root(slot),FACINGS.get(slot),local);
        var target=MillGeometry.world(root(slot),FACINGS.get(slot),view.equals("edge")?new Vec3(6.5787,2.3,1.5)
                :view.equals("lever")?MillGeometry.LEVER.getCenter():new Vec3(1,1.55,1.5));
        player.setGameMode(GameType.SPECTATOR);player.teleportTo(camera.x,camera.y-player.getEyeHeight(),camera.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES,target);player.setOldPosAndRot();
    }

    private static int record(ServerPlayer player,String action,int slot,String argument) {
        var level=player.serverLevel();var result=new com.google.gson.JsonObject();
        result.addProperty("qualification","PENDING_VISUAL_REVIEW");
        result.addProperty("world",level.getServer().getWorldData().getLevelName());
        result.addProperty("owner",player.getUUID().toString());result.addProperty("action",action+" "+slot+" "+argument);
        result.addProperty("overworldGameTime",level.getServer().overworld().getGameTime());
        var camera=new com.google.gson.JsonArray();camera.add(player.getEyePosition().x);camera.add(player.getEyePosition().y);camera.add(player.getEyePosition().z);
        result.add("eye",camera);result.addProperty("yaw",player.getYRot());result.addProperty("pitch",player.getXRot());
        var mills=new com.google.gson.JsonArray();
        for(int i=0;i<4;i++) {
            var e=MillStructures.get(level).at(root(i));var row=new com.google.gson.JsonObject();row.addProperty("slot",i);
            row.addProperty("root",root(i).toShortString());
            if(e!=null) {
                row.addProperty("installation",e.id.toString());row.addProperty("facing",e.facing.getName());
                row.addProperty("status",e.status.name());row.addProperty("mode",e.contents.mode().name());
                row.addProperty("count",e.contents.storedCount());row.addProperty("fill",e.contents.fillStage());
                row.addProperty("busy",e.contents.busy());row.addProperty("epoch",e.epoch);
                row.addProperty("outputCount",e.contents.output().getCount());
                row.addProperty("elapsed",e.contents.job().map(MillContents.Job::elapsed).orElse(0));
                row.addProperty("crossesSection",MillGeometry.crossesSection(e.root,e.facing));
            }
            mills.add(row);
        }
        result.add("mills",mills);
        try {
            var hashes=new com.google.gson.JsonObject();
            for(String resource:List.of("/assets/britannia_mod/geo/grain_mill.geo.json",
                    "/assets/britannia_mod/animations/grain_mill.animation.json","/assets/britannia_mod/textures/block/grain_mill.png",
                    "/com/seggellion/britannia_mod/mill/MillBlockEntity.class","/com/seggellion/britannia_mod/mill/MillService.class",
                    "/com/seggellion/britannia_mod/mill/client/MillRenderer.class","/com/seggellion/britannia_mod/mill/client/MillModel.class")) {
                try(var stream=GrainMillVisualFixture.class.getResourceAsStream(resource)) {
                    if(stream==null) throw new java.io.IOException("Missing native runtime resource "+resource);
                    hashes.addProperty(resource,java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes())));
                }
            }
            result.add("runtimeSha256",hashes);
            Files.writeString(level.getServer().getWorldPath(LevelResource.ROOT).resolve("grain-mill-fixture.json"),
                    new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(result)+"\n");
        } catch(java.io.IOException|java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException("Cannot record native mill evidence",failure);
        }
        return 1;
    }
    private static final class Scene extends SavedData {
        UUID owner;
        static Scene load(CompoundTag tag,HolderLookup.Provider registries) {
            var result=new Scene();if(tag.hasUUID("Owner")) result.owner=tag.getUUID("Owner");return result;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {if(owner!=null) tag.putUUID("Owner",owner);return tag;}
    }
}
