package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen;
import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import software.bernie.geckolib.event.GeoRenderEvent;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

/** Marked unpublished-world wire/renderer/confirmation QA, excluded from both production jars. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class CannonPlacementNativeDriver {
    private static final List<Direction> FACINGS=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
    private static final List<CannonTestWorld> FIXTURES=new ArrayList<>();
    private static final JsonArray FRAMES=new JsonArray();
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static boolean started,finished,capturing,advance,reload;
    private static int ready,stage,age;
    private static Path report,markerPath;
    private static JsonObject marker,drawn=new JsonObject();
    private static Vec3 eye,target;
    static BlockPos root(int i){return new BlockPos(15+32*i,120,15);}
    static ServerPlayer player(Minecraft mc){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    static <T>T server(Minecraft mc,Supplier<T> f){var v=new AtomicReference<T>();mc.getSingleplayerServer().executeBlocking(()->v.set(f.get()));return v.get();}
    static CannonStructures.Installation entry(Minecraft mc,int i){return CannonStructures.get(player(mc).serverLevel()).at(root(i));}
    static int deeds(ServerPlayer p){return com.seggellion.britannia_mod.baking.BakingInventoryPlan.snapshot(p).stream().filter(s->s.is(CannonRegistry.deed())).mapToInt(ItemStack::getCount).sum();}
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        if(FMLLoader.isProduction()||!Boolean.getBoolean("britannia.cannonPlacementPreview")||finished)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null)return;
        try{
            if(!started){
                if(mc.screen!=null||++ready<60)return;check(mc.isLocalServer()&&!mc.getSingleplayerServer().isPublished(),"Unpublished local fixture required");
                markerPath=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c03-fixture.json");marker=JsonParser.parseString(Files.readString(markerPath)).getAsJsonObject();
                check(marker.get("scope").getAsString().equals("cannon-c03-placement-only")&&mc.getSingleplayerServer().getWorldData().getLevelName().equals("Appliance Cannon C03"),"C03 marked world required");
                reload=marker.get("reload").getAsBoolean();report=mc.gameDirectory.toPath().resolve(reload?"cannon-c03-reload.json":"cannon-c03-native.json");check(!Files.exists(report),"Preserve prior report");
                started=true;mc.options.pauseOnLostFocus=false;mc.options.fov().set(60);Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/cannon-c03"));
                server(mc,()->{prepare(mc);return true;});setup(mc);save("RUNNING","");return;
            }
            if(capturing)return;
            if(advance){advance=false;
                if(!reload&&stage==4)mc.screen.onClose();
                if(!reload&&stage==5||reload&&stage==1)((Button)mc.screen.children().getFirst()).onPress();
                stage++;setup(mc);return;
            }
            check(++age<1200,"C03 native stage timed out: "+stage);
            if(!reload&&stage<4){
                var f=FIXTURES.get(stage);mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,age<=110?Vec3.atCenterOf(f.support).add(0,.5,0):target);mc.player.setOldPosAndRot();
                if(age==100)mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(f.support).add(0,.5,0),Direction.UP,f.support,false));
                if(age==110){server(mc,()->{var e=entry(mc,stage);check(e!=null&&CannonService.matchesAll(f.level,e)&&ItemStack.matches(f.paid,e.paidDeed())&&player(mc).getMainHandItem().isEmpty(),"Real placement payload failed or receipt changed");return true;});camera(mc,stage);}
                if(age<220||!cameraReady(mc)||drawn.size()==0)return;
                var xyz=drawn.getAsJsonArray("muzzle");check(new Vec3(xyz.get(0).getAsDouble(),xyz.get(1).getAsDouble(),xyz.get(2).getAsDouble()).distanceTo(CannonModelSpace.muzzle(root(stage),FACINGS.get(stage),0,0))<.01,"Production rendered muzzle transform differs");capture(mc,"placed-"+FACINGS.get(stage).getName());return;
            }
            if(!reload&&(stage==4||stage==5)){
                mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(FIXTURES.getFirst().support).add(0,.5,0));mc.player.setOldPosAndRot();
                if(age==20&&stage==5)server(mc,()->{check(GrabbyDestructionSessions.pending(player(mc).getUUID()).isEmpty()&&entry(mc,0)!=null,"Cancel mutated cannon or retained session");return true;});
                if(age==95){check(!mc.player.isSpectator()&&mc.player.getMainHandItem().is(com.seggellion.britannia_mod.registry.ItemRegistry.TWO_HANDED_AXE.get()),"Client axe/mode not synchronized: "+mc.player.getMainHandItem()+" spectator="+mc.player.isSpectator());server(mc,()->{check(CannonService.recoverable(player(mc).serverLevel(),player(mc),entry(mc,0),FIXTURES.getFirst().support),"Server axe precondition: "+diagnostic(mc));return true;});}
                if(age==100){var s=FIXTURES.getFirst().support;mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(s).add(0,.5,0),Direction.UP,s,false));}
                if(age<140)return;check(mc.screen instanceof GrabbyDestructionScreen,"Real axe prompt payload did not open shared screen: "+server(mc,()->diagnostic(mc)));capture(mc,stage==4?"cancel-dismantle":"confirm-dismantle");return;
            }
            if(!reload&&stage==6&&age>=100){
                server(mc,()->{check(entry(mc,0)==null&&deeds(player(mc))==1,"Real affirmative packet did not return exactly one deed");return true;});
                var rows=server(mc,()->{var out=new JsonArray();for(int i=1;i<4;i++){var e=entry(mc,i);var r=new JsonObject();r.addProperty("id",e.id.toString());r.addProperty("house",e.house.toString());r.addProperty("slot",i);r.addProperty("paid",e.paidDeed().save(player(mc).registryAccess()).toString());out.add(r);}return out;});
                marker.add("installations",rows);marker.addProperty("reload",true);Files.writeString(markerPath,new GsonBuilder().setPrettyPrinting().create().toJson(marker));finish(mc,true,"");return;
            }
            if(reload&&stage==0){mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target);mc.player.setOldPosAndRot();if(age>=100&&cameraReady(mc)&&drawn.size()>0)capture(mc,"restart-east");return;}
            if(reload&&stage==1){
                if(age==100)mc.getConnection().sendCommand("cannon recover "+server(mc,()->entry(mc,1).id.toString()));
                if(age<140)return;check(mc.screen instanceof GrabbyDestructionScreen,"Damaged claim command did not open shared confirmation");capture(mc,"recover-damaged");return;
            }
            if(reload&&stage==2&&age>=100){server(mc,()->{check(entry(mc,1)==null&&deeds(player(mc))==2&&player(mc).serverLevel().getBlockState(root(1).east()).is(Blocks.GOLD_BLOCK),"Damage recovery did not preserve foreign block and exact single return");return true;});finish(mc,true,"");}
        }catch(Throwable e){LOG.error("CANNON_C03_NATIVE failure",e);finish(mc,false,e.toString());}
    }
    static void prepare(Minecraft mc){
        var p=player(mc);var l=p.serverLevel();check(com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(mc.getSingleplayerServer()).isEmpty(),"No external credentials allowed");
        check(!com.seggellion.britannia_mod.appliance.ApplianceAuthorization.isAdmin(p),"Normal-owner wire proof requires no operator rights");
        l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,mc.getSingleplayerServer());l.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,mc.getSingleplayerServer());l.setDayTime(6000);
        if(!reload){p.getInventory().clearContent();p.setGameMode(GameType.ADVENTURE);
            for(int i=0;i<4;i++){var f=new CannonTestWorld(l,root(i),FACINGS.get(i),p,true);FIXTURES.add(f);for(int x=-6;x<=7;x++)for(int z=-6;z<=7;z++)l.setBlock(root(i).offset(x,-1,z),Blocks.SMOOTH_STONE.defaultBlockState(),3);}
        }else{
            for(var raw:marker.getAsJsonArray("installations")){var row=raw.getAsJsonObject();int slot=row.get("slot").getAsInt();
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)l.getChunk((root(slot).getX()>>4)+x,(root(slot).getZ()>>4)+z);
                var e=entry(mc,slot);check(e!=null&&e.id.toString().equals(row.get("id").getAsString())&&e.status==CannonStructures.Status.ACTIVE&&CannonService.matchesAll(l,e),"JVM restart lost members/identity");
                CannonTestWorld.registerHouse(l,p.getUUID(),UUID.fromString(row.get("house").getAsString()),root(slot));
                try{check(ItemStack.matches(e.paidDeed(),ItemStack.parse(l.registryAccess(),TagParser.parseTag(row.get("paid").getAsString())).orElseThrow()),"Restart lost exact paid metadata");}catch(Exception ex){throw new IllegalStateException(ex);}
            }check(deeds(p)==1,"Restart lost first reclaimed deed");
        }
    }
    static void setup(Minecraft mc){age=0;drawn=new JsonObject();mc.setScreen(null);mc.options.hideGui=false;
        if(!reload&&stage<4){server(mc,()->{var p=player(mc);p.setGameMode(GameType.ADVENTURE);var f=FIXTURES.get(stage);f.stand(p);p.setItemInHand(InteractionHand.MAIN_HAND,f.paid.copy());p.containerMenu.broadcastChanges();return true;});}
        else if(!reload&&(stage==4||stage==5)){server(mc,()->{var p=player(mc);p.setGameMode(GameType.ADVENTURE);FIXTURES.getFirst().axe(p);p.containerMenu.broadcastChanges();return true;});}
        else if(reload&&stage==0)camera(mc,1);
        else if(reload&&stage==1){server(mc,()->{var p=player(mc);p.setGameMode(GameType.CREATIVE);p.teleportTo(root(1).getX()+.5,120,root(1).getZ()-2);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.TWO_HANDED_AXE.get()));p.containerMenu.broadcastChanges();p.serverLevel().setBlock(root(1).east(),Blocks.GOLD_BLOCK.defaultBlockState(),3);CannonService.tick(p.serverLevel());check(entry(mc,1).status==CannonStructures.Status.RECOVERY,"Unexpected damage did not preserve claim");return true;});}
    }
    static void camera(Minecraft mc,int i){mc.options.hideGui=true;eye=CannonModelSpace.world(root(i),FACINGS.get(i),new Vec3(60,53,-70));target=CannonModelSpace.world(root(i),FACINGS.get(i),new Vec3(0,17,1));
        server(mc,()->{var p=player(mc);p.setGameMode(GameType.SPECTATOR);p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();return true;});}
    static boolean cameraReady(Minecraft mc){var c=mc.gameRenderer.getMainCamera();return c.getPosition().distanceTo(eye)<.05&&new Vec3(c.getLookVector()).dot(target.subtract(eye).normalize())>.999;}
    static String diagnostic(Minecraft mc){var p=player(mc);var e=entry(mc,0);return "pos="+p.position()+" held="+p.getMainHandItem()+" spectator="+p.isSpectator()+" status="+(e==null?"missing":e.status)+" loaded="+(e!=null&&CannonService.loaded(p.serverLevel(),e))+" matches="+(e!=null&&CannonService.matchesAll(p.serverLevel(),e))+" authority="+(e!=null&&CannonAuthorization.envelope(p.serverLevel(),p,e))+" protocol="+net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(p.connection,CannonPromptPayload.TYPE_ID)+" session="+GrabbyDestructionSessions.pending(p.getUUID()).isPresent();}
    @SubscribeEvent public static void draw(GeoRenderEvent.Block.Post event){
        if(!started||finished||!(event.getBlockEntity() instanceof CannonBlockEntity c)||!(reload&&stage==0||!reload&&stage<4)||!c.getBlockPos().equals(root(reload?1:stage)))return;
        var pose=new JsonObject();for(String name:new String[]{"muzzle_socket","barrel_pitch_pivot"})event.getRenderer().getGeoModel().getBone(name).ifPresent(b->{var s=name.equals("muzzle_socket")?CannonModelSpace.MUZZLE:CannonModelSpace.PITCH_PIVOT;var v=b.getLocalSpaceMatrix().transformPosition(new org.joml.Vector3f((float)s.x/16,(float)s.y/16,(float)s.z/16));v.add(c.getBlockPos().getX(),c.getBlockPos().getY(),c.getBlockPos().getZ());var xyz=new JsonArray();xyz.add(v.x);xyz.add(v.y);xyz.add(v.z);pose.add(name.equals("muzzle_socket")?"muzzle":"trunnion",xyz);});drawn=pose;
    }
    static void capture(Minecraft mc,String label){capturing=true;String file="cannon-c03/"+label+".png";var row=new JsonObject();row.addProperty("label",label);row.addProperty("png","screenshots/"+file);row.add("actual_drawn_sockets",drawn.deepCopy());
        Screenshot.grab(mc.gameDirectory,file,mc.getMainRenderTarget(),ignored->mc.execute(()->{try{row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(mc.gameDirectory.toPath().resolve("screenshots/"+file)))));FRAMES.add(row);save("RUNNING","");capturing=false;advance=true;}catch(Exception e){finish(mc,false,e.toString());}}));}
    static void save(String status,String why){if(report==null)return;try{var out=new JsonObject();out.addProperty("status",status);out.addProperty("reason",why);out.addProperty("reload",reload);out.add("frames",FRAMES);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(out)+"\n");}catch(Exception e){LOG.error("C03 receipt failure",e);}}
    static void finish(Minecraft mc,boolean ok,String why){if(finished)return;finished=true;save(ok?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED",why);LOG.info("CANNON_C03_NATIVE {} {}",ok,why);mc.stop();}
}
