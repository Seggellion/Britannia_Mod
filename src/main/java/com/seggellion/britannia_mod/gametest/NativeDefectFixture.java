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

/** Disposable native baseline setup/status. Does not repair journals or restore the missing house index. */
@EventBusSubscriber(modid="britannia_mod")
public final class NativeDefectFixture {
    static void check(boolean v,String m){if(!v)throw new IllegalStateException(m);}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("nativefix").requires(s->s.hasPermission(2)).then(Commands.argument("action",StringArgumentType.word()).executes(c->run(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"action")))));}
    static int run(ServerPlayer p,String action){try{
        check(p.server.isSingleplayer()&&!p.server.isPublished()&&p.server.getWorldData().getLevelName().startsWith("Appliance"),"Only unpublished disposable Appliance worlds");
        var level=p.serverLevel();var file=p.server.getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json");var scene=JsonParser.parseString(Files.readString(file)).getAsJsonObject();check(scene.get("fixture_owner").getAsString().equals(p.getUUID().toString()),"Scene owner only");
        var row=scene.getAsJsonArray("slots").get(2).getAsJsonObject();var root=pos(row.get("root").getAsString());level.getChunk(root);var e=ApplianceStructures.get(level).at(root);check(e!=null,"Existing oven missing");
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        if(action.equals("flint")||action.equals("attack-oven")){p.setGameMode(action.equals("flint")?GameType.ADVENTURE:GameType.CREATIVE);p.teleportTo(root.getX()+.5,root.getY(),root.getZ()-2);p.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(root.getX()+.5,root.getY()+.125,root.getZ()));p.setOldPosAndRot();if(action.equals("flint")){var controller=ApplianceService.controller(level,e);if(!controller.fuel.hasWood())controller.fuel.addTinder();p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));}}
        if(action.equals("mill-prepare")){command(p,"grainfixture prepare");command(p,"grainfixture fill 0 10");}
        if(action.startsWith("mill-")&&!action.equals("mill-observe")){if(action.equals("mill-body")){p.setGameMode(GameType.ADVENTURE);p.teleportTo(16,79,12.5);p.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(16,80.5,15.4));p.setOldPosAndRot();}else{command(p,"grainfixture arm 0 crank");if(action.equals("mill-attack"))p.setGameMode(GameType.CREATIVE);}}
        p.containerMenu.broadcastChanges();var result=new JsonObject();result.addProperty("action",action);result.addProperty("gameTime",level.getGameTime());result.addProperty("main",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());result.addProperty("mode",p.gameMode.getGameModeForPlayer().getName());var position=new JsonArray();position.add(p.getX());position.add(p.getY());position.add(p.getZ());result.add("position",position);result.addProperty("yaw",p.getYRot());result.addProperty("pitch",p.getXRot());
        result.addProperty("ovenStatus",e.status.name());result.addProperty("ovenPhysicalMatches",ApplianceService.matchesAll(level,e));result.addProperty("ovenHouseIndexPresent",com.seggellion.britannia_mod.util.HouseUtil.enclosingStructure(level,e.root)!=null);var controller=ApplianceService.controller(level,e);result.addProperty("ovenLit",controller!=null&&controller.fuel.ignited());result.addProperty("fuelName",ApplianceRegistry.TINDER.get().getDefaultInstance().getHoverName().getString());
        var mill=MillStructures.get(level).at(new BlockPos(15,79,15));if(mill!=null){result.addProperty("millOutput",mill.contents.output().getCount());result.addProperty("millBusy",mill.contents.busy());result.addProperty("millElapsed",mill.contents.job().map(MillContents.Job::elapsed).orElse(-1));result.addProperty("ejectedItems",level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(mill.root).inflate(4),x->x.getItem().is(com.seggellion.britannia_mod.registry.ItemRegistry.FLOUR.get())).size());}
        Files.writeString(p.server.getWorldPath(LevelResource.ROOT).resolve("native-fixes-scene.json"),new GsonBuilder().setPrettyPrinting().create().toJson(result)+"\n");return 1;
    }catch(Exception x){p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Native fixture refused: "+x));return 0;}}
    static BlockPos pos(String text){var a=text.split(",\\s*");return new BlockPos(Integer.parseInt(a[0].trim()),Integer.parseInt(a[1].trim()),Integer.parseInt(a[2].trim()));}
    static void command(ServerPlayer p,String s)throws Exception{check(p.server.getCommands().getDispatcher().execute(s,p.createCommandSourceStack().withSuppressedOutput())>0,"Fixture command refused "+s);}
}
