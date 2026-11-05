package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import com.seggellion.britannia_mod.registry.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Normal dedicated-server persistence probe, separate JVM write/read; excluded from all jars. */
@EventBusSubscriber(modid="britannia_mod")
public final class FlourBagRestartFixture {
    private static final BlockPos ROOT=new BlockPos(650008,100,650008),CHEST=ROOT.offset(23,0,0);
    private static final UUID OWNER=UUID.nameUUIDFromBytes("flour-bag-restart-owner-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static Runnable pending;private static long due;private static ServerLevel level;
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    static void check(boolean value,String reason){if(!value)throw new IllegalStateException(reason);}
    static Path path(String name){return level.getServer().getWorldPath(LevelResource.ROOT).resolve(name);}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("flourrestart").requires(s->s.hasPermission(4))
            .then(Commands.literal("write").executes(c->begin(c.getSource().getServer().overworld(),true)))
            .then(Commands.literal("read").executes(c->begin(c.getSource().getServer().overworld(),false))));
    }
    static int begin(ServerLevel world,boolean write){level=world;try{
        var s=level.getServer();check(Boolean.getBoolean("britannia.applianceDedicatedQualification")&&s.isDedicatedServer()
            &&s.getLocalIp().equals("127.0.0.1")&&s.getWorldData().getLevelName().startsWith("Appliance")
            &&Files.isRegularFile(path("APPLIANCE_DISPOSABLE_TEST_WORLD")),"Marked loopback test world required");
        check(pending==null,"Restart probe already pending");
        for(int x=ROOT.getX()-4;x<=CHEST.getX()+4;x+=4)for(int z=-4;z<=4;z+=4)level.getChunk(new BlockPos(x,ROOT.getY(),ROOT.getZ()+z));
        if(write)run(true);else{due=level.getGameTime()+10;pending=()->run(false);}return 1;
    }catch(Exception failure){report(write,"FAILED",failure.toString(),null);return 0;}}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){if(pending==null||e.getServer()!=level.getServer()||level.getGameTime()<due)return;var action=pending;pending=null;action.run();}
    static ItemStack legacy(){var s=FlourBagWorldGameTests.bag(Grain.BARLEY,7,true);var tag=s.get(DataComponents.CUSTOM_DATA).copyTag();tag.getCompound(BakingState.KEY).remove("Opened");s.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return s;}
    static ItemStack legacyFull(){var s=FlourBagWorldGameTests.bag(Grain.BARLEY,20,false);var tag=s.get(DataComponents.CUSTOM_DATA).copyTag();tag.getCompound(BakingState.KEY).remove("Opened");s.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return s;}
    static String saved(ItemStack stack){return stack.save(level.registryAccess()).toString();}
    static boolean exact(JsonObject proof,String key,ItemStack actual)throws com.mojang.brigadier.exceptions.CommandSyntaxException{
        return ItemStack.matches(actual,ItemStack.parse(level.registryAccess(),TagParser.parseTag(proof.get(key).getAsString())).orElseThrow());
    }
    static void stand(ServerPlayer p,BlockPos pos){p.teleportTo(pos.getX()+.5,pos.getY(),pos.getZ()-2.5);p.setDeltaMovement(Vec3.ZERO);}
    static void click(ServerPlayer p,Vec3 target){p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();var ray=p.pick(p.blockInteractionRange(),1,false);check(ray instanceof BlockHitResult&&ray.getType()==HitResult.Type.BLOCK,"Restart bag physical ray missed");BowlEmptyingPressState.release(p);p.gameMode.useItemOn(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND,(BlockHitResult)ray);}
    static void run(boolean write){ServerPlayer p=null;try{
        check(write?!Files.exists(path("flour-restart-expected.json")):Files.isRegularFile(path("flour-restart-expected.json")),"Wrong restart phase/world");
        JsonObject expected=write?new JsonObject():JsonParser.parseString(Files.readString(path("flour-restart-expected.json"))).getAsJsonObject();
        p=ManagedResourceTestPlayers.survival(level,"FlourRestart",OWNER);p.setGameMode(GameType.ADVENTURE);
        if(write)p.getInventory().clearContent();
        var states=List.of(FlourBagWorldGameTests.bag(Grain.WHEAT,20,false),FlourBagWorldGameTests.bag(Grain.OATS,20,true),
            FlourBagWorldGameTests.bag(Grain.RYE,19,true),FlourBagWorldGameTests.bag(Grain.CORN,1,true),legacy(),FlourBagWorldGameTests.bag(Grain.BRITANNIA_WHEAT,13,true),legacyFull());
        for(int i=0;i<states.size();i++){
            var pos=ROOT.offset(i*3,0,0);
            if(write){for(int x=-2;x<=2;x++)for(int z=-3;z<=3;z++){var support=pos.offset(x,-1,z);check(level.isEmptyBlock(support)||level.getBlockState(support).is(Blocks.STONE),"Occupied restart floor");level.setBlock(support,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
                check(level.isEmptyBlock(pos)&&level.getBlockEntity(pos)==null,"Occupied restart bag");stand(p,pos);p.setItemInHand(InteractionHand.MAIN_HAND,states.get(i).copy());click(p,Vec3.atLowerCornerOf(pos).add(.5,0,.5));}
            var host=FlourBagService.bagAt(level,pos);check(host!=null,"Saved world bag missing "+i);
            if(write)expected.addProperty("host"+i,saved(host.grabbyPayload()));else check(exact(expected,"host"+i,host.grabbyPayload()),"World bag opaque data changed "+i);
            if(i==4)check(BakingState.read(host.grabbyPayload()).orElseThrow().opened()&&BakingState.read(host.grabbyPayload()).orElseThrow().portions()==7,"Legacy partial became closed/refilled");
            if(i==6)check(host.flourBags().size()==1&&!BakingState.read(host.grabbyPayload()).orElseThrow().opened()&&BakingState.read(host.grabbyPayload()).orElseThrow().portions()==20,"Legacy closed singleton became three or opened");
        }
        // Four individually paid mixed sacks: three below, one above, across normal JVM boots.
        var tower=List.of(states.getFirst(),FlourBagWorldGameTests.bag(Grain.OATS,20,false),
            FlourBagWorldGameTests.bag(Grain.RYE,20,false),FlourBagWorldGameTests.bag(Grain.CORN,20,false));
        if(write)for(int i=1;i<4;i++){
            var pos=i==3?ROOT.above():ROOT;stand(p,ROOT);p.setItemInHand(InteractionHand.MAIN_HAND,tower.get(i).copy());
            click(p,Vec3.atLowerCornerOf(pos).add(.5,i==3?0:i/3.0,.5));
        }
        for(int i=0;i<4;i++){
            var host=FlourBagService.bagAt(level,i==3?ROOT.above():ROOT);check(host!=null,"Saved shallow tower missing");
            var actual=host.flourBags().get(i==3?0:i);
            if(write)expected.addProperty("tower"+i,saved(actual));else check(exact(expected,"tower"+i,actual),"Mixed tower payload changed");
        }
        check(FlourBagService.bagAt(level,ROOT).flourBags().size()==3&&FlourBagService.bagAt(level,ROOT.above()).flourBags().size()==1,"Packed count changed");
        if(write){check(level.isEmptyBlock(CHEST),"Occupied restart chest");level.setBlock(CHEST.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);level.setBlock(CHEST,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);}
        check(level.getBlockEntity(CHEST) instanceof ChestBlockEntity,"Saved chest missing");var chest=(ChestBlockEntity)level.getBlockEntity(CHEST);
        for(int i=0;i<states.size();i++){if(write){chest.setItem(i,states.get(i).copy());expected.addProperty("chest"+i,saved(chest.getItem(i)));}else check(exact(expected,"chest"+i,chest.getItem(i)),"Chest paid components changed "+i);}
        if(write){
            var drop=new ItemEntity(level,CHEST.getX()+2.5,CHEST.getY()+1,CHEST.getZ()+.5,states.get(2).copy());drop.setNoGravity(true);drop.setDeltaMovement(Vec3.ZERO);drop.setPickUpDelay(32767);check(level.addFreshEntity(drop),"Restart dropped item vetoed");
            expected.addProperty("dropUuid",drop.getUUID().toString());expected.addProperty("drop",saved(drop.getItem()));
            p.setItemInHand(InteractionHand.MAIN_HAND,states.get(1).copy());p.setItemInHand(InteractionHand.OFF_HAND,states.get(3).copy());
            expected.addProperty("main",saved(p.getMainHandItem()));expected.addProperty("off",saved(p.getOffhandItem()));expected.addProperty("writeClock",level.getGameTime());
        }else{
            check(exact(expected,"main",p.getMainHandItem())&&exact(expected,"off",p.getOffhandItem()),"Real playerdata inventory resealed/refilled across restart");
            var entity=level.getEntity(UUID.fromString(expected.get("dropUuid").getAsString()));check(entity instanceof ItemEntity drop&&exact(expected,"drop",drop.getItem()),"Actual saved ItemEntity lost its paid data");
            var pos=ROOT.offset(6,0,0);stand(p,pos);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.setShiftKeyDown(true);click(p,Vec3.atCenterOf(pos));
            check(FlourBagService.bagAt(level,pos)==null&&exact(expected,"host2",p.getMainHandItem()),"Post-restart pickup lost19 portions");
            p.setShiftKeyDown(false);click(p,Vec3.atLowerCornerOf(pos).add(.5,0,.5));check(FlourBagService.bagAt(level,pos)!=null,"Post-restart replacement failed");
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));click(p,Vec3.atCenterOf(pos));
            check(BakingState.read(FlourBagService.bagAt(level,pos).grabbyPayload()).orElseThrow().portions()==18&&p.getMainHandItem().is(ItemRegistry.FLOUR_BOWL.get()),"Post-restart exact scoop failed");
        }
        chest.setChanged();level.getServer().getPlayerList().remove(p);p=null;level.getServer().saveEverything(false,true,true);
        if(write)Files.writeString(path("flour-restart-expected.json"),JSON.toJson(expected)+"\n");report(write,"PASS","",expected);
    }catch(Exception failure){if(p!=null)level.getServer().getPlayerList().remove(p);report(write,"FAILED",failure.toString(),null);}}
    static void report(boolean write,String status,String reason,JsonObject expected){try{var data=new JsonObject();data.addProperty("status",status);data.addProperty("phase",write?"write":"read");data.addProperty("reason",reason);data.addProperty("scope","Normal loopback dedicated server, separate JVM boots, seven exact world/chest payloads including legacy closed singleton and partial, mixed packed four-bag stack, actual saved ItemEntity and playerdata, post-restart pickup/replacement/scoop");data.addProperty("gameTime",level.getGameTime());if(expected!=null)data.add("expected",expected);Files.writeString(path("flour-restart-"+(write?"write":"read")+".json"),JSON.toJson(data)+"\n");System.out.println("FLOUR_RESTART "+(write?"write":"read")+" "+status+" "+reason);}catch(Exception failure){throw new IllegalStateException(failure);}}
}
