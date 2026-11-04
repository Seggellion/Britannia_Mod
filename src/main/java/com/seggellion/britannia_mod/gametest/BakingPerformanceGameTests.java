package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.*;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.gametest.*;

/** Actual outbound update counts and whole-level windows for an illustrative twenty-machine scene. */
@GameTestHolder("britannia_grain_performance")
@PrefixGameTestTemplate(false)
public final class BakingPerformanceGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=950,skyAccess=true,batch="grain-baking-performance")
    public static void tenMillsAndTenPaidOvensHaveBoundedActivePacketsAndNoIdleUpdates(GameTestHelper h) {
        var scene=new Scene(h);scene.guard(scene::prepare);h.onEachTick(()->scene.guard(scene::tick));
    }
    private static void check(boolean v,String m) {if(!v) throw new GameTestAssertException(m);}
    private static final class Scene {
        final GameTestHelper h;final ServerLevel level;final List<MillStructures.Installation> mills=new ArrayList<>();final List<ApplianceStructures.Installation> ovens=new ArrayList<>();
        final List<ServerPlayer> operators=new ArrayList<>();final List<HeldMillTestDriver> held=new ArrayList<>();
        final Set<BlockPos> millRoots=new HashSet<>(),foodPositions=new HashSet<>();final Set<ChunkPos> chunks=new HashSet<>();final List<Long> idleNs=new ArrayList<>(),activeNs=new ArrayList<>();
        final List<BlockPos> floors=new ArrayList<>();final Map<String,int[]> counts=new LinkedHashMap<>();final Windows windows=new Windows(this);
        final BlockPos base=new BlockPos(680002,120,680002);ServerPlayer owner,observer;StructureRecord house;Counter connection;EmbeddedChannel channel;
        String phase="setup";int ticks,forced;long begin;boolean closed;int batches;
        Scene(GameTestHelper h) {this.h=h;level=h.getLevel();}
        void guard(Runnable r) {if(closed)return;try{r.run();}catch(RuntimeException|Error e){emit("FAILED",e.toString());close();throw e;}}
        void prepare() {
            for(int x=(base.getX()-3)>>4;x<=(base.getX()+36)>>4;x++)for(int z=(base.getZ()-3)>>4;z<=(base.getZ()+28)>>4;z++){var c=new ChunkPos(x,z);check(!level.getForcedChunks().contains(c.toLong()),"fixture overlaps a forced chunk");chunks.add(c);level.setChunkForced(x,z,true);level.getChunk(x,z);}
            owner=ManagedResourceTestPlayers.survival(level,"grain-baking-perf");owner.setGameMode(GameType.ADVENTURE);
            var box=new AABB(base).expandTowards(40,12,32).inflate(5);house=new StructureRecord(owner.getUUID(),box,box,UUID.randomUUID(),"large","GRAIN_BAKING_PERF",null,0,level.dimension());StructureRegionManager.registerStructure(house);
            for(int i=0;i<20;i++) {
                var root=base.offset((i%5)*8,0,(i/5)*8);for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){var p=root.offset(x,-1,z);check(level.isEmptyBlock(p),"occupied performance floor");level.setBlock(p,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);floors.add(p);}
                owner.setPos(root.getX()+.5,root.getY(),root.getZ()-2);owner.setOldPosAndRot();SurvivalZoneHandler.applyTo(owner);
                if(i<10) {
                    var operator=ManagedResourceTestPlayers.survival(level,"mill-perf-"+i);operators.add(operator);operator.setGameMode(GameType.ADVENTURE);operator.setPos(owner.getX(),owner.getY(),owner.getZ());operator.setOldPosAndRot();level.getServer().getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(operator.getGameProfile(),2,false));operator.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));check(MillService.place(operator,root.below(),Direction.NORTH),"paid performance mill");var e=MillStructures.get(level).at(root);mills.add(e);millRoots.add(root);e.contents.insert(new ItemStack(Items.WHEAT,10));MillService.synchronize(level,e);
                } else {
                    owner.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));owner.setOldPosAndRot();owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.COBBLESTONE_OVEN).get()));check(ApplianceService.requestPlacement(owner,root.below()),"paid performance oven");var e=ApplianceStructures.get(level).at(root);ovens.add(e);var c=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);foodPositions.add(c);
                    var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.WHEAT,1,0,0).write(loaf);owner.setItemInHand(InteractionHand.MAIN_HAND,loaf);owner.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(c.getX()+.5,c.getY()+.001,c.getZ()+.5));owner.setOldPosAndRot();check(BakingOvenService.insert(owner,c,(BlockHitResult)owner.pick(owner.blockInteractionRange(),1,false)),"performance food payment");
                }
            }
            var defaults=ClientInformation.createDefault();var info=new ClientInformation(defaults.language(),4,defaults.chatVisibility(),defaults.chatColors(),defaults.modelCustomisation(),defaults.mainHand(),defaults.textFilteringEnabled(),defaults.allowsListing());var cookie=new CommonListenerCookie(new GameProfile(UUID.randomUUID(),"grain-perf-watch"),0,info,false);
            observer=new ServerPlayer(level.getServer(),level,cookie.gameProfile(),info);connection=new Counter(this);channel=new EmbeddedChannel(connection);level.getServer().getPlayerList().placeNewPlayer(connection,observer,cookie);observer.setGameMode(GameType.ADVENTURE);observer.setNoGravity(true);observer.setPos(base.getX()+16.5,base.getY()+3,base.getZ()+12.5);observer.setOldPosAndRot();level.getChunkSource().move(observer);
            forced=level.getForcedChunks().size();NeoForge.EVENT_BUS.register(windows);phase="warmup";ticks=0;
        }
        void tick() {
            connection.drain();ticks++;
            if(phase.equals("warmup")&&ticks==100) {
                for(var p:millRoots) tracked(new ChunkPos(p));for(var p:foodPositions)tracked(new ChunkPos(p));phase="idle";ticks=0;
            } else if(phase.equals("idle")&&ticks==100) {
                var idle=counts.getOrDefault("idle",new int[2]);check(idle[0]==0&&idle[1]==0,"idle machines sent updates");
                owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                for(int i=0;i<mills.size();i++)held.add(new HeldMillTestDriver(h,operators.get(i),mills.get(i)));
                for(var e:ovens){var r=ApplianceService.controller(level,e);r.fuel.addTinder();check(r.fuel.ignite()&&ApplianceService.validateWithBudget(level,e),"performance heat setup");ApplianceService.refresh(level,e,true);}
                phase="active";ticks=0;begin=level.getGameTime();
            } else if(phase.equals("active")&&ticks==300) {
                for(var driver:held)driver.close();for(var e:mills)check(!e.contents.busy()&&e.contents.empty()&&level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(e.root).inflate(4)).stream().filter(d->d.getItem().is(ItemRegistry.FLOUR.get())).mapToInt(d->d.getItem().getCount()).sum()==1,"performance held job did not dispense once");
                for(var p:foodPositions)check(BakingState.read(((BakingContentBlockEntity)level.getBlockEntity(p)).payload()).orElseThrow().heatedTicks()==300,"oven active clock differs");
                var active=counts.getOrDefault("active",new int[2]);check(active[0]>0&&active[0]<=250&&active[1]>0&&active[1]<=180,"unbounded or unobserved active packets "+Arrays.toString(active));check(level.getForcedChunks().size()==forced,"production changed forced chunks");check(idleNs.size()>=99&&activeNs.size()>=299,"missing whole-level timing windows");emit("PASS","");close();h.succeed();
            }
        }
        void tracked(ChunkPos c){check(observer.getChunkTrackingView().contains(c)&&!observer.connection.chunkSender.isPending(c.toLong())&&level.getChunkSource().chunkMap.getPlayers(c,false).contains(observer),"observer not actually tracking "+c);}
        void emit(String status,String reason){try{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",reason);r.addProperty("scope","Illustrative10 concurrently held mills with10 authorized admin creators+10 paid oven scene; actual outbound BE packets to embedded tracked observer; whole-level CPU windows, not machine-only CPU or native client FPS");r.addProperty("mills",mills.size());r.addProperty("ovens",ovens.size());r.addProperty("activeTicks",300);r.addProperty("idleTicks",100);r.addProperty("explicitFixtureForcedChunks",chunks.size());r.addProperty("actualAcknowledgedChunkBatches",batches);r.add("packetsByPhaseMillThenFood",new Gson().toJsonTree(counts));r.add("idleWholeLevel",summary(idleNs));r.add("activeWholeLevel",summary(activeNs));Files.writeString(level.getServer().getWorldPath(LevelResource.ROOT).resolve("grain-baking-performance.json"),new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");System.out.println("GRAIN_BAKING_PERFORMANCE "+r);}catch(Exception e){throw new IllegalStateException(e);}}
        void close(){if(closed)return;closed=true;for(var driver:held)driver.close();for(var p:operators){level.getServer().getPlayerList().getOps().remove(p.getGameProfile());level.getServer().getPlayerList().remove(p);}NeoForge.EVENT_BUS.unregister(windows);if(observer!=null)level.getServer().getPlayerList().remove(observer);if(channel!=null)channel.finishAndReleaseAll();if(owner!=null)level.getServer().getPlayerList().remove(owner);for(var e:mills){MillStructures.get(level).remove(e);for(var p:MillGeometry.cells(e.root,e.facing))level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}for(var e:ovens){ApplianceStructures.get(level).remove(e);for(var p:e.cells.keySet())level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);level.setBlock(ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}for(var p:floors)level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);if(house!=null)StructureRegionManager.unregisterStructure(house);for(var c:chunks)level.setChunkForced(c.x,c.z,false);}
    }
    private static final class Counter extends Connection {
        final Scene scene;int awaiting;
        Counter(Scene s){super(PacketFlow.SERVERBOUND);scene=s;}
        @Override public void send(Packet<?> p,PacketSendListener l,boolean flush){if(isConnected()){if(p instanceof ClientboundChunkBatchFinishedPacket)awaiting++;if(p instanceof ClientboundBlockEntityDataPacket u){int slot=scene.millRoots.contains(u.getPos())?0:scene.foodPositions.contains(u.getPos())?1:-1;if(slot>=0)scene.counts.computeIfAbsent(scene.phase,k->new int[2])[slot]++;}}super.send(p,l,flush);}
        void drain(){while(awaiting>0){scene.observer.connection.chunkSender.onChunkBatchReceivedByClient(64);awaiting--;scene.batches++;}Object p;while((p=scene.channel.readOutbound())!=null)io.netty.util.ReferenceCountUtil.release(p);}
    }
    private static final class Windows {
        final Scene s;long begin;String phase;Windows(Scene s){this.s=s;}
        @SubscribeEvent public void pre(LevelTickEvent.Pre e){if(e.getLevel()==s.level&&!s.closed){begin=System.nanoTime();phase=s.phase;}}
        @SubscribeEvent public void post(LevelTickEvent.Post e){if(e.getLevel()!=s.level||s.closed||begin==0)return;long ns=System.nanoTime()-begin;if(phase.equals("idle"))s.idleNs.add(ns);if(phase.equals("active"))s.activeNs.add(ns);begin=0;}
    }
    private static JsonObject summary(List<Long> values){var r=new JsonObject();r.addProperty("samples",values.size());if(!values.isEmpty()){var sorted=new ArrayList<>(values);Collections.sort(sorted);r.addProperty("meanMs",values.stream().mapToDouble(Long::doubleValue).average().orElse(0)/1e6);r.addProperty("p95Ms",sorted.get((int)Math.ceil(sorted.size()*.95)-1)/1e6);r.addProperty("maxMs",sorted.getLast()/1e6);}return r;}
}
