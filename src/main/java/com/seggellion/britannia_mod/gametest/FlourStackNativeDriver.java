package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.*;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Disposable native C2S Adventure check and comparable one/two/three/four side framebuffers. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class FlourStackNativeDriver {
    static final BlockPos ROOT=new BlockPos(688,100,32);
    static final Grain[] GRAINS={Grain.WHEAT,Grain.RYE,Grain.BRITANNIA_WHEAT,Grain.CORN};
    static final JsonArray frames=new JsonArray(),checks=new JsonArray();
    static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    static List<ItemStack> paid;
    static int ready,step,stage,age;static boolean started,done,capturing,advance;
    static Path report;
    static Vec3 useTarget;
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST,receiveCanceled=true)
    public static void trace(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e){
        if(!started||done||!System.getProperty("britannia.flourBagNativePhase","").equals("shallow"))return;
        com.mojang.logging.LogUtils.getLogger().info("SHALLOW_NATIVE_EVENT step={} client={} held={} shift={} ray={} actual={} canceled={} result={}",
            step,e.getLevel().isClientSide,e.getItemStack(),e.getEntity().isShiftKeyDown(),ApplianceRecoveryNativeDriver.ray(e.getHitVec()),
            ApplianceRecoveryNativeDriver.ray(e.getEntity().pick(e.getEntity().blockInteractionRange(),1,false)),e.isCanceled(),e.getCancellationResult());
    }
    static void check(boolean b,String s){if(!b)throw new IllegalStateException(s);}
    static <T>T server(Minecraft mc,Supplier<T> f){return FlourBagNativeDriver.server(mc,f);}
    static ServerPlayer p(Minecraft mc){return FlourBagNativeDriver.player(mc);}
    static GrabbyPlacedItemBlockEntity host(Minecraft mc,BlockPos pos){return FlourBagService.bagAt(p(mc).serverLevel(),pos);}
    static int count(Minecraft mc){return server(mc,()->{var a=host(mc,ROOT);var b=host(mc,ROOT.above());return(a==null?0:a.flourBags().size())+(b==null?0:b.flourBags().size());});}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!System.getProperty("britannia.flourBagNativePhase","").equals("shallow")||done)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.screen!=null||mc.getSingleplayerServer()==null)return;
        try{
            if(!started){if(++ready<50)return;init(mc);return;}
            if(capturing)return;
            if(advance){advance=false;step++;stage=0;age=0;}
            if(++age>500)throw new IllegalStateException("Native stack timeout step="+step+" stage="+stage+" count="+count(mc));
            if(step<=3){place(mc,step);return;}
            if(step==4){action(mc,false,ROOT.above(),1.0/6,ItemStack.EMPTY,()->count(mc)==4&&server(mc,()->FlourBagService.closedStack(host(mc,ROOT.above()))),"Upper single must be separated before opening",true);return;}
            if(step==5){action(mc,true,ROOT,.5,ItemStack.EMPTY,()->count(mc)==4,"Supporting position pickup refuses",true);return;}
            if(step==6){action(mc,true,ROOT.above(),1.0/6,ItemStack.EMPTY,()->count(mc)==3&&server(mc,()->ItemStack.matches(paid.get(3),p(mc).getMainHandItem())),"Fourth sack exact Adventure pickup",true);return;}
            if(step==7){action(mc,true,ROOT,.9,ItemStack.EMPTY,()->count(mc)==2&&server(mc,()->ItemStack.matches(paid.get(2),p(mc).getMainHandItem())),"Three to two exact top pickup",true);return;}
            if(step==8){action(mc,false,ROOT,.3,ItemStack.EMPTY,()->count(mc)==2&&server(mc,()->FlourBagService.closedStack(host(mc,ROOT))),"Multiple sacks refuse opening",true);return;}
            if(step==9){action(mc,true,ROOT,.5,ItemStack.EMPTY,()->count(mc)==1&&server(mc,()->ItemStack.matches(paid.get(1),p(mc).getMainHandItem())),"Two to one exact top pickup",true);return;}
            if(step==10){action(mc,false,ROOT,1.0/6,ItemStack.EMPTY,()->server(mc,()->BakingState.read(host(mc,ROOT).grabbyPayload()).orElseThrow().opened()),"One closed sack opens upright",false);return;}
            if(step==11){action(mc,false,ROOT,.5,new ItemStack(ItemRegistry.EMPTY_BOWL.get()),()->server(mc,()->BakingState.read(host(mc,ROOT).grabbyPayload()).orElseThrow().portions()==19&&p(mc).getMainHandItem().is(ItemRegistry.FLOUR_BOWL.get())),"Native scoop retains nineteen portions",false);return;}
            if(step==12){action(mc,false,ROOT,.8,paid.get(3),()->count(mc)==1&&server(mc,()->ItemStack.matches(paid.get(3),p(mc).getMainHandItem())&&!FlourBagService.supported(p(mc).serverLevel(),ROOT.above())),"Opened sack refuses closed stacking",false);return;}
            if(step==13){action(mc,true,ROOT,.5,ItemStack.EMPTY,()->count(mc)==0&&server(mc,()->BakingState.read(p(mc).getMainHandItem()).orElseThrow().portions()==19),"Opened nineteen-portion pickup",false);return;}
            finish(mc,true,"");
        }catch(Throwable e){finish(mc,false,e.toString());}
    }
    static void init(Minecraft mc)throws Exception{
        var world=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
        check(mc.isLocalServer()&&!mc.getSingleplayerServer().isPublished()&&mc.gameDirectory.getCanonicalFile().getName().startsWith("flour-bags-native"),"Disposable canonical flour profile required");
        var marker=JsonParser.parseString(Files.readString(world.resolve("appliance-fixture.json"))).getAsJsonObject();
        check(marker.get("fixture_owner").getAsString().equals(mc.player.getUUID().toString()),"Fixture owner mismatch");
        report=mc.gameDirectory.toPath().resolve("flour-stacks-native.json");check(!Files.exists(report),"Native proof already exists");
        Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/flour-stacks"));
        mc.options.pauseOnLostFocus=false;mc.options.hideGui=true;
        paid=Arrays.stream(GRAINS).map(g->FlourBagWorldGameTests.bag(g,20,false)).toList();
        server(mc,()->{
            var p=p(mc);var l=p.serverLevel();p.setGameMode(GameType.ADVENTURE);p.setNoGravity(true);p.getInventory().clearContent();
            mc.getSingleplayerServer().getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(p.getGameProfile(),0,false));
            l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,mc.getSingleplayerServer());l.setDayTime(6000);
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(l.getGameTime(),6000,false));
            for(int x=-4;x<=5;x++)for(int z=-4;z<=4;z++){
                var pos=ROOT.offset(x,-1,z);check(l.isEmptyBlock(pos)||l.getBlockState(pos).is(Blocks.STONE),"Occupied native floor refused");l.setBlock(pos,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            }
            // Lower camera feet below the display floor, leaving its eye at .94 for a true side view.
            for(int x=0;x<=2;x++)for(int z=-4;z<=-3;z++)l.setBlock(ROOT.offset(x,-1,z),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            check(l.isEmptyBlock(ROOT)&&l.isEmptyBlock(ROOT.above())&&l.isEmptyBlock(ROOT.east(2)),"Native scene occupied");
            // A real 16-voxel block immediately beside the scene is the unchanged vertical reference.
            l.setBlock(ROOT.east(2),Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),Block.UPDATE_ALL);
            return true;
        });started=true;age=0;
    }
    static void prepare(Minecraft mc,boolean sneak,BlockPos pos,double y,ItemStack item){
        useTarget=Vec3.atLowerCornerOf(pos).add(.5,y,.5);mc.options.keyShift.setDown(sneak);
        server(mc,()->{
        var p=p(mc);p.getInventory().clearContent();p.setItemInHand(InteractionHand.MAIN_HAND,item.copy());p.setShiftKeyDown(sneak);
        p.setDeltaMovement(Vec3.ZERO);p.teleportTo(ROOT.getX()+.5,ROOT.getY(),ROOT.getZ()-2.5);
        ApplianceRecoveryNativeDriver.aim(p,useTarget);p.containerMenu.broadcastChanges();return true;
    });stage=1;age=0;}
    static boolean invoke(Minecraft mc){
        // Keep the ordinary client look packets stable before using. Updating server rotation and
        // clicking in the same tick lets an already queued older look packet overwrite that aim.
        var delta=useTarget.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90));
        mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));mc.player.setOldPosAndRot();
        if(age<30)return false;
        var expected=server(mc,()->p(mc).getMainHandItem().copy());if(!ItemStack.matches(expected,mc.player.getMainHandItem()))return false;
        mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(mc.hitResult instanceof BlockHitResult,"Native physical ray missing");
        boolean stable=server(mc,()->{
            var ray=p(mc).pick(p(mc).blockInteractionRange(),1,false);
            return ray instanceof BlockHitResult remote && mc.hitResult instanceof BlockHitResult local
                && remote.getBlockPos().equals(local.getBlockPos()) && remote.getDirection()==local.getDirection()
                && remote.getLocation().distanceToSqr(local.getLocation())<.0025
                && ((com.seggellion.britannia_mod.mixin.ServerGamePacketListenerAccessorMixin)p(mc).connection).britannia$awaitingPositionFromClient()==null;
        });if(!stable)return false;
        server(mc,()->{BowlEmptyingPressState.release(p(mc));return true;});BowlEmptyingPressState.release(mc.player);
        com.mojang.logging.LogUtils.getLogger().info("SHALLOW_NATIVE_USE step={} clientRay={} serverRay={} clientShift={} serverShift={}",step,
            ApplianceRecoveryNativeDriver.ray(mc.hitResult),server(mc,()->ApplianceRecoveryNativeDriver.ray(p(mc).pick(p(mc).blockInteractionRange(),1,false))),mc.player.isShiftKeyDown(),server(mc,()->p(mc).isShiftKeyDown()));
        try{var method=Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(mc);}
        catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}
        mc.options.keyUse.setDown(false);stage=2;age=0;return true;
    }
    static void place(Minecraft mc,int i){
        if(stage==0){prepare(mc,false,i==3?ROOT.above():ROOT,i==3?0:i/3.0,paid.get(i));return;}
        if(stage==1){invoke(mc);return;}
        if(stage==2){
            if(age<20||count(mc)!=i+1)return;
            server(mc,()->{
                var l=p(mc).serverLevel();var lower=host(mc,ROOT);int n=Math.min(3,i+1);
                check(FlourBagService.sameBags(paid.subList(0,n),lower.flourBags()),"Native mixed payload components differ");
                for(var shape:List.of(l.getBlockState(ROOT).getShape(l,ROOT),l.getBlockState(ROOT).getCollisionShape(l,ROOT)))check(Math.abs(shape.max(Direction.Axis.Y)-n/3.0)<1e-10,"Native collision/selection differs from layer height");
                if(i<3)for(var mode:List.of(ClipContext.Block.OUTLINE,ClipContext.Block.COLLIDER)){
                    var ray=l.clip(new ClipContext(Vec3.atLowerCornerOf(ROOT).add(.5,2,.5),Vec3.atLowerCornerOf(ROOT).add(.5,-.05,.5),mode,ClipContext.Fluid.NONE,p(mc)));
                    check(ray.getType()==HitResult.Type.BLOCK&&ray.getBlockPos().equals(ROOT)&&Math.abs(ray.getLocation().y-ROOT.getY()-n/3.0)<1e-9,"Native outline/collider ray retains wrong height");
                    var bounds=new AABB(ROOT.getX()+.4,ROOT.getY()+n/3.0+.001,ROOT.getZ()+.4,ROOT.getX()+.6,ROOT.getY()+n/3.0+.05,ROOT.getZ()+.6);
                    check(l.noCollision(p(mc),bounds),"Native collision exists above actual top");
                    check(!l.noCollision(p(mc),bounds.move(0,-.051,0)),"Native top does not physically collide");
                }
                check(p(mc).getMainHandItem().isEmpty()&&p(mc).gameMode.getGameModeForPlayer()==GameType.ADVENTURE&&!p(mc).getAbilities().mayBuild,"Native Adventure payment/permission differs");
                if(i==3)check(FlourBagService.sameBags(List.of(paid.get(3)),host(mc,ROOT.above()).flourBags()),"Fourth native identity differs");return true;
            });record("Native Adventure placement, exact mixed payloads and selection/collision "+(i+1));camera(mc);stage=3;age=0;return;
        }
        if(age<35||!synced(mc))return;capture(mc,"side-"+(i+1)+"-bags");advance=true;
    }
    static void action(Minecraft mc,boolean sneak,BlockPos pos,double y,ItemStack held,Supplier<Boolean> result,String name,boolean closed){
        if(stage==0){prepare(mc,sneak,pos,y,held);return;}
        if(stage==1){invoke(mc);return;}
        if(stage==2){if(age<30||!result.get())return;record(name);camera(mc);stage=3;age=0;return;}
        if(age<30||!synced(mc))return;
        if(step==10||step==11)capture(mc,step==10?"opened-upright":"opened-after-scoop-19");
        advance=true;
    }
    static boolean synced(Minecraft mc){return server(mc,()->{
        for(var pos:List.of(ROOT,ROOT.above())){
            var remote=host(mc,pos);var local=FlourBagService.bagAt(mc.level,pos);
            if((remote==null)!=(local==null))return false;
            if(remote!=null&&!FlourBagService.sameBags(remote.flourBags(),local.flourBags()))return false;
        }return true;
    });}
    static void camera(Minecraft mc){server(mc,()->{
        var p=p(mc);p.setDeltaMovement(Vec3.ZERO);p.teleportTo(ROOT.getX()+1.4,ROOT.getY()-.68,ROOT.getZ()-4.0);
        ApplianceRecoveryNativeDriver.aim(p,Vec3.atLowerCornerOf(ROOT).add(1.4,.94,.5));return true;
    });var angles=server(mc,()->new float[]{p(mc).getYRot(),p(mc).getXRot()});mc.player.setYRot(angles[0]);mc.player.setXRot(angles[1]);mc.player.setOldPosAndRot();}
    static void record(String name){checks.add(name);}
    static void capture(Minecraft mc,String name){
        capturing=true;var row=new JsonObject();row.addProperty("png","screenshots/flour-stacks/"+name+".png");row.addProperty("bags",count(mc));row.addProperty("referenceBlockHeightVoxels",16);row.addProperty("camera","fixed horizontal front/side; one actual chiseled stone-brick block beside sacks");
        row.add("savedPayloads",server(mc,()->{var a=new JsonArray();for(var pos:List.of(ROOT,ROOT.above())){var host=host(mc,pos);if(host!=null)for(var item:host.flourBags())a.add(item.save(p(mc).registryAccess()).toString());}return a;}));frames.add(row);
        Screenshot.grab(mc.gameDirectory,"flour-stacks/"+name+".png",mc.getMainRenderTarget(),m->mc.execute(()->{capturing=false;save("RUNNING","");}));
    }
    static void save(String status,String reason){if(report==null)return;try{var j=new JsonObject();j.addProperty("status",status);j.addProperty("reason",reason);j.addProperty("scope","Native Minecraft1.21.1 NeoForge21.1.72; LocalPlayer C2S Adventure actions, exact server payloads plus synced client state and actual framebuffers. Development runtime, not a retail launcher claim.");j.add("checks",checks);j.add("frames",frames);Files.writeString(report,JSON.toJson(j));}catch(Exception e){throw new IllegalStateException(e);}}
    static void finish(Minecraft mc,boolean pass,String reason){if(done)return;done=true;mc.options.keyShift.setDown(false);mc.options.keyUse.setDown(false);save(pass?"ACQUIRED_PENDING_REVIEW":"FAILED",reason);com.mojang.logging.LogUtils.getLogger().info("SHALLOW_NATIVE {} {}",pass,reason);mc.stop();}
}
