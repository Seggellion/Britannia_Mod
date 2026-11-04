package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.mill.*;
import java.nio.file.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Guarded disposable native scene. Setup is explicit; status never changes player hands or machine contents. */
@EventBusSubscriber(modid="britannia_mod")
public final class NativeFixReviewFixture {
    static final Object SCENE_IO_LOCK=new Object();
    private static final java.util.Map<java.util.UUID,java.util.UUID> TARGETS=new java.util.HashMap<>();
    static void check(boolean v,String m){if(!v)throw new IllegalStateException(m);}
    static BlockPos mill(int slot){return new BlockPos(15+32*slot,79,15);}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("nativefixreview").requires(s->s.hasPermission(2)).then(Commands.argument("action",StringArgumentType.word()).executes(c->run(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"action")))));}
    static int run(ServerPlayer p,String action){try{
        String requested=action;action=action.split("__")[0];
        check(p.server.isSingleplayer()&&!p.server.isPublished()&&p.server.getWorldData().getLevelName().startsWith("Appliance"),"Unpublished disposable Appliance world required");
        var world=p.server.getWorldPath(LevelResource.ROOT);var scene=JsonParser.parseString(Files.readString(world.resolve("appliance-fixture.json"))).getAsJsonObject();
        check(scene.get("fixture_owner").getAsString().equals(p.getUUID().toString()),"Scene owner only");
        var level=p.serverLevel();p.setNoGravity(true);
        if(action.equals("prepare")){NativeDefectFixture.command(p,"grainfixture prepare");for(int i=0;i<4;i++)NativeDefectFixture.command(p,"grainfixture fill "+i+" "+(i==0?20:10));}
        if(action.startsWith("body")||action.startsWith("lever")||action.startsWith("attack")){
            int slot=action.startsWith("attack")?Integer.parseInt(action.substring(6,7)):Integer.parseInt(action.substring(action.length()-1));var e=MillStructures.get(level).at(mill(slot));check(e!=null,"Mill missing");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            boolean lever=action.startsWith("lever");p.setGameMode(action.startsWith("attack")?(action.endsWith("survival")?GameType.SURVIVAL:GameType.CREATIVE):GameType.ADVENTURE);
            if(action.startsWith("attack")){e.contents.selectMode(action.contains("coarse")?MillMode.COARSE:MillMode.FINE);MillService.synchronize(level,e);}
            var eye=MillGeometry.world(e.root,e.facing,lever?new Vec3(3.6,2.4,.5):new Vec3(1,1.65,-2.5));p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);
            p.lookAt(EntityAnchorArgument.Anchor.EYES,MillGeometry.world(e.root,e.facing,lever?MillGeometry.LEVER.getCenter():new Vec3(1,1.5,.4)));p.setOldPosAndRot();
        }
        if(action.equals("oven")||action.equals("fireplace")||action.equals("appliance-attack")){
            boolean fireplace=action.equals("fireplace");var e=ApplianceStructures.get(level).all().stream().filter(x->x.status==ApplianceStructures.Status.COMMITTED&&(x.variant.kind()==ApplianceKind.FIREPLACE)==fireplace).findFirst().orElseThrow();
            TARGETS.put(p.getUUID(),e.id);
            p.setGameMode(action.equals("appliance-attack")?GameType.CREATIVE:GameType.ADVENTURE);p.setItemInHand(InteractionHand.MAIN_HAND,action.equals("appliance-attack")?ItemStack.EMPTY:new ItemStack(Items.FLINT_AND_STEEL));p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            var eye=MillGeometry.world(e.root,e.facing,new Vec3(.5,1.62,-2.5));p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);
            var root=ApplianceService.controller(level,e);check(root!=null,"Controller missing");root.fuel.extinguish();if(!root.fuel.hasWood())root.fuel.addTinder();root.synchronize();ApplianceService.refresh(level,e,false);
            boolean aimed=false;
            outer:for(var pos:e.cells.keySet())for(var box:level.getBlockState(pos).getShape(level,pos).toAabbs()){
                p.lookAt(EntityAnchorArgument.Anchor.EYES,box.getCenter().add(pos.getX(),pos.getY(),pos.getZ()));p.setOldPosAndRot();
                var ray=p.pick(p.blockInteractionRange(),1,false);if(ray instanceof BlockHitResult hit&&e.cells.containsKey(hit.getBlockPos())&&hit.getType()==HitResult.Type.BLOCK){aimed=true;break outer;}
            }check(aimed,"No actual structural ray within reach");
        }
        p.containerMenu.broadcastChanges();record(p,requested,world);return 1;
    }catch(Exception failure){p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Native review fixture refused: "+failure));return 0;}}
    static void record(ServerPlayer p,String action,Path world)throws Exception{
        var level=p.serverLevel();var r=new JsonObject();r.addProperty("action",action);r.addProperty("gameTime",level.getGameTime());r.addProperty("yaw",p.getYRot());r.addProperty("pitch",p.getXRot());
        var position=new JsonArray();position.add(p.getX());position.add(p.getY());position.add(p.getZ());r.add("position",position);
        r.addProperty("interactionRange",p.blockInteractionRange());r.addProperty("serverRay",p.pick(p.blockInteractionRange(),1,false).toString());
        r.addProperty("kindlingName",ApplianceRegistry.TINDER.get().getDefaultInstance().getHoverName().getString());
        if(TARGETS.containsKey(p.getUUID()))r.addProperty("targetInstallation",TARGETS.get(p.getUUID()).toString());
        var appliances=new JsonArray();for(var e:ApplianceStructures.get(level).all()){
            var a=new JsonObject();a.addProperty("id",e.id.toString());a.addProperty("kind",e.variant.kind().name());a.addProperty("status",e.status.name());a.addProperty("matches",ApplianceService.matchesAll(level,e));var root=ApplianceService.controller(level,e);a.addProperty("lit",root!=null&&root.fuel.ignited());appliances.add(a);
        }r.add("appliances",appliances);
        var mills=new JsonArray();for(int i=0;i<4;i++){
            var e=MillStructures.get(level).at(mill(i));var m=new JsonObject();m.addProperty("slot",i);
            if(e!=null){m.addProperty("mode",e.contents.mode().name());m.addProperty("count",e.contents.storedCount());m.addProperty("busy",e.contents.busy());m.addProperty("elapsed",e.contents.job().map(MillContents.Job::elapsed).orElse(-1));m.addProperty("pending",e.contents.output().getCount());m.addProperty("matches",MillService.matchesAll(level,e));m.addProperty("inventoryBags",p.getInventory().countItem(com.seggellion.britannia_mod.registry.ItemRegistry.FLOUR.get()));m.addProperty("bags",level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(e.root).inflate(4)).stream().filter(x->MillContents.kind(x.getItem()).isEmpty()).mapToInt(x->x.getItem().getCount()).sum());}
            mills.add(m);
        }r.add("mills",mills);synchronized(SCENE_IO_LOCK){Files.writeString(world.resolve("native-fix-review-scene.json"),new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}
    }
}
