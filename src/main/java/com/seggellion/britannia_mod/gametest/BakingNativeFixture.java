package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Native visual/gesture setup only, excluded from deliverable jars; never permitted in owner worlds. */
@EventBusSubscriber(modid="britannia_mod")
public final class BakingNativeFixture {
    private BakingNativeFixture() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("bakingfixture").requires(s->s.hasPermission(2))
            .then(Commands.literal("prepare").executes(c->run(c.getSource().getPlayerOrException(),"prepare",2,"")))
            .then(Commands.literal("stage").then(Commands.argument("slot",IntegerArgumentType.integer(2,3)).then(Commands.argument("stage",IntegerArgumentType.integer(0,7))
                .executes(c->run(c.getSource().getPlayerOrException(),"stage",IntegerArgumentType.getInteger(c,"slot"),Integer.toString(IntegerArgumentType.getInteger(c,"stage")))))))
            .then(Commands.literal("view").then(Commands.argument("slot",IntegerArgumentType.integer(2,3)).then(Commands.argument("pose",StringArgumentType.word())
                .executes(c->run(c.getSource().getPlayerOrException(),"view",IntegerArgumentType.getInteger(c,"slot"),StringArgumentType.getString(c,"pose"))))))
            .then(Commands.literal("held").then(Commands.argument("kind",StringArgumentType.word()).executes(c->run(c.getSource().getPlayerOrException(),"held",2,StringArgumentType.getString(c,"kind")))))
            .then(Commands.literal("drop").then(Commands.argument("stage",IntegerArgumentType.integer(0,7)).executes(c->run(c.getSource().getPlayerOrException(),"drop",2,Integer.toString(IntegerArgumentType.getInteger(c,"stage"))))))
            .then(Commands.literal("arm").then(Commands.argument("gesture",StringArgumentType.word()).executes(c->run(c.getSource().getPlayerOrException(),"arm",2,StringArgumentType.getString(c,"gesture")))))
            .then(Commands.literal("observe").executes(c->run(c.getSource().getPlayerOrException(),"observe",2,""))));
    }
    private static void check(boolean value,String message) {if(!value) throw new IllegalStateException(message);}
    private static void command(ServerPlayer p,String command) throws com.mojang.brigadier.exceptions.CommandSyntaxException {check(p.server.getCommands().getDispatcher().execute(command,p.createCommandSourceStack().withSuppressedOutput())>0,"Fixture command failed: "+command);}
    private static JsonObject scene(ServerPlayer p) throws Exception {return JsonParser.parseString(Files.readString(p.server.getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json"))).getAsJsonObject();}
    private static ApplianceStructures.Installation entry(ServerPlayer p,int slot) throws Exception {
        var row=scene(p).getAsJsonArray("slots").get(slot).getAsJsonObject();var xyz=row.get("root").getAsString().split(",\\s*");
        var pos=new BlockPos(Integer.parseInt(xyz[0].trim()),Integer.parseInt(xyz[1].trim()),Integer.parseInt(xyz[2].trim()));
        var e=ApplianceStructures.get(p.serverLevel()).at(pos);check(e!=null && e.id.toString().equals(row.get("installation_uuid").getAsString()) && e.creator.equals(p.getUUID()),"Scene identity mismatch");return e;
    }
    private static int run(ServerPlayer p,String action,int slot,String argument) {
        try {
            check(p.server.isSingleplayer() && !p.server.isPublished() && p.server.getWorldData().getLevelName().startsWith("Appliance") && p.level().dimension()==Level.OVERWORLD,"Use an unpublished disposable Appliance world");
            if(action.equals("prepare")) {command(p,"appliancefixture prepare");command(p,"appliancefixture install");}
            else {check(scene(p).get("fixture_owner").getAsString().equals(p.getUUID().toString()),"Only scene owner may change it");command(p,"appliancefixture status");}
            var e=entry(p,slot);var level=p.serverLevel();
            if(action.equals("stage")) {
                drain(p,e);stashHands(p);var root=ApplianceService.controller(level,e);root.fuel.extinguish();ApplianceService.refresh(level,e,false);
                p.setItemInHand(InteractionHand.MAIN_HAND,loaf(Integer.parseInt(argument)));aim(p,e,false);
                var hit=(BlockHitResult)p.pick(p.blockInteractionRange(),1,false);p.gameMode.useItemOn(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
                check(level.getBlockEntity(cavity(e)) instanceof BakingContentBlockEntity && p.getMainHandItem().isEmpty(),"Controlled native-stage insertion failed");view(p,e,"food");
            } else if(action.equals("view") || action.equals("prepare")) view(p,e,action.equals("prepare")?"food":argument);
            else if(action.equals("held")) {stashHands(p);p.setItemInHand(InteractionHand.MAIN_HAND,ingredient(p,argument));itemView(p,e);}
            else if(action.equals("drop")) {
                // Explicit synthetic display entity, not a claim of client Drop/C2S qualification.
                var at=new Vec3(e.root.getX()+.5+Integer.parseInt(argument)*2,e.root.getY()+.05,e.root.getZ()-3);
                var item=new ItemEntity(level,at.x,at.y,at.z,loaf(Integer.parseInt(argument)));item.setDeltaMovement(Vec3.ZERO);item.setPickUpDelay(32767);
                check(level.addFreshEntity(item),"Native drop scene was vetoed");p.setGameMode(GameType.SPECTATOR);eye(p,at.add(0,1.1,2.2),at.add(0,.12,0));
            } else if(action.equals("arm")) {
                if(argument.equals("dough")) {drain(p,e);stashHands(p);check(p.server.overworld().getGameTime()>=6000,"Ready dough scene requires a copied running-time world");
                    var dough=new ItemStack(ItemRegistry.DOUGH.get());new BakingState(BakingState.Kind.DOUGH,Grain.WHEAT,1,6000,0).write(dough);p.setItemInHand(InteractionHand.MAIN_HAND,dough);aim(p,e,false);
                } else if(argument.equals("extract")) {stashHands(p);aim(p,e,true);} else throw new IllegalArgumentException("Unknown arm gesture");
            }
            p.containerMenu.broadcastChanges();return record(p,action+" "+slot+" "+argument,slot);
        } catch(Exception failure) {p.sendSystemMessage(Component.literal("Baking fixture refused: "+failure));return 0;}
    }
    private static BlockPos cavity(ApplianceStructures.Installation e) {return ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);}
    private static ItemStack loaf(int stage) {var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.WHEAT,1,0,stage*600).write(loaf);return loaf;}
    private static ItemStack ingredient(ServerPlayer p,String name) {
        if(name.startsWith("loaf")) return loaf(Integer.parseInt(name.substring(4)));
        if(name.startsWith("pitcher")) {var pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(pitcher,Integer.parseInt(name.substring(7)));return pitcher;}
        if(name.startsWith("barley")) {int stage=Integer.parseInt(name.substring(6));var bowl=new ItemStack(ItemRegistry.SOAKING_BARLEY_BOWL.get());
            new BakingState(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,1,stage==0?p.server.overworld().getGameTime()+6000:6000,stage==2?1200:0).write(bowl);return bowl;}
        throw new IllegalArgumentException("Unknown visual ingredient");
    }
    private static void stashHands(ServerPlayer p) {
        for(var hand:InteractionHand.values()) {
            var held=p.getItemInHand(hand);if(held.isEmpty()) continue;int target=-1;
            for(int i=0;i<36;i++) if(i!=p.getInventory().selected && p.getInventory().getItem(i).isEmpty()) {target=i;break;}
            check(target>=0,"Scene pack is full; existing paid items preserved");p.getInventory().setItem(target,held);p.setItemInHand(hand,ItemStack.EMPTY);
        }
    }
    private static void drain(ServerPlayer p,ApplianceStructures.Installation e) {
        if(!(p.serverLevel().getBlockEntity(cavity(e)) instanceof BakingContentBlockEntity food)) return;
        stashHands(p);aim(p,e,true);check(BakingOvenService.extract(p,food,(BlockHitResult)p.pick(p.blockInteractionRange(),1,false)),"Scene cannot claim prior paid food");stashHands(p);
    }
    private static void aim(ServerPlayer p,ApplianceStructures.Installation e,boolean content) {
        p.setGameMode(GameType.ADVENTURE);p.teleportTo(e.root.getX()+.5,e.root.getY(),e.root.getZ()-2);
        var c=cavity(e);p.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(c.getX()+.5,c.getY()+(content?.12:.001),c.getZ()+.5));p.setOldPosAndRot();
    }
    private static void eye(ServerPlayer p,Vec3 camera,Vec3 target) {p.teleportTo(camera.x,camera.y-p.getEyeHeight(),camera.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();}
    private static void itemView(ServerPlayer p,ApplianceStructures.Installation e) {p.setGameMode(GameType.ADVENTURE);p.teleportTo(e.root.getX()+.5,e.root.getY(),e.root.getZ()-3);p.lookAt(EntityAnchorArgument.Anchor.EYES,p.getEyePosition().add(0,.5,-5));p.setOldPosAndRot();}
    private static void view(ServerPlayer p,ApplianceStructures.Installation e,String pose) {
        p.setGameMode(GameType.SPECTATOR);
        var camera=pose.equals("pair")?new Vec3(e.root.getX()+4.5,e.root.getY()+2.1,e.root.getZ()-5):new Vec3(e.root.getX()+.5,e.root.getY()+1.55,e.root.getZ()-1.1);
        var target=pose.equals("pair")?new Vec3(e.root.getX()+4.5,e.root.getY()+1.2,e.root.getZ()+1.5):Vec3.atLowerCornerOf(cavity(e)).add(.5,.125,.5);eye(p,camera,target);
    }
    private static int record(ServerPlayer p,String action,int slot) throws Exception {
        var d=new JsonObject();d.addProperty("schema",1);d.addProperty("action",action.trim());d.addProperty("owner",p.getUUID().toString());d.addProperty("gameTime",p.server.overworld().getGameTime());d.addProperty("slot",slot);
        var eye=new JsonArray();eye.add(p.getEyePosition().x);eye.add(p.getEyePosition().y);eye.add(p.getEyePosition().z);d.add("eye",eye);
        d.addProperty("mainItem",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());
        BakingState.read(p.getMainHandItem()).ifPresent(s->{d.addProperty("mainBakingSnbt",s.encode().toString());d.addProperty("mainStage",s.breadStage());});
        var slots=new JsonArray();for(int i=2;i<4;i++) {var e=entry(p,i);var row=new JsonObject();row.addProperty("slot",i);row.addProperty("installation",e.id.toString());row.addProperty("cavity",cavity(e).toShortString());
            var stack=p.level().getBlockEntity(cavity(e)) instanceof BakingContentBlockEntity food?food.payload():ItemStack.EMPTY;row.addProperty("occupied",!stack.isEmpty());
            BakingState.read(stack).ifPresent(s->{row.addProperty("stage",s.breadStage());row.addProperty("heat",s.heatedTicks());});slots.add(row);}
        d.add("ovens",slots);var hashes=new JsonObject();
        for(String resource:List.of("/com/seggellion/britannia_mod/baking/BakingOvenService.class","/com/seggellion/britannia_mod/baking/client/BakingClientEvents$ContentRenderer.class","/assets/britannia_mod/models/item/staged_loaf.json","/assets/britannia_mod/models/item/baking/loaf_4.json","/assets/britannia_mod/textures/item/baking/loaf_4.png")) {
            try(var stream=BakingNativeFixture.class.getResourceAsStream(resource)) {check(stream!=null,"Missing native binding "+resource);hashes.addProperty(resource,java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes())));}}
        d.add("runtimeSha256",hashes);Files.writeString(p.server.getWorldPath(LevelResource.ROOT).resolve("baking-fixture.json"),new GsonBuilder().setPrettyPrinting().create().toJson(d)+"\n");return 1;
    }
}
