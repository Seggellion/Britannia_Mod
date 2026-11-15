package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.bowlpreparation.*;
import com.seggellion.britannia_mod.cannon.CannonRegistry;
import com.seggellion.britannia_mod.cannon.pile.CannonPileBlock;
import com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Actual use/shift/release/confirmation packets and original native framebuffer evidence. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class CannonPileMultiplayerDriver {
    static Path scene,report;static JsonObject state,actor;static final JsonArray events=new JsonArray();
    static int id=-1,ticks,hello,usedAt,promptAt,inventoryAt,settled;static boolean used,acked,capturing,done,promptCaptured,confirmed;
    static Vec3 vector(JsonArray a){return new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble());}
    static void check(boolean v,String why){if(!v)throw new IllegalStateException(why);}
    static boolean guest(Minecraft mc){return mc.player.getGameProfile().getName().equals("ApplianceGuest");}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(FMLLoader.isProduction()||!Boolean.getBoolean("britannia.cannonPilePreview")||done)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getConnection()==null||mc.gameMode==null)return;
        try{
            check(!mc.isLocalServer()&&mc.getCurrentServer()!=null&&mc.getCurrentServer().ip.equals("127.0.0.1:25577"),"Marked loopback connection required");
            if(scene==null){scene=Path.of(System.getProperty("britannia.cannonPileScene"));report=mc.gameDirectory.toPath().resolve("cannon-c07-native.json");check(!Files.exists(report),"Preserve native original report");Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/cannon-c07"));mc.options.pauseOnLostFocus=false;mc.options.fov().set(40);mc.getWindow().setTitle("UltimaCraft C07 - "+mc.player.getGameProfile().getName());}
            if(++hello%40==1)mc.getConnection().sendCommand("cannonpilemulti hello");if(!Files.isRegularFile(scene))return;
            JsonObject fresh;try{fresh=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();}catch(java.io.IOException|JsonParseException|IllegalStateException partial){return;}
            if(!fresh.getAsJsonObject("players").has(mc.player.getUUID().toString()))return;
            if(!fresh.get("status").getAsString().equals("RUNNING")){state=fresh;finish(mc,fresh.get("status").getAsString().equals("PASS"),fresh.get("reason").getAsString());return;}
            if(id!=fresh.get("id").getAsInt()){
                id=fresh.get("id").getAsInt();state=fresh;actor=fresh.getAsJsonObject("players").getAsJsonObject(mc.player.getUUID().toString());ticks=settled=promptAt=inventoryAt=0;used=acked=capturing=promptCaptured=confirmed=false;mc.options.hideGui=false;if(mc.screen!=null)mc.screen.onClose();
                mc.options.keyShift.setDown(actor.get("action").getAsString().equals("pickup"));
                BowlEmptyingPressRelease.onUseClick(mc.player);BowlEmptyingPressRelease.process(false,mc.player,()->PacketDistributor.sendToServer(BowlEmptyingPressNetwork.ReleasePayload.INSTANCE));
            }else state=fresh;
            check(++ticks<1100,"C07 native stage timeout "+state.get("stage"));if(acked||capturing)return;
            mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,vector(actor.getAsJsonArray("target")));mc.player.setOldPosAndRot();
            if(ticks<15||mc.level.getGameTime()<state.get("executeAt").getAsLong())return;
            String action=actor.get("action").getAsString();
            if(!used){
                if(mc.player.position().distanceToSqr(vector(actor.getAsJsonArray("position")))>.04)return;
                if(!BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString().equals(actor.get("main").getAsString()))return;
                used=true;usedAt=ticks;
                if(!action.equals("observe")){
                    var hit=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(hit instanceof BlockHitResult,"Native ray missed pile/support");
                    // The same physical press emits a duplicate main-hand packet and an off-hand packet.
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit);
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit);
                    mc.gameMode.useItemOn(mc.player,InteractionHand.OFF_HAND,(BlockHitResult)hit);
                }
                return;
            }
            if(action.equals("axe")&&!confirmed){
                if(!(mc.screen instanceof GrabbyDestructionScreen))return;if(promptAt==0)promptAt=ticks;if(ticks-promptAt<10)return;
                if(!promptCaptured){capture(mc,"axe-confirmation",()->promptCaptured=true);return;}
                ((Button)mc.screen.children().getFirst()).onPress();confirmed=true;return;
            }
            var block=mc.level.getBlockState(CannonPileMultiplayerFixture.ROOT);int count=block.is(CannonRegistry.PILE.get())?block.getValue(CannonPileBlock.COUNT):0;
            if(count!=state.get("expected_count").getAsInt()){settled=0;return;}if(ticks-usedAt<15||++settled<12)return;
            if(!guest(mc)&&(id==5||id==10||id==16)){
                if(!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)){mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));inventoryAt=ticks;return;}
                if(ticks-inventoryAt<8)return;capture(mc,"inventory",()->{mc.screen.onClose();ack(mc);});return;
            }
            mc.options.hideGui=action.equals("observe");capture(mc,"pile-world",()->ack(mc));
        }catch(Exception failure){finish(mc,false,failure.toString());}
    }
    static void ack(Minecraft mc){acked=true;mc.options.keyShift.setDown(false);save("RUNNING","");mc.getConnection().sendCommand("cannonpilemulti ack "+id);}
    static void capture(Minecraft mc,String label,Runnable after){
        capturing=true;String name=String.format("%02d-%s.png",id,label);var row=new JsonObject();row.addProperty("stage",state.get("stage").getAsString());row.addProperty("kind","NATIVE_FRAMEBUFFER");row.addProperty("label",label);row.addProperty("png","screenshots/cannon-c07/"+name);row.addProperty("clientTick",mc.level.getGameTime());row.add("serverState",state.deepCopy());
        Screenshot.grab(mc.gameDirectory,"cannon-c07/"+name,mc.getMainRenderTarget(),ignored->mc.execute(()->{try{var file=mc.gameDirectory.toPath().resolve(row.get("png").getAsString());row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));events.add(row);capturing=false;after.run();save("RUNNING","");}catch(Exception failure){finish(mc,false,failure.toString());}}));
    }
    static void save(String status,String why){if(report==null)return;try{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",why);r.addProperty("client",Minecraft.getInstance().player.getGameProfile().getName());r.add("events",events);if(state!=null)r.add("serverState",state.deepCopy());Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C07 native report write failed",failure);}}
    static void finish(Minecraft mc,boolean pass,String why){if(done)return;done=true;mc.options.keyShift.setDown(false);save(pass?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED",why);com.mojang.logging.LogUtils.getLogger().info("CANNON_C07_NATIVE {} {}",pass,why);mc.stop();}
}
