package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.PowderKegItem;
import com.seggellion.britannia_mod.client.screen.BlacksmithyScreen;
import com.seggellion.britannia_mod.registry.*;
import com.seggellion.britannia_mod.skill.*;
import com.seggellion.britannia_mod.wildresource.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in QA in a marked unpublished copy of an existing appliance world; excluded from jars. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class CannonEconomyNativeDriver {
    private static final JsonArray FRAMES=new JsonArray();
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static boolean started,finished,capturing,advance,reload;
    private static int ready,stage,age;
    private static Path report;
    private static Screen screen;
    private static ItemStack partial=ItemStack.EMPTY;
    private static final BlockPos WALL=new BlockPos(15,120,15);
    private static final Vec3 EYE=new Vec3(16,122.5,8),TARGET=new Vec3(16,121,15);
    private static final Vec3 BALL_EYE=new Vec3(11.5,120.8,11.5),BALL_TARGET=new Vec3(11.5,120.3,13.5);
    private CannonEconomyNativeDriver() {}
    static void check(boolean b,String s){if(!b)throw new IllegalStateException(s);}
    static <T>T server(Minecraft mc,Supplier<T> call){var result=new AtomicReference<T>();mc.getSingleplayerServer().executeBlocking(()->result.set(call.get()));return result.get();}
    static ServerPlayer player(Minecraft mc){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    static Item item(String id){return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("britannia_mod",id));}

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(FMLLoader.isProduction()||!Boolean.getBoolean("britannia.cannonEconomyPreview")||finished)return;
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||mc.getSingleplayerServer()==null)return;
        try {
            if(!started){
                if(mc.screen!=null||++ready<60)return;
                check(mc.isLocalServer()&&!mc.getSingleplayerServer().isPublished(),"Unpublished local fixture required");
                var world=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
                var marker=JsonParser.parseString(Files.readString(world.resolve("cannon-c02-fixture.json"))).getAsJsonObject();
                check(marker.get("scope").getAsString().equals("cannon-c02-economy-only")&&mc.getSingleplayerServer().getWorldData().getLevelName().equals("Appliance Cannon C02"),"C02 marked world required");
                reload=marker.has("reload")&&marker.get("reload").getAsBoolean();
                report=mc.gameDirectory.toPath().resolve(reload?"cannon-c02-reload.json":"cannon-c02-native.json");check(!Files.exists(report),"Preserve prior report");
                started=true;mc.options.pauseOnLostFocus=false;
                server(mc,()->{prepare(mc);return true;});setup(mc);save("RUNNING","");return;
            }
            if(capturing)return;
            if(advance){advance=false;if(++stage>=(reload?1:5)){finish(mc,true,"");return;}setup(mc);return;}
            if(++age>1200)throw new IllegalStateException("Camera/screen did not settle");
            Vec3 eye=stage==4?BALL_EYE:EYE,target=stage==4?BALL_TARGET:TARGET;
            if(!reload&&stage>=3){mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target);mc.player.setOldPosAndRot();}
            if(age<100)return;
            if(!reload&&stage<2)check(mc.screen instanceof BlacksmithyScreen,"Smith screen missing");
            if(!reload&&stage>=3){var camera=mc.gameRenderer.getMainCamera();if(camera.getPosition().distanceTo(eye)>.05||new Vec3(camera.getLookVector()).dot(target.subtract(eye).normalize())<.999)return;}
            capture(mc);
        }catch(Throwable failure){LOG.error("CANNON_C02_NATIVE failure",failure);finish(mc,false,failure.toString());}
    }
    static void prepare(Minecraft mc) {
        var p=player(mc);var level=p.serverLevel();
        check(com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(mc.getSingleplayerServer()).isEmpty(),"No external-service credentials allowed in this disposable fixture");
        if(reload){
            partial=p.getInventory().items.stream().filter(s->s.is(ItemRegistry.POWDER_KEG.get())).findFirst().orElseThrow().copy();
            check(PowderKegItem.charges(partial)==3,"Restart lost three-charge keg");
            var empty=partial;for(int i=0;i<3;i++)empty=PowderKegItem.afterOneCharge(empty,level.registryAccess()).orElseThrow();
            check(empty.getHoverName().getString().equals("C02 paid keg"),"Restart lost container components");return;
        }
        p.getInventory().clearContent();p.setGameMode(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.BLACKSMITH_HAMMER.get()));
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_INGOT,64));
        p.getInventory().setItem(1,new ItemStack(Items.OAK_PLANKS,32));
        SkillManager.applyConfirmedValue(p,"blacksmithy",100);SkillManager.applyConfirmedValue(p,"carpentry",100);
        var empty=new ItemStack(item("metal_keg"));empty.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("C02 paid keg"));
        partial=PowderKegItem.afterOneCharge(PowderKegItem.fill(empty,level.registryAccess()),level.registryAccess()).orElseThrow();
        p.getInventory().setItem(2,partial.copy());
        var foot=new BlockPos(40,120,15);level.getChunk(foot);
        for(int x=-1;x<=2;x++)for(int z=-1;z<=1;z++)level.setBlock(foot.offset(x,-1,z),Blocks.STONE.defaultBlockState(),3);
        p.teleportTo(foot.getX()+.5,foot.getY(),foot.getZ()+.5);
        level.setBlock(foot.offset(1,0,0),Blocks.ANVIL.defaultBlockState(),3);
        // QA explicitly loads the complete existing 20-block lava query, never production code.
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)level.getChunk((WALL.getX()>>4)+dx,(WALL.getZ()>>4)+dz);
        for(int x=-3;x<=5;x++)for(int z=-2;z<=1;z++) {
            check(level.getBlockState(WALL.offset(x,-1,z)).isAir(),"Fresh C02 gallery sky required");
            level.setBlock(WALL.offset(x,-1,z),Blocks.SMOOTH_STONE.defaultBlockState(),3);
        }
        for(int x=-2;x<=2;x++)for(int y=0;y<=3;y++)level.setBlock(WALL.offset(x,y,0),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(WALL.offset(2,0,0),BlockRegistry.CAVE.get().defaultBlockState(),3);
        var salt=WALL.offset(0,1,-1);var entry=WildResources.registry().find(CannonWildResources.SALTPETER).orElseThrow();
        check(entry.isValidPlacement(level,salt)&&entry.placementStrategy().place(level,salt),"Native saltpeter placement failed");
        var ash=WALL.offset(3,0,-1);level.setBlock(ash.east().below(2),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(ash.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(ash.east().below(),Blocks.LAVA.defaultBlockState(),3);
        var sulfur=WildResources.registry().find(WildResourceEntries.SULPHUROUS_ASH).orElseThrow();
        check(sulfur.isValidPlacement(level,ash)&&sulfur.placementStrategy().place(level,ash),"Native lava ash placement failed");
        level.setBlock(new BlockPos(11,119,13),Blocks.SMOOTH_STONE.defaultBlockState(),3);
        var dropped=new net.minecraft.world.entity.item.ItemEntity(level,11.5,120.1,13.5,new ItemStack(item("cannon_ball")));
        dropped.setDeltaMovement(Vec3.ZERO);dropped.setPickUpDelay(32767);check(level.addFreshEntity(dropped),"Ground ball spawn refused");
        level.setDayTime(6000);
    }
    static void setup(Minecraft mc) {
        age=0;
        if(reload||stage==2){screen=new ItemsScreen(partial);mc.setScreen(screen);return;}
        if(stage<2){
            String token=server(mc,()->{var p=player(mc);p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(stage==0?Items.IRON_INGOT:ItemRegistry.COPPER_INGOT.get(),64));return BlacksmithSessionManager.open(p);});
            screen=new BlacksmithyScreen("Iron",List.of(),"human","female",token);mc.setScreen(screen);
            ((Button)screen.children().get(BlacksmithyScreen.WORKFLOWS.indexOf(BlacksmithyScreen.Workflow.AMMUNITION))).onPress();
        }else{
            mc.setScreen(null);mc.options.hideGui=true;
            server(mc,()->{var p=player(mc);p.setGameMode(GameType.SPECTATOR);var eye=stage==4?BALL_EYE:EYE;var target=stage==4?BALL_TARGET:TARGET;
                p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();return true;});
        }
    }
    static void capture(Minecraft mc)throws Exception {
        capturing=true;String name=reload?"reload-items":new String[]{"smith-iron","smith-copper","item-models","wall-and-lava","ground-ball"}[stage];
        String file="cannon-c02/"+name+".png";Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/cannon-c02"));
        var row=new JsonObject();row.addProperty("label",name);row.addProperty("png","screenshots/"+file);row.addProperty("persisted_powder_charges",PowderKegItem.charges(partial));
        Screenshot.grab(mc.gameDirectory,file,mc.getMainRenderTarget(),ignored->mc.execute(()->{
            try{var path=mc.gameDirectory.toPath().resolve("screenshots/"+file);row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));FRAMES.add(row);save("RUNNING","");capturing=false;advance=true;}
            catch(Exception e){finish(mc,false,e.toString());}
        }));
    }
    static void save(String status,String reason){if(report==null)return;try{var data=new JsonObject();data.addProperty("status",status);data.addProperty("reason",reason);data.addProperty("reload",reload);data.add("frames",FRAMES);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(data)+"\n");}catch(Exception e){LOG.error("C02 receipt failed",e);}}
    static void finish(Minecraft mc,boolean ok,String why){if(finished)return;finished=true;save(ok?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED",why);LOG.info("CANNON_C02_NATIVE {} {}",ok,why);mc.stop();}
    static final class ItemsScreen extends Screen {
        private final ItemStack saved;
        ItemsScreen(ItemStack saved){super(Component.literal("C02 item models"));this.saved=saved;}
        @Override public void render(GuiGraphics g,int mx,int my,float tick){
            g.fill(0,0,width,height,0xff373633);g.drawCenteredString(font,title,width/2,12,0xffeeeeee);
            var stacks=List.of(new ItemStack(item("cannon_ball")),new ItemStack(item("metal_keg")),saved,new ItemStack(ItemRegistry.SALTPETER.get()),new ItemStack(item("cannon_deed")));
            int cell=width/5;
            for(int i=0;i<stacks.size();i++){var stack=stacks.get(i);int x=cell*i+(cell-40)/2;
                g.pose().pushPose();g.pose().translate(x,45,0);g.pose().scale(2.5f,2.5f,2.5f);g.renderItem(stack,0,0);g.pose().popPose();
                g.drawCenteredString(font,stack.getHoverName(),cell*i+cell/2,100,0xffeeeeee);
            }
            g.drawCenteredString(font,"Saved powder: "+PowderKegItem.charges(saved)+" / 4 charges",width/2,125,0xffeeeeee);
        }
        @Override public boolean isPauseScreen(){return false;}
    }
}
