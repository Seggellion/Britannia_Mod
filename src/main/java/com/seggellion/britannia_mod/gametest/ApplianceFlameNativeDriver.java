package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.client.appliance.*;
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

/** Opt-in unpublished disposable-world native framebuffer review; excluded from deployable jars. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class ApplianceFlameNativeDriver {
    record Scene(ApplianceVariant variant,Direction facing,int level,boolean night,String mode){}
    static final List<Scene> scenes=new ArrayList<>();
    static final JsonArray frames=new JsonArray();
    static final Map<ApplianceVariant,ApplianceStructures.Installation> installed=new EnumMap<>(ApplianceVariant.class);
    static int index,age,ready,shot;static boolean started,done,capturing,reset,advance,firstStokeRender;static Path report,world;static String phase;
    static ApplianceStructures.Installation current;
    static <T>T server(Minecraft mc,Supplier<T> action){var ref=new AtomicReference<T>();mc.getSingleplayerServer().executeBlocking(()->ref.set(action.get()));return ref.get();}
    static ServerPlayer player(Minecraft mc){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    static void require(boolean condition,String reason){if(!condition)throw new IllegalStateException(reason);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        phase=System.getProperty("britannia.applianceFlamePhase","");if(phase.isEmpty()||done)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.screen!=null||mc.getSingleplayerServer()==null)return;
        try{
            if(!started){
                if(++ready<40)return;world=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
                require(mc.isLocalServer()&&!mc.getSingleplayerServer().isPublished()&&mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance"),"Unpublished Appliance fixture required");
                var marker=JsonParser.parseString(Files.readString(world.resolve("appliance-fixture.json"))).getAsJsonObject();require(marker.get("fixture_owner").getAsString().equals(mc.player.getUUID().toString()),"Fixture owner mismatch");
                started=true;mc.options.pauseOnLostFocus=false;mc.options.hideGui=true;
                report=mc.gameDirectory.toPath().resolve("appliance-flame-"+phase+".json");Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/flame-"+phase));
                server(mc,()->{var p=player(mc);mc.getSingleplayerServer().getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(p.getGameProfile(),2,false));p.serverLevel().getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,mc.getSingleplayerServer());return true;});
                makeScenes();setup(mc);return;
            }
            if(capturing)return;if(advance){advance=false;if(++index>=scenes.size()){saveResume(mc);finish(mc,true,"");return;}setup(mc);return;}if(++age>1600)throw new IllegalStateException("Scene timeout "+index);
            if(age<30)return;
            var source=server(mc,()->snapshot(mc));var scene=scenes.get(index);var be=(ApplianceBlockEntity)mc.level.getBlockEntity(current.root);
            if(be==null||be.fireLevel()!=source.get("serverLevel").getAsInt()||be.woodUnits()!=source.get("serverWood").getAsInt()||be.effectsBurning()!=source.get("serverBurning").getAsBoolean())return;
            int actual=source.get("serverLevel").getAsInt();int wanted=scene.mode.equals("relight")&&shot>=3?5:scene.mode.equals("stoke")&&shot>=3?scene.level+1:scene.level;
            if(scene.mode.equals("stoke")&&shot>=3&&actual==scene.level || scene.mode.equals("relight")&&shot>=3&&actual==0)return;
            require(actual==wanted || scene.mode.equals("reload")&&actual==0,"Actual server level drifted from declared scene");
            if(!reset){clearVisual(mc,be);reset=true;age=30;return;}
            if(age<40)return;
            if(scene.mode.equals("sequence")){
                if(age<40+shot*4)return;capture(mc,"sequence-"+shot);
                if(++shot<32)return;
            }else if(scene.mode.equals("relight")){
                if(shot==0){capture(mc,"cold-before-ignition");shot=1;return;}
                if(shot==1){server(mc,()->{player(mc).setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));player(mc).containerMenu.broadcastChanges();return true;});shot=2;age=40;return;}
                if(shot==2){if(!mc.player.getMainHandItem().is(Items.FLINT_AND_STEEL))return;
                    mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);var use=Minecraft.class.getDeclaredMethod("startUseItem");use.setAccessible(true);use.invoke(mc);mc.options.keyUse.setDown(false);shot=3;age=40;return;}
                if(shot==3){if(age<44)return;verifyWood(mc,be,5);capture(mc,"first-lit-loaded-pile");shot=4;age=40;return;}
                if(age<190)return;verifyWood(mc,be,5);require(server(mc,()->player(mc).getMainHandItem().getDamageValue())==1,"Native ignition durability differs");capture(mc,"settled-after-ignition");
            }else if((scene.mode.equals("stoke")||scene.mode.equals("capacity"))){
                if(shot==0){capture(mc,"before-add");shot++;return;}
                if(shot==1){server(mc,()->{player(mc).setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.TINDER.get()));player(mc).containerMenu.broadcastChanges();return true;});shot=2;age=40;return;}
                if(shot==2){if(!mc.player.getMainHandItem().is(ApplianceRegistry.TINDER.get()))return;
                    mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);require(mc.hitResult instanceof BlockHitResult,"Stoke ray required");var use=Minecraft.class.getDeclaredMethod("startUseItem");use.setAccessible(true);use.invoke(mc);mc.options.keyUse.setDown(false);shot=3;age=40;return;}
                if(age<48)return;
                int expected=scene.mode.equals("capacity")?10:scene.level+1;
                if(scene.mode.equals("stoke"))require(firstStokeRender,"First authoritative native render did not verify discrete wood");
                else require(server(mc,()->player(mc).getMainHandItem().getCount())==1,"Capacity rejection consumed kindling");
                var after=server(mc,()->snapshot(mc));require(after.get("serverWood").getAsInt()==expected,"Native kindling accounting differs");
                verifyWood(mc,be,expected);capture(mc,scene.mode.equals("capacity")?"capacity-refused":"after-add-snapped");
            }else if(scene.mode.equals("late")){
                verifyWood(mc,be,scene.level);capture(mc,"late-tracking");
            }else capture(mc,"steady");
            advance=true;
        }catch(Throwable ex){finish(mc,false,ex.toString());}
    }
    @SubscribeEvent public static void rendered(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event){
        if(!started||done||firstStokeRender||index>=scenes.size()||!scenes.get(index).mode.equals("stoke")||shot<3)return;
        var mc=Minecraft.getInstance();if(mc.level==null||current==null)return;
        if(mc.level.getBlockEntity(current.root) instanceof ApplianceBlockEntity be&&be.woodUnits()==scenes.get(index).level+1){
            try{verifyWood(mc,be,be.woodUnits());firstStokeRender=true;}catch(Throwable ex){finish(mc,false,"First authoritative render: "+ex);}
        }
    }
    static void makeScenes(){
        if(phase.equals("relight")){for(var v:ApplianceVariant.values())scenes.add(new Scene(v,Direction.NORTH,0,false,"relight"));return;}
        if(phase.equals("preview")){
            for(var v:ApplianceVariant.values())for(int level:new int[]{1,5,10})scenes.add(new Scene(v,Direction.NORTH,level,false,"steady"));
            for(var v:ApplianceVariant.values())scenes.add(new Scene(v,Direction.NORTH,5,false,"close"));return;
        }
        if(phase.equals("reload")){
            for(var v:ApplianceVariant.values())scenes.add(new Scene(v,Direction.NORTH,5,false,"reload"));return;
        }
        if(phase.startsWith("baseline")){
            for(var v:ApplianceVariant.values())for(boolean night:new boolean[]{false,true})scenes.add(new Scene(v,Direction.NORTH,5,night,phase.equals("baselineclose")?"close":"steady"));
        }else{
            for(var v:ApplianceVariant.values())for(int level=0;level<=10;level++)for(boolean night:new boolean[]{false,true})scenes.add(new Scene(v,Direction.NORTH,level,night,"steady"));
            for(var v:ApplianceVariant.values())for(var d:List.of(Direction.EAST,Direction.SOUTH,Direction.WEST))for(int level:new int[]{1,5,10})scenes.add(new Scene(v,d,level,false,"steady"));
            for(var v:ApplianceVariant.values())for(boolean night:new boolean[]{false,true})scenes.add(new Scene(v,Direction.NORTH,5,night,"close"));
            for(var v:ApplianceVariant.values()){scenes.add(new Scene(v,Direction.NORTH,4,false,"stoke"));scenes.add(new Scene(v,Direction.NORTH,10,false,"capacity"));for(int level:new int[]{1,5,10})scenes.add(new Scene(v,Direction.NORTH,level,false,"late"));}
        }
        if(!phase.equals("baselineclose"))for(var v:List.of(ApplianceVariant.COBBLESTONE_FIREPLACE,ApplianceVariant.COBBLESTONE_OVEN))scenes.add(new Scene(v,Direction.NORTH,1,false,"sequence"));
    }
    static void setup(Minecraft mc){server(mc,()->{
        var scene=scenes.get(index);var p=player(mc);var level=p.serverLevel();p.setGameMode(GameType.SURVIVAL);p.getInventory().clearContent();
        var root=new BlockPos(200+scene.variant.ordinal()*8,100,15);
        var e=installed.get(scene.variant);if(e==null){e=ApplianceStructures.get(level).at(root);if(e!=null){require(e.variant==scene.variant&&e.creator.equals(p.getUUID()),"Foreign fixture root refused");installed.put(scene.variant,e);}}
        if(phase.equals("reload")||phase.equals("relight")){
            e=ApplianceStructures.get(level).at(root);require(e!=null&&e.variant==scene.variant,"Saved native fixture missing");
        }else if(e==null||e.facing!=scene.facing){
            if(e!=null)require(ApplianceService.redeed(level,p,e),"Previous fixture removal failed");
            level.getChunk(root);for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            var stand=com.seggellion.britannia_mod.mill.MillGeometry.world(root,scene.facing,new Vec3(.5,0,-3.3));p.teleportTo(stand.x,root.getY(),stand.z);
            ApplianceRecoveryNativeDriver.aim(p,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));p.setOldPosAndRot();p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(scene.variant).get()));
            require(ApplianceService.requestPlacement(p,root.below()),"Native fixture deed refused "+scene);e=ApplianceStructures.get(level).at(root);installed.put(scene.variant,e);
        }
        current=e;var be=ApplianceService.controller(level,e);require(be!=null,"Native controller missing");
        if(!phase.equals("reload")&&!phase.equals("relight")){be.fuel=scene.level==0?ApplianceFuel.restore(4,1200,false):ApplianceFuel.restore(scene.level-1,1200,true);require(ApplianceService.validateWithBudget(level,e),"Native fixture invalid");be.synchronize();ApplianceService.refresh(level,e,be.fuel.ignited());}
        var pos=com.seggellion.britannia_mod.mill.MillGeometry.world(root,scene.facing,new Vec3(.5,0,scene.mode.equals("close")?-1.0:-3.3));p.teleportTo(pos.x,root.getY(),pos.z);
        var aim=com.seggellion.britannia_mod.mill.MillGeometry.world(root,scene.facing,new Vec3(.5,scene.variant.kind()==ApplianceKind.OVEN?.55:.85,.75));
        ApplianceRecoveryNativeDriver.aim(p,aim);p.setOldPosAndRot();
        if((scene.mode.equals("stoke")||scene.mode.equals("capacity")||scene.mode.equals("relight"))){
            boolean hit=false;outer:for(var cell:e.cells.keySet())for(var box:level.getBlockState(cell).getShape(level,cell).toAabbs()){
                ApplianceRecoveryNativeDriver.aim(p,box.getCenter().add(cell.getX(),cell.getY(),cell.getZ()));p.setOldPosAndRot();
                if(p.pick(p.blockInteractionRange(),1,false) instanceof BlockHitResult ray&&ray.getType()==HitResult.Type.BLOCK&&e.cells.containsKey(ray.getBlockPos())){hit=true;break outer;}
            }require(hit,"Reachable native kindling control required");
        }
        p.setGameMode(GameType.ADVENTURE);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.containerMenu.broadcastChanges();
        level.setDayTime(scene.night?18000:6000);p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(),level.getDayTime(),false));return true;
    });age=0;shot=0;reset=false;firstStokeRender=false;}
    static void clearVisual(Minecraft mc,ApplianceBlockEntity be)throws Exception{var renderer=mc.getBlockEntityRenderDispatcher().getRenderer(be);var f=ApplianceFireRenderer.class.getDeclaredField("visuals");f.setAccessible(true);((Map<?,?>)f.get(renderer)).remove(be);}
    static void verifyWood(Minecraft mc,ApplianceBlockEntity be,int n)throws Exception{var renderer=mc.getBlockEntityRenderDispatcher().getRenderer(be);var f=ApplianceFireRenderer.class.getDeclaredField("visuals");f.setAccessible(true);var state=(ApplianceFireVisualState)((Map<?,?>)f.get(renderer)).get(be);require(state!=null&&state.woodUnits(0)==n&&state.woodUnits(.5f)==n&&state.woodUnits(1)==n,"Native wood interpolated or overshot");}
    static JsonObject snapshot(Minecraft mc){var p=player(mc);var level=p.serverLevel();var be=ApplianceService.controller(level,current);var o=new JsonObject();var s=scenes.get(index);
        o.addProperty("scene",index);o.addProperty("material",s.variant.name());o.addProperty("facing",s.facing.name());o.addProperty("requestedLevel",s.level);o.addProperty("night",s.night);o.addProperty("mode",s.mode);o.addProperty("root",current.root.toShortString());o.addProperty("installation",current.id.toString());o.addProperty("geometry",current.geometryVersion);o.addProperty("serverLevel",be.fireLevel());o.addProperty("serverBlockFireLevel",be.getBlockState().getValue(ApplianceRootBlock.FIRE_LEVEL));o.addProperty("heldKindling",p.getMainHandItem().is(ApplianceRegistry.TINDER.get())?p.getMainHandItem().getCount():0);o.addProperty("serverWood",be.woodUnits());o.addProperty("serverBurning",be.effectsBurning());o.addProperty("remainingTicks",be.remainingActiveTicks());o.addProperty("serverUnits",ApplianceHeat.state(be.fuel).effectiveUnits());o.addProperty("clock",level.getGameTime());o.addProperty("dayTime",level.getDayTime());o.addProperty("feet",p.position().toString());o.addProperty("yaw",p.getYRot());o.addProperty("pitch",p.getXRot());return o;}
    static void capture(Minecraft mc,String label)throws Exception{capturing=true;var row=server(mc,()->snapshot(mc));var be=(ApplianceBlockEntity)mc.level.getBlockEntity(current.root);row.addProperty("clientLevel",be.fireLevel());row.addProperty("clientWood",be.woodUnits());row.addProperty("predictedUnits",be.predictedFuelUnits(.5f));var vr=mc.getBlockEntityRenderDispatcher().getRenderer(be);var vf=ApplianceFireRenderer.class.getDeclaredField("visuals");vf.setAccessible(true);var vs=(ApplianceFireVisualState)((Map<?,?>)vf.get(vr)).get(be);require(vs!=null,"Native renderer cache absent");row.addProperty("observedVisualIntensity",vs.intensity(.5f));row.addProperty("phase",label);row.addProperty("firstAuthoritativeStokeRenderChecked",firstStokeRender);
        boolean isolated=false;
        if(scenes.get(index).level==5){
            var poses=new com.mojang.blaze3d.vertex.PoseStack();poses.translate(.13,.27,.39);var before=new org.joml.Matrix4f(poses.last().pose());
            try(var memory=new com.mojang.blaze3d.vertex.ByteBufferBuilder(8192)){mc.getBlockEntityRenderDispatcher().getRenderer(be).render(be,.5f,poses,net.minecraft.client.renderer.MultiBufferSource.immediate(memory),15728880,0);}
            require(poses.last().pose().equals(before),"Flame/wood renderer leaked its transform");isolated=true;
        }
        row.addProperty("matrixIsolation",isolated);var s=scenes.get(index);var name=String.format("%03d-%s-%s-L%02d-%s-%s-%s.png",index,s.variant.name().toLowerCase(),s.facing.name().toLowerCase(),s.level,s.night?"night":"day",s.mode,label);row.addProperty("png","screenshots/flame-"+phase+"/"+name);frames.add(row);
        Screenshot.grab(mc.gameDirectory,"flame-"+phase+"/"+name,mc.getMainRenderTarget(),m->mc.execute(()->{capturing=false;save("RUNNING","");}));}
    static void saveResume(Minecraft mc){if(phase.startsWith("baseline")||phase.equals("reload")||phase.equals("relight"))return;server(mc,()->{for(var e:installed.values()){var level=player(mc).serverLevel();var be=ApplianceService.controller(level,e);be.fuel=ApplianceFuel.restore(4,1200,true);be.synchronize();ApplianceService.refresh(level,e,true);}return true;});}
    static void save(String status,String reason){if(report==null)return;try{var o=new JsonObject();o.addProperty("status",status);o.addProperty("reason",reason);o.addProperty("scope","Native Minecraft framebuffers with authoritative server fuel/levels and real BER. Controlled disposable fixture setup and cache reset for comparable steady/late tracking; native use for stoking. No elapsed-fuel, retail-launcher, multiplayer or FPS claim.");o.add("frames",frames);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(o));}catch(Exception e){throw new IllegalStateException(e);}}
    static void finish(Minecraft mc,boolean success,String why){if(done)return;done=true;save(success?"ACQUIRED_PENDING_REVIEW":"FAILED",why);com.mojang.logging.LogUtils.getLogger().info("APPLIANCE_FLAME_NATIVE {} {}",success,why);mc.stop();}
}
