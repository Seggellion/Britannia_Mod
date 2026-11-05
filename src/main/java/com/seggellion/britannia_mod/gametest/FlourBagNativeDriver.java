package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.*;
import com.seggellion.britannia_mod.grabbyhands.block.GrabbyPlacedItemBlock;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import com.seggellion.britannia_mod.registry.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in disposable native sack model and real C2S interaction review; never packaged. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class FlourBagNativeDriver {
    record Scene(Grain grain,int portions,boolean opened,int tower,String view,Direction facing){}
    static final List<Scene> scenes=new ArrayList<>();static final JsonArray frames=new JsonArray();
    static final BlockPos ROOT=new BlockPos(640,100,32);static int ready,index,age,shot;static boolean started,done,capturing,advance;
    static Path report;static String phase;static boolean created;
    static void check(boolean okay,String reason){if(!okay)throw new IllegalStateException(reason);}
    static <T>T server(Minecraft mc,Supplier<T> action){var ref=new AtomicReference<T>();mc.getSingleplayerServer().executeBlocking(()->ref.set(action.get()));return ref.get();}
    static ServerPlayer player(Minecraft mc){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST,receiveCanceled=true)
    public static void trace(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event){
        if(!started||done||!event.getPos().equals(ROOT))return;
        com.mojang.logging.LogUtils.getLogger().info("FLOUR_NATIVE_EVENT client={} hand={} held={} canceled={} result={} claimed={}",event.getLevel().isClientSide,event.getHand(),event.getItemStack(),event.isCanceled(),event.getCancellationResult(),BowlEmptyingPressState.holdStartedThisPress(event.getEntity()));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        phase=System.getProperty("britannia.flourBagNativePhase","");if(phase.isEmpty()||phase.equals("multi")||phase.equals("shallow")||done)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.screen!=null||mc.getSingleplayerServer()==null)return;
        try{
            if(!started){
                if(++ready<40)return;var world=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
                check(mc.isLocalServer()&&!mc.getSingleplayerServer().isPublished()&&mc.gameDirectory.getCanonicalFile().getName().startsWith("flour-bags-native"),"Disposable flour-bag profile required");
                var marker=JsonParser.parseString(Files.readString(world.resolve("appliance-fixture.json"))).getAsJsonObject();
                check(marker.get("fixture_owner").getAsString().equals(mc.player.getUUID().toString()),"Fixture owner mismatch");
                started=true;mc.options.pauseOnLostFocus=false;mc.options.hideGui=true;
                report=mc.gameDirectory.toPath().resolve("flour-bags-"+phase+".json");Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/flour-bags-"+phase));
                for(var state:List.of("closed","opened","scooped","low"))for(var view:List.of("front","side","other-side","rear","above"))scenes.add(new Scene(Grain.WHEAT,state.equals("scooped")?19:state.equals("low")?1:20,!state.equals("closed"),1,view,Direction.NORTH));
                for(var view:List.of("front","side","other-side","above"))scenes.add(new Scene(Grain.RYE,20,false,3,view,Direction.NORTH));
                for(var facing:List.of(Direction.EAST,Direction.SOUTH,Direction.WEST))for(boolean open:List.of(false,true))scenes.add(new Scene(Grain.CORN,20,open,1,"above",facing));
                if(phase.equals("probe")){scenes.clear();scenes.add(new Scene(Grain.WHEAT,19,true,1,"front",Direction.NORTH));}
                setup(mc);return;
            }
            if(capturing)return;if(advance){advance=false;if(++index==scenes.size()){finish(mc,true,"");return;}setup(mc);return;}
            if(++age>600)throw new IllegalStateException("Native scene timeout "+index+" shot="+shot+" "+server(mc,()->snapshot(mc))+" clientRay="+ApplianceRecoveryNativeDriver.ray(mc.player.pick(mc.player.blockInteractionRange(),1,false))+" clientHand="+mc.player.getMainHandItem());if(age<(index==0?120:40))return;
            var s=scenes.get(index);var remote=server(mc,()->snapshot(mc));
            if(!(mc.level.getBlockEntity(ROOT) instanceof GrabbyPlacedItemBlockEntity host)||!ItemStack.matches(host.grabbyPayload(),server(mc,()->FlourBagService.bagAt(player(mc).serverLevel(),ROOT).grabbyPayload().copy())))return;
            if(s.portions==19&&shot<3){
                if(shot==0){server(mc,()->{var p=player(mc);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));p.containerMenu.broadcastChanges();aimForUse(p);return true;});shot=1;age=20;return;}
                if(shot==1){if(!mc.player.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()))return;
                    syncAim(mc,remote);
                    com.mojang.logging.LogUtils.getLogger().info("FLOUR_NATIVE_BEFORE {} handsBusy={} destroying={}",remote,mc.player.isHandsBusy(),mc.gameMode.isDestroying());
                    BowlEmptyingPressState.release(mc.player);net.neoforged.neoforge.network.PacketDistributor.sendToServer(BowlEmptyingPressNetwork.ReleasePayload.INSTANCE);
                    mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(mc.hitResult.getType()==HitResult.Type.BLOCK,"Real scoop must hit the bag");
                    check(!server(mc,()->BowlEmptyingPressState.holdStartedThisPress(player(mc))),"Server press already claimed before native input");
                    var method=Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(mc);
                    com.mojang.logging.LogUtils.getLogger().info("FLOUR_NATIVE_C2S native startUseItem ray={}",ApplianceRecoveryNativeDriver.ray(mc.hitResult));
                    mc.options.keyUse.setDown(false);shot=2;age=20;return;}
                if(remote.get("portions").getAsInt()!=19)return;
                check(server(mc,()->player(mc).getMainHandItem().is(ItemRegistry.FLOUR_BOWL.get())),"Paid native scoop bowl missing");
                server(mc,()->{player(mc).setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);camera(player(mc),s);return true;});shot=3;age=20;return;
            }
            check(remote.get("portions").getAsInt()==s.portions&&remote.get("opened").getAsBoolean()==s.opened,"Native authoritative bag state differs");
            syncAim(mc,remote);capture(mc);advance=true;
        }catch(Throwable ex){finish(mc,false,ex.toString());}
    }
    static void setup(Minecraft mc){var s=scenes.get(index);server(mc,()->{
        var p=player(mc);var level=p.serverLevel();p.setGameMode(GameType.ADVENTURE);p.setNoGravity(true);p.getInventory().clearContent();
        mc.getSingleplayerServer().getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(p.getGameProfile(),0,false));
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,mc.getSingleplayerServer());level.setDayTime(6000);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(),6000,false));
        level.getChunk(ROOT);for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            var pos=ROOT.offset(x,-1,z);check(level.getBlockState(pos).isAir()||level.getBlockState(pos).is(Blocks.STONE),"Occupied native support refused");level.setBlock(pos,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
        }
        for(int y=0;y<3;y++){
            var pos=ROOT.above(y);var existing=FlourBagService.bagAt(level,pos);
            if(existing!=null){check(created,"Preexisting bag at fixture root");existing.detachGrabbyPayload();level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}
            check(level.getBlockState(pos).isAir()&&level.getBlockEntity(pos)==null,"Occupied native root refused");
        }
        for(int y=0;y<s.tower;y++){
            var pos=ROOT.above(y);level.setBlock(pos,GrabbyRegistry.PLACED_ITEM.get().defaultBlockState().setValue(GrabbyPlacedItemBlock.FACING,s.facing),Block.UPDATE_ALL);
            var host=(GrabbyPlacedItemBlockEntity)level.getBlockEntity(pos);host.setGrabbyPayload(FlourBagWorldGameTests.bag(s.grain,s.portions==19?20:s.portions,s.opened));
            host.setGrabbyState(com.seggellion.britannia_mod.grabbyhands.GrabbyInstanceState.playerPlaced(p.getUUID(),level.getGameTime()));
        }
        created=true;camera(p,s);p.containerMenu.broadcastChanges();return true;
    });age=0;shot=0;}
    static void aimForUse(ServerPlayer p){p.teleportTo(ROOT.getX()+.5,ROOT.getY(),ROOT.getZ()-2.5);ApplianceRecoveryNativeDriver.aim(p,Vec3.atLowerCornerOf(ROOT).add(.5,.55,.5));}
    static void syncAim(Minecraft mc,JsonObject state){mc.player.setYRot(state.get("yaw").getAsFloat());mc.player.setXRot(state.get("pitch").getAsFloat());mc.player.setYHeadRot(mc.player.getYRot());mc.player.setOldPosAndRot();}
    static void camera(ServerPlayer p,Scene s){
        double y=s.tower>1?1:0;
        var feet=s.view.equals("front")?new Vec3(.5,y,-2.5):s.view.equals("side")?new Vec3(3,y,.5):s.view.equals("other-side")?new Vec3(-2,y,.5):s.view.equals("rear")?new Vec3(.5,y,3):new Vec3(.7,s.tower+2.2,-.25);
        p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;p.teleportTo(ROOT.getX()+feet.x,ROOT.getY()+feet.y,ROOT.getZ()+feet.z);
        ApplianceRecoveryNativeDriver.aim(p,Vec3.atLowerCornerOf(ROOT).add(.5,s.tower>1?1.4:.65,.5));
    }
    static JsonObject snapshot(Minecraft mc){
        var p=player(mc);var level=p.serverLevel();var host=FlourBagService.bagAt(level,ROOT);check(host!=null,"Native bag missing");var state=BakingState.read(host.grabbyPayload()).orElseThrow();
        var row=new JsonObject();row.addProperty("scene",index);row.addProperty("grain",state.grain().id());row.addProperty("portions",state.portions());row.addProperty("opened",state.opened());row.addProperty("gameMode",p.gameMode.getGameModeForPlayer().getName());row.addProperty("admin",com.seggellion.britannia_mod.appliance.ApplianceAuthorization.isAdmin(p));row.addProperty("mayBuild",p.getAbilities().mayBuild);row.addProperty("facing",host.getBlockState().getValue(GrabbyPlacedItemBlock.FACING).getName());row.addProperty("feet",p.position().toString());row.addProperty("yaw",p.getYRot());row.addProperty("pitch",p.getXRot());row.addProperty("dayTime",level.getDayTime());row.addProperty("view",scenes.get(index).view);row.addProperty("tower",scenes.get(index).tower);row.addProperty("actualNativeScoop",scenes.get(index).portions==19);row.addProperty("serverRay",ApplianceRecoveryNativeDriver.ray(p.pick(p.blockInteractionRange(),1,false)));row.addProperty("held",p.getMainHandItem().toString());row.addProperty("pressClaimed",BowlEmptyingPressState.holdStartedThisPress(p));row.addProperty("mayInteract",level.mayInteract(p,ROOT));row.addProperty("reachable",p.canInteractWithBlock(ROOT,0));row.addProperty("awaitingTeleport",String.valueOf(((com.seggellion.britannia_mod.mixin.ServerGamePacketListenerAccessorMixin)p.connection).britannia$awaitingPositionFromClient()));return row;
    }
    static void capture(Minecraft mc){capturing=true;var row=server(mc,()->snapshot(mc));var s=scenes.get(index);
        var name=String.format("%02d-%s-%s-p%02d-tower%d-%s.png",index,s.grain.id(),s.opened?"opened":"closed",s.portions,s.tower,s.view);
        row.addProperty("png","screenshots/flour-bags-"+phase+"/"+name);frames.add(row);
        Screenshot.grab(mc.gameDirectory,"flour-bags-"+phase+"/"+name,mc.getMainRenderTarget(),m->mc.execute(()->{capturing=false;save("RUNNING","");}));
    }
    static void save(String status,String reason){if(report==null)return;try{var o=new JsonObject();o.addProperty("status",status);o.addProperty("reason",reason);o.addProperty("scope","Actual Minecraft framebuffers; controlled disposable visual setup. Opened19 scenes use real LocalPlayer/C2S bowl use. No retail launcher or multiplayer claim.");o.add("frames",frames);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(o));}catch(Exception ex){throw new IllegalStateException(ex);}}
    static void finish(Minecraft mc,boolean success,String reason){if(done)return;done=true;save(success?"ACQUIRED_PENDING_REVIEW":"FAILED",reason);com.mojang.logging.LogUtils.getLogger().info("FLOUR_BAG_NATIVE {} {}",success,reason);mc.stop();}
}
