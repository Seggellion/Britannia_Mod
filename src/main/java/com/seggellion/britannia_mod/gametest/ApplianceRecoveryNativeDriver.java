package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.client.appliance.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.mill.MillGeometry;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in, disposable native graphics/input qualification. Removed from deployable jars. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class ApplianceRecoveryNativeDriver {
    record Case(String kind,ApplianceVariant variant,Direction facing,boolean lit,int heat){}
    static final List<Case> cases=new ArrayList<>();
    static {cases.add(new Case("legacy",ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH,true,4072));
        for(var v:List.of(ApplianceVariant.COBBLESTONE_OVEN,ApplianceVariant.SANDSTONE_OVEN))for(var d:Direction.Plane.HORIZONTAL)for(boolean lit:List.of(false,true))cases.add(new Case("loaf",v,d,lit,(cases.size()%8)*600));
        for(int stage=0;stage<8;stage++)cases.add(new Case("loaf",ApplianceVariant.SANDSTONE_OVEN,Direction.EAST,false,stage*600));
        for(int heat:new int[]{0,713,1200})cases.add(new Case("barley",ApplianceVariant.COBBLESTONE_OVEN,Direction.SOUTH,false,heat));
        for(var v:List.of(ApplianceVariant.COBBLESTONE_FIREPLACE,ApplianceVariant.SANDSTONE_OVEN))cases.add(new Case("wood",v,Direction.NORTH,false,0));
        cases.add(new Case("save",ApplianceVariant.SANDSTONE_OVEN,Direction.WEST,false,2399));
    }
    static int index,stage,ticks,ready;static boolean started,done,capturing,used;static Path report,world;
    static final JsonArray rows=new JsonArray();static JsonObject meta;static ApplianceStructures.Installation installation;
    static ItemStack expected=ItemStack.EMPTY;static String rootState;static boolean reload;
    static void check(boolean value,String text){if(!value)throw new IllegalStateException(text);}
    static <T>T server(Minecraft mc,Supplier<T> work){var ref=new AtomicReference<T>();mc.getSingleplayerServer().executeBlocking(()->ref.set(work.get()));return ref.get();}
    static ServerPlayer player(Minecraft mc){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    static BlockPos cavity(){return ApplianceCorrectedGeometry.cavity(installation.root,installation.facing,installation.geometryVersion);}
    static Case spec(){return cases.get(index);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mode=System.getProperty("britannia.applianceRecoveryPhase","");if(mode.isEmpty()||done)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.gameMode==null||mc.getSingleplayerServer()==null||mc.screen!=null&&!(started&&reload&&stage>=12))return;
        try {
            if(!started){if(!mc.isLocalServer()||mc.getSingleplayerServer().isPublished()||!mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance")||++ready<40)return;
                world=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);var marker=JsonParser.parseString(Files.readString(world.resolve("appliance-fixture.json"))).getAsJsonObject();
                check(marker.get("fixture_owner").getAsString().equals(mc.player.getUUID().toString()),"Disposable fixture owner required");
                started=true;reload=mode.equals("reload");mc.options.pauseOnLostFocus=false;
                report=mc.gameDirectory.toPath().resolve(reload?"appliance-recovery-reload.json":"appliance-recovery-native.json");
                Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/appliance-recovery"));
                if(reload){index=cases.size()-1;var saved=JsonParser.parseString(Files.readString(world.resolve("appliance-recovery-resume.json"))).getAsJsonObject();
                    server(mc,()->{installation=ApplianceStructures.get(player(mc).serverLevel()).byId(UUID.fromString(saved.get("installation").getAsString()));check(installation!=null,"Reload journal absent");var food=(BakingContentBlockEntity)player(mc).serverLevel().getBlockEntity(cavity());check(food!=null&&food.payload().save(player(mc).registryAccess()).toString().equals(saved.get("payload").getAsString()),"Reload payload changed");expected=food.payload();rootState=player(mc).serverLevel().getBlockState(installation.root).toString();check(rootState.equals(saved.get("root").getAsString()),"Reload orientation/state changed");return true;});}
                setup(mc);return;
            }
            if(capturing)return;
            if(reload&&stage>=12){
                if(++ticks<25)return;
                if(stage==12){mc.player.setYRot(meta.get("yaw").getAsFloat());mc.player.setXRot(meta.get("pitch").getAsFloat());mc.player.setYHeadRot(meta.get("yaw").getAsFloat());mc.player.yHeadRotO=meta.get("yaw").getAsFloat();mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);invoke(mc,"startUseItem");stage=13;ticks=0;return;}
                if(stage==13){check(mc.screen instanceof com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen,"Native axe did not open confirmation");capture(mc,"admin-axe-confirmation");stage=14;ticks=0;return;}
                if(stage==14){check(mc.screen instanceof com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen,"Confirmation vanished");var button=mc.screen.children().stream().filter(w->w instanceof net.minecraft.client.gui.components.Button a&&a.getMessage().getString().equals(net.minecraft.network.chat.Component.translatable("screen.britannia_mod.grabby.redeed.yes").getString())).map(w->(net.minecraft.client.gui.components.Button)w).findFirst().orElseThrow();mc.screen.mouseClicked(button.getX()+button.getWidth()/2d,button.getY()+button.getHeight()/2d,0);stage=15;ticks=0;return;}
                if(stage==15){server(mc,()->{var p=player(mc);check(ApplianceStructures.get(p.serverLevel()).byId(installation.id)==null,"Native confirm left installation");var items=BakingInventoryPlan.snapshot(p);check(items.stream().filter(a->a.is(ApplianceRegistry.DEEDS.get(installation.variant).get())).mapToInt(ItemStack::getCount).sum()==1,"Native deed payout differs");check(items.stream().filter(a->ItemStack.matches(a,expected)).count()==1,"Native removal lost recovered loaf");return true;});capture(mc,"admin-axe-restored");stage=16;ticks=0;return;}
                finish(mc,true,"");return;
            }
            if(++ticks>1800)throw new IllegalStateException("Native stage timeout "+index+"/"+stage);
            if(ticks<25)return;
            if(mc.player.position().distanceToSqr(new Vec3(meta.get("feetX").getAsDouble(),meta.get("feetY").getAsDouble(),meta.get("feetZ").getAsDouble()))>.04)return;
            mc.player.setYRot(meta.get("yaw").getAsFloat());mc.player.setXRot(meta.get("pitch").getAsFloat());mc.player.setYHeadRot(meta.get("yaw").getAsFloat());mc.player.yHeadRotO=meta.get("yaw").getAsFloat();mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);
            if(!used){check(mc.hitResult instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK,"Native mouth ray missed");
                capture(mc,"before");used=true;return;}
            if(ticks==26)return;
            if(stage==0){stage=1;ticks=0;invoke(mc,"startUseItem");mc.options.keyUse.setDown(false);return;}
            if(stage==1){
                var s=server(mc,()->snapshot(mc));var kind=spec().kind;
                if(kind.equals("legacy")||reload){check(s.get("food").getAsString().isEmpty()&&s.get("main").getAsString().equals(s.get("expected").getAsString()),"Native legacy/reload extraction lost exact payload");capture(mc,"recovered");
                    if(reload){meta=server(mc,()->{var p=player(mc);p.getInventory().setItem(1,p.getMainHandItem().copy());p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.TWO_HANDED_AXE.get()));p.containerMenu.broadcastChanges();return snapshot(mc);});stage=12;ticks=0;return;}
                    stage=8;return;}
                if(kind.equals("wood")){verifyWood(mc,3);capture(mc,"wood-snapped");server(mc,()->{player(mc).setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));player(mc).containerMenu.broadcastChanges();return true;});stage=6;ticks=0;used=false;return;}
                check(!s.get("food").getAsString().isEmpty()&&s.get("root").getAsString().equals(rootState),"Native insert changed root or failed");
                if(mc.hitResult instanceof BlockHitResult attackHit&&StructuralMiningProtection.protects(mc.level.getBlockState(attackHit.getBlockPos()))) {
                    var clear=net.minecraft.client.particle.ParticleEngine.class.getDeclaredMethod("clearParticles");clear.setAccessible(true);clear.invoke(mc.particleEngine);mc.player.swinging=false;invoke(mc,"startAttack");check(!mc.player.swinging&&!mc.gameMode.isDestroying()&&Integer.parseInt(mc.particleEngine.countParticles())==0,"Protected mouth attack produced effects");
                }
                var food=(BakingContentBlockEntity)mc.level.getBlockEntity(cavity());check(food!=null&&food.getBlockState().getValue(BakingContentBlock.FACING)==installation.facing,"Client content facing differs");
                var poses=new PoseStack();poses.translate(.13,.27,.39);var before=new org.joml.Matrix4f(poses.last().pose());
                var renderer=mc.getBlockEntityRenderDispatcher().getRenderer(food);try(var memory=new com.mojang.blaze3d.vertex.ByteBufferBuilder(4096)){renderer.render(food,.5f,poses,net.minecraft.client.renderer.MultiBufferSource.immediate(memory),15728880,0);}check(poses.last().pose().equals(before),"Content renderer leaked matrix");
                capture(mc,"inserted");
                if(kind.equals("save")){server(mc,()->{var saved=snapshot(mc);try{Files.writeString(world.resolve("appliance-recovery-resume.json"),new GsonBuilder().setPrettyPrinting().create().toJson(saved));}catch(Exception ex){throw new IllegalStateException(ex);}return true;});stage=9;return;}
                server(mc,()->{var p=player(mc);p.setItemInHand(InteractionHand.MAIN_HAND,ApplianceThreeFixTests.loaf(0));p.containerMenu.broadcastChanges();return true;});stage=2;ticks=0;used=false;return;
            }
            if(stage==2){stage=3;ticks=0;invoke(mc,"startUseItem");return;}
            if(stage==3){check(!mc.player.isUsingItem(),"Occupied oven fell through to eating");
                var overlay=net.minecraft.client.gui.Gui.class.getDeclaredField("overlayMessageString");overlay.setAccessible(true);var message=(net.minecraft.network.chat.Component)overlay.get(mc.gui);check(message!=null&&message.getString().equals(net.minecraft.network.chat.Component.translatable("message.britannia_mod.baking_occupied").getString()),"Occupied use produced unrelated feedback: "+message);check(server(mc,()->player(mc).getMainHandItem().getCount())==1,"Occupied oven consumed second loaf");capture(mc,"occupied");
                server(mc,()->{var p=player(mc);var food=(BakingContentBlockEntity)p.serverLevel().getBlockEntity(cavity());expected=food.payload();p.getInventory().clearContent();p.containerMenu.broadcastChanges();return true;});stage=4;ticks=0;used=false;return;}
            if(stage==4){stage=5;ticks=0;invoke(mc,"startUseItem");return;}
            if(stage==5){var s=server(mc,()->snapshot(mc));check(s.get("food").getAsString().isEmpty(),"Native mouth extraction failed");
                server(mc,()->{var p=player(mc);var outputs=BakingOvenService.outputs(expected);for(var out:outputs)check(BakingInventoryPlan.snapshot(p).stream().anyMatch(a->sameContent(out,a,spec().lit)),"Extracted payload/container differs");return true;});
                check(s.get("root").getAsString().equals(rootState),"Native extract rotated structure");capture(mc,"extracted");stage=8;return;}
            if(stage==6||stage==10){stage++;ticks=0;invoke(mc,"startUseItem");return;}
            if(stage==7){var be=(ApplianceBlockEntity)mc.level.getBlockEntity(installation.root);check(be!=null&&be.effectsBurning(),"Native ignition failed");capture(mc,"flame-active");server(mc,()->{player(mc).setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.TINDER.get()));player(mc).containerMenu.broadcastChanges();return true;});stage=10;ticks=0;used=false;return;}
            if(stage==11){verifyWood(mc,4);var be=(ApplianceBlockEntity)mc.level.getBlockEntity(installation.root);check(be.effectsBurning(),"Stoking disabled combustion");capture(mc,"lit-wood-snapped-flame-active");stage=8;return;}
            if(stage==8){if(reload||++index>=cases.size()){finish(mc,true,"");return;}setup(mc);}
            else if(stage==9)finish(mc,true,"");
        }catch(Throwable failure){finish(mc,false,failure.toString());}
    }
    static void setup(Minecraft mc){meta=server(mc,()->{
        var p=player(mc);var level=p.serverLevel();var c=spec();p.setNoGravity(true);p.setGameMode(GameType.SURVIVAL);
        if(c.kind.equals("legacy")){
            installation=ApplianceStructures.get(level).at(new BlockPos(12,100,-14));check(installation!=null,"Actual trapped owner-copy oven missing");
            var pos=ApplianceCorrectedGeometry.access(installation.root,installation.facing,installation.geometryVersion);check(level.getBlockEntity(pos) instanceof com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity,"Actual trapped generic host missing");expected=((com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity)level.getBlockEntity(pos)).grabbyPayload().copy();
        }else if(!reload){
            if(installation!=null&&ApplianceStructures.get(level).byId(installation.id)!=null)check(ApplianceService.redeed(level,p,installation),"Previous native fixture did not recover");
            var root=new BlockPos(200,100,15);level.getChunk(root);for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            var eye=MillGeometry.world(root,c.facing,new Vec3(.5,1.62,-2.5));p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);aim(p,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));p.setOldPosAndRot();p.getInventory().clearContent();p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(c.variant).get()));
            check(ApplianceAuthorization.isAdmin(p)&&ApplianceService.requestPlacement(p,root.below()),"Native admin wilderness deed placement failed");installation=ApplianceStructures.get(level).at(root);
            var be=ApplianceService.controller(level,installation);be.fuel.addTinder();be.fuel.addTinder();if(c.lit){check(ApplianceService.validateWithBudget(level,installation)&&be.fuel.ignite(),"Fixture heat refused");}be.synchronize();ApplianceService.refresh(level,installation,be.fuel.ignited());
        }
        p.getInventory().clearContent();p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        if(!reload&&!c.kind.equals("legacy")){
            var paid=c.kind.equals("barley")?new ItemStack(ItemRegistry.SOAKING_BARLEY_BOWL.get()):ApplianceThreeFixTests.loaf(c.heat);
            if(c.kind.equals("barley"))new BakingState(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,1,6000,c.heat).write(paid);
            p.setItemInHand(InteractionHand.MAIN_HAND,c.kind.equals("wood")?new ItemStack(ApplianceRegistry.TINDER.get(),3):paid);
        }
        var root=installation.root;var eye=MillGeometry.world(root,installation.facing,new Vec3(.5,1.62,-2.5));p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);
        var access=ApplianceCorrectedGeometry.access(root,installation.facing,installation.geometryVersion);aim(p,new Vec3(access.getX()+.5,access.getY()-.01,access.getZ()+.5));p.setOldPosAndRot();if(!reload&&!c.kind.equals("legacy"))p.setGameMode(switch(index%3){case 0->GameType.CREATIVE;case 1->GameType.ADVENTURE;default->GameType.SURVIVAL;});
        if(c.kind.equals("wood")) {
            var controlEye=MillGeometry.world(root,installation.facing,new Vec3(.5,1.62,-2.5));p.teleportTo(controlEye.x,controlEye.y-p.getEyeHeight(),controlEye.z);boolean aimed=false;
            outer:for(var pos:installation.cells.keySet())for(var box:level.getBlockState(pos).getShape(level,pos).toAabbs()) {aim(p,box.getCenter().add(pos.getX(),pos.getY(),pos.getZ()));p.setOldPosAndRot();if(p.pick(p.blockInteractionRange(),1,false) instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK&&installation.cells.containsKey(hit.getBlockPos())){aimed=true;break outer;}}
            check(aimed,"No reachable structural control ray");
        }
        p.containerMenu.broadcastChanges();rootState=level.getBlockState(root).toString();return snapshot(mc);
    });stage=0;ticks=0;used=false;}
    static JsonObject snapshot(Minecraft mc){var p=player(mc);var level=p.serverLevel();var o=new JsonObject();o.addProperty("feetX",p.getX());o.addProperty("feetY",p.getY());o.addProperty("feetZ",p.getZ());o.addProperty("serverRay",ray(p.pick(p.blockInteractionRange(),1,false)));o.addProperty("case",index);o.addProperty("gameMode",p.gameMode.getGameModeForPlayer().getName());o.addProperty("kind",spec().kind);o.addProperty("material",spec().variant.name());o.addProperty("facing",installation.facing.name());var controller=ApplianceService.controller(level,installation);o.addProperty("lit",controller!=null&&controller.fuel.ignited());o.addProperty("installation",installation.id.toString());o.addProperty("root",level.getBlockState(installation.root).toString());o.addProperty("headYaw",p.getYHeadRot());o.addProperty("desiredFacing",spec().facing.name());o.addProperty("yaw",p.getYRot());o.addProperty("pitch",p.getXRot());o.addProperty("clock",level.getGameTime());o.addProperty("main",p.getMainHandItem().isEmpty()?"":p.getMainHandItem().save(p.registryAccess()).toString());o.addProperty("expected",expected.isEmpty()?"":expected.save(p.registryAccess()).toString());
        var food=level.getBlockEntity(cavity());String payload=food instanceof BakingContentBlockEntity f?f.payload().save(p.registryAccess()).toString():"";
        var host=level.getBlockEntity(ApplianceCorrectedGeometry.access(installation.root,installation.facing,installation.geometryVersion));if(host instanceof com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity h&&!h.grabbyPayload().isEmpty())payload=h.grabbyPayload().save(p.registryAccess()).toString();
        o.addProperty("food",payload);o.addProperty("payload",payload);o.addProperty("wood",controller==null?0:controller.woodUnits());o.addProperty("matches",ApplianceService.matchesAll(level,installation));return o;}
    static void verifyWood(Minecraft mc,int count)throws Exception{var be=(ApplianceBlockEntity)mc.level.getBlockEntity(installation.root);check(be!=null&&be.woodUnits()==count,"Authoritative native kindling update missing");var renderer=mc.getBlockEntityRenderDispatcher().getRenderer(be);var field=ApplianceFireRenderer.class.getDeclaredField("visuals");field.setAccessible(true);var visual=(ApplianceFireVisualState)((Map<?,?>)field.get(renderer)).get(be);check(visual!=null&&visual.woodUnits(0)==count&&visual.woodUnits(.5f)==count&&visual.woodUnits(1)==count,"Native renderer still interpolates wood");}
    static boolean sameContent(ItemStack expected,ItemStack actual,boolean hot){
        if(ItemStack.matches(expected,actual))return true;if(!hot||!expected.is(ItemRegistry.STAGED_LOAF.get())||!actual.is(ItemRegistry.STAGED_LOAF.get()))return false;
        var a=BakingState.read(actual);var e=BakingState.read(expected);if(a.isEmpty()||e.isEmpty()||a.get().heatedTicks()<e.get().heatedTicks()||a.get().heatedTicks()>e.get().heatedTicks()+60)return false;
        var normalized=actual.copy();a.get().withHeat(e.get().heatedTicks()).write(normalized);return ItemStack.matches(expected,normalized);
    }
    static void aim(ServerPlayer player,Vec3 target){
        var delta=target.subtract(player.getEyePosition());double horizontal=Math.sqrt(delta.x*delta.x+delta.z*delta.z);
        float yaw=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90),pitch=(float)-Math.toDegrees(Math.atan2(delta.y,horizontal));
        player.setYRot(yaw);player.setXRot(pitch);player.setYHeadRot(yaw);player.yHeadRotO=yaw;player.yBodyRot=yaw;player.yBodyRotO=yaw;player.setOldPosAndRot();player.connection.teleport(player.getX(),player.getY(),player.getZ(),yaw,pitch);
    }
    static String ray(net.minecraft.world.phys.HitResult result){return result instanceof BlockHitResult hit?hit.getType()+" "+hit.getBlockPos()+" "+hit.getDirection()+" "+hit.getLocation():String.valueOf(result);}
    static void invoke(Minecraft mc,String name)throws Exception{var method=Minecraft.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(mc);}
    static void capture(Minecraft mc,String label){if(capturing)return;capturing=true;var row=server(mc,()->snapshot(mc));row.addProperty("phase",label);row.addProperty("clientFeet",mc.player.position().toString());row.addProperty("clientRay",ray(mc.hitResult));row.addProperty("matrixIsolation",stage==1&&!reload&&!spec().kind.equals("wood")&&!spec().kind.equals("legacy"));String name=String.format("%02d-%02d-%s-%s.png",index,stage,spec().kind,label);row.addProperty("png","screenshots/appliance-recovery/"+name);rows.add(row);
        Screenshot.grab(mc.gameDirectory,"appliance-recovery/"+name,mc.getMainRenderTarget(),m->mc.execute(()->{capturing=false;save("RUNNING","");}));}
    static void save(String status,String reason){try{var result=new JsonObject();result.addProperty("status",status);result.addProperty("reason",reason);result.addProperty("scope","Actual Minecraft LocalPlayer startUseItem and C2S dispatch, synchronized client BEs, native BER invocation/matrix checks, unmodified framebuffer captures. Controlled disposable fixture setup; no OS input, elapsed bake-time, or multiplayer claim.");result.add("checks",rows);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(result));}catch(Exception ex){throw new IllegalStateException(ex);}}
    static void finish(Minecraft mc,boolean success,String reason){if(done)return;done=true;mc.options.keyUse.setDown(false);
        if(!success&&installation!=null)try{var failure=server(mc,()->snapshot(mc));failure.addProperty("phase","failure-state");failure.addProperty("clientRay",ray(mc.hitResult));var field=net.minecraft.client.gui.Gui.class.getDeclaredField("overlayMessageString");field.setAccessible(true);failure.addProperty("feedback",String.valueOf(field.get(mc.gui)));rows.add(failure);}catch(Throwable ignored){}
        save(success?"ACQUIRED_PENDING_REVIEW":"FAILED",reason);com.mojang.logging.LogUtils.getLogger().info("APPLIANCE_RECOVERY_NATIVE {} {}",success,reason);mc.stop();}
}
