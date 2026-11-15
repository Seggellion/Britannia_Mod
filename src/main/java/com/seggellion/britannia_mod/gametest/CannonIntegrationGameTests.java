package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.cannon.tree.*;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.gametest.*;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

/** C08 integration measurements. Excluded from distributable packages. */
@GameTestHolder("britannia_cannon_c08") @PrefixGameTestTemplate(false)
public final class CannonIntegrationGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=300,batch="c08-crafted-receipts")
    public static void craftedDeedKegAndBallCompletePaidTreeShotAndExactDeedRecovery(GameTestHelper h){
        var f=CannonFiringGameTests.fixture(h);var tickets=new HashSet<Long>();
        var anvil=f.root.offset(3,0,6);var treeRoot=f.root.offset(1,0,-24);
        final CannonTree[] tree={null};final CannonStructures.Installation[] cannon={null};
        var receipts=new HashMap<String,ItemStack>();var originals=new HashMap<String,ItemStack>();
        Runnable close=()->{if(tree[0]!=null){CannonTreeProvenance.forget(f.level,tree[0]);for(var p:tree[0].members().keySet())f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);}f.level.setBlock(treeRoot.below(),Blocks.AIR.defaultBlockState(),50);f.level.setBlock(anvil,Blocks.AIR.defaultBlockState(),50);f.level.setBlock(anvil.below(),Blocks.AIR.defaultBlockState(),50);f.close();for(long raw:tickets){var cp=new ChunkPos(raw);f.level.setChunkForced(cp.x,cp.z,false);}};
        java.util.function.Function<String,ItemStack> take=id->{var item=CannonEconomyGameTests.item(id);for(int i=0;i<36;i++)if(f.owner.getInventory().getItem(i).is(item))return f.owner.getInventory().removeItemNoUpdate(i);throw new IllegalStateException("Missing crafted receipt "+id);};
        java.util.function.Consumer<String> craft=id->{
            f.owner.getRandom().setSeed(1);com.seggellion.britannia_mod.skill.BlacksmithCrafting.processCraftRequest(f.owner,com.seggellion.britannia_mod.skill.crafting.CraftableRegistry.get(id));
            check(f.owner.getOffhandItem().isEmpty(),"Craft did not pay exact iron: "+id);
            var stack=take.apply(id);check(stack.getCount()==1&&id.equals(com.seggellion.britannia_mod.item.BlacksmithItemData.recipeId(stack)),"Crafted receipt identity changed: "+id);receipts.put(id,stack);originals.put(id,stack.copy());
        };
        java.util.function.Consumer<Runnable> guarded=action->{try{action.run();}catch(Throwable failure){close.run();throw failure;}};
        try{
            for(int x=-1;x<=1;x++)for(int z=-2;z<=1;z++){var cp=new ChunkPos((f.root.getX()>>4)+x,(f.root.getZ()>>4)+z);if(!f.level.getForcedChunks().contains(cp.toLong())){f.level.setChunkForced(cp.x,cp.z,true);tickets.add(cp.toLong());}}
            f.owner.getInventory().clearContent();f.owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.BLACKSMITH_HAMMER.get()));
            com.seggellion.britannia_mod.skill.SkillManager.applyConfirmedValue(f.owner,"blacksmithy",120);com.seggellion.britannia_mod.skill.SkillManager.applyConfirmedValue(f.owner,"carpentry",100);
            f.level.setBlock(anvil.below(),Blocks.STONE.defaultBlockState(),50);f.level.setBlock(anvil,Blocks.ANVIL.defaultBlockState(),50);
            f.owner.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(net.minecraft.world.item.Items.IRON_INGOT,64));f.owner.getInventory().setItem(1,new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS,32));
        }catch(Throwable failure){close.run();throw failure;}
        var sequence=h.startSequence();
        sequence.thenExecuteAfter(1,()->guarded.accept(()->{craft.accept("cannon_deed");check(CannonEconomyGameTests.count(f.owner,net.minecraft.world.item.Items.OAK_PLANKS)==0,"Crafted deed did not pay 32 actual oak planks");f.owner.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(net.minecraft.world.item.Items.IRON_INGOT,25));}));
        sequence.thenExecuteAfter(1,()->guarded.accept(()->{craft.accept("metal_keg");f.owner.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(net.minecraft.world.item.Items.IRON_INGOT,12));}));
        sequence.thenExecuteAfter(1,()->guarded.accept(()->{
            craft.accept("cannon_ball");f.owner.getInventory().add(f.owner.getMainHandItem().copy());f.owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,receipts.get("cannon_deed"));cannon[0]=f.install();check(ItemStack.matches(originals.get("cannon_deed"),cannon[0].paidDeed()),"Placement changed the actual crafted deed receipt");
            var menu=new net.minecraft.world.inventory.CraftingMenu(1,f.owner.getInventory(),net.minecraft.world.inventory.ContainerLevelAccess.create(f.level,f.owner.blockPosition()));f.owner.containerMenu=menu;
            menu.getSlot(1).set(new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.SALTPETER.get()));menu.getSlot(2).set(new ItemStack(net.minecraft.world.item.Items.CHARCOAL));menu.getSlot(4).set(new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.SULPHUROUS_ASH.get()));menu.getSlot(5).set(receipts.get("metal_keg"));
            var powder=menu.getSlot(0).remove(1);check(PowderKegItem.charges(powder)==4,"Crafted exact keg did not fill through registered grid recipe");menu.getSlot(0).onTake(f.owner,powder);check(List.of(1,2,4,5).stream().allMatch(i->menu.getSlot(i).getItem().isEmpty()),"Powder did not consume one of each ingredient");f.owner.containerMenu=f.owner.inventoryMenu;
            CannonLoadingGameTests.nativeLoad(f,powder);CannonLoadingGameTests.nativeLoad(f,new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.COTTON.get()));CannonLoadingGameTests.nativeLoad(f,receipts.get("cannon_ball"));check(cannon[0].contents().stage()==CannonLoad.Stage.LOADED,"Crafted components did not form a paid load");
            f.level.setBlock(treeRoot.below(),Blocks.DIRT.defaultBlockState(),50);var feature=f.level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(ResourceLocation.withDefaultNamespace("oak"));check(feature.place(f.level,f.level.getChunkSource().getGenerator(),RandomSource.create(624),treeRoot),"Integrated oak did not generate");tree[0]=CannonTreeProvenance.at(f.level,treeRoot);check(tree[0]!=null,"Integrated generated oak lacks provenance");
        }));
        for(int i=0;i<4;i++)sequence.thenExecuteAfter(1,()->guarded.accept(()->{f.stand(f.owner);check(CannonActions.aim(f.owner,cannon[0],CannonLoadingGameTests.target(f),0,1),"Actual one-degree integrated aim refused");}));
        sequence.thenExecuteAfter(1,()->guarded.accept(()->{
            check(CannonFiringGameTests.fire(f,cannon[0]),"Crafted paid load did not fire");var b=CannonFiringGameTests.balls(f).getFirst();for(int i=0;i<60&&!b.isRemoved();i++)b.tick();check(b.isRemoved()&&b.treeResult()==CannonTreeImpact.Result.CONVERTED,"Integrated paid tree impact refused: "+b.treeResult());
            check(f.owner.getMainHandItem().getDamageValue()==1&&cannon[0].contents().isEmpty(),"Integrated shot changed paid debit/flint durability");
            int kindling=CannonEconomyGameTests.count(f.owner,ApplianceRegistry.TINDER.get());check(kindling==tree[0].yield(),"Integrated tree payout differs from exact approved yield");
            var returned=com.seggellion.britannia_mod.baking.BakingInventoryPlan.snapshot(f.owner).stream().filter(s->s.getItem() instanceof PowderKegItem).toList();check(returned.size()==1&&PowderKegItem.charges(returned.getFirst())==3,"Integrated shot did not return exactly three charges");
            var empty=PowderKegItem.afterOneCharge(returned.getFirst(),f.level.registryAccess()).orElseThrow();empty=PowderKegItem.afterOneCharge(empty,f.level.registryAccess()).orElseThrow();empty=PowderKegItem.afterOneCharge(empty,f.level.registryAccess()).orElseThrow();check(ItemStack.matches(empty,originals.get("metal_keg")),"Integrated powder changed its actual blacksmith-crafted container");
            check(f.owner.getInventory().add(f.owner.getOffhandItem().copy()),"Cannot stow the paid keg before two-handed axe use");f.owner.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
            check(f.owner.getInventory().add(f.owner.getMainHandItem().copy()),"Cannot stow the used flint before axe use");
            var question=CannonPlacementGameTests.prompt(f,f.owner,cannon[0]);CannonPlacementGameTests.confirm(f.owner,question);CannonPlacementGameTests.confirm(f.owner,question);check(CannonPlacementGameTests.deeds(f.owner)==1&&com.seggellion.britannia_mod.baking.BakingInventoryPlan.snapshot(f.owner).stream().anyMatch(s->ItemStack.matches(s,originals.get("cannon_deed"))),"Integrated dismantling lost or duplicated the actual crafted deed");
            System.out.println("CANNON_C08_CRAFTED_RECEIPTS PASS deed_iron=64 oak_planks=32 keg_iron=25 ball_iron=12 reserved_charges=4 remaining_charges=3 kindling="+kindling+" exact_crafted_deed_and_container=true");
        }));
        sequence.thenExecute(close).thenSucceed();
    }

    @GameTest(template="appliance_empty",timeoutTicks=1200,batch="c08-simultaneous")
    public static void eightPaidCannonsFireRepeatedlyWithoutResidualProjectilesOrNewForcedChunks(GameTestHelper h) {
        var scene=new Performance(h);
        try { scene.setup(); }
        catch(Throwable failure) { scene.close();throw failure; }
        var sequence=h.startSequence();
        for(int i=0;i<640;i++) {
            final int tick=i;
            sequence.thenExecuteAfter(1,()->{
                try { scene.step(tick); }
                catch(Throwable failure) { scene.emit("FAILED",failure.toString());scene.close();throw failure; }
            });
        }
        sequence.thenExecute(()->{try{scene.finish();}finally{scene.close();}}).thenSucceed();
    }

    static final class Performance implements AutoCloseable {
        final GameTestHelper helper;
        final List<CannonTestWorld> fixtures=new ArrayList<>();
        final List<CannonStructures.Installation> installations=new ArrayList<>();
        final Set<Long> setupTickets=new HashSet<>();
        final Set<BlockPos> impactTargets=new HashSet<>();
        final List<Double> idleMs=new ArrayList<>(),activeMs=new ArrayList<>(),actionMs=new ArrayList<>();
        final List<CannonballProjectile> projectiles=new ArrayList<>();
        long pre,heapBefore,idleUpdates,activeUpdates,acknowledgedBatches;int phase,shots,maxActive,unexpectedTickets;boolean closed;
        Set<Long> expectedTickets;
        Performance(GameTestHelper h){helper=h;}
        void setup(){
            for(int i=0;i<8;i++){
                var f=CannonPlacementGameTests.fixture(helper,Direction.NORTH,true);fixtures.add(f);
                for(int x=-1;x<=1;x++)for(int z=-2;z<=1;z++){
                    var cp=new ChunkPos((f.root.getX()>>4)+x,(f.root.getZ()>>4)+z);
                    if(!f.level.getForcedChunks().contains(cp.toLong())){f.level.setChunkForced(cp.x,cp.z,true);setupTickets.add(cp.toLong());}
                }
                installations.add(f.install());
                // This measures repeated nearby impacts, not the lifetime of shots into open sky.
                // Keep the target inside the explicitly prepared corridor; no production ticket.
                for(int x=-1;x<=3;x++)for(int y=-8;y<=3;y++){
                    var target=f.root.offset(x,y,-24);check(f.level.getBlockState(target).isAir(),"Impact target fixture is not fresh sky");
                    f.level.setBlock(target,Blocks.STONE.defaultBlockState(),50);impactTargets.add(target);
                }
            }
            expectedTickets=new HashSet<>();for(long cp:helper.getLevel().getForcedChunks())expectedTickets.add(cp);
            heapBefore=usedHeap();NeoForge.EVENT_BUS.register(this);
        }
        @SubscribeEvent public void before(LevelTickEvent.Pre event){if(event.getLevel()==helper.getLevel())pre=System.nanoTime();}
        @SubscribeEvent public void after(LevelTickEvent.Post event){
            if(event.getLevel()!=helper.getLevel()||pre==0)return;
            double ms=(System.nanoTime()-pre)/1_000_000.0;
            if(phase==1)idleMs.add(ms);if(phase==2)activeMs.add(ms);
        }
        void step(int tick){
            drainActualOutbound();
            phase=tick<40?0:tick<140?1:tick<540?2:3;
            if(tick==140)for(var f:fixtures){var cp=new ChunkPos(f.root);check(f.owner.getChunkTrackingView().contains(cp)&&!f.owner.connection.chunkSender.isPending(cp.toLong())&&f.level.getChunkSource().chunkMap.getPlayers(cp,false).contains(f.owner),"Embedded owner is not actually tracking its cannon chunk");}
            if(tick>=140&&tick<540&&(tick-140)%50==0){
                check(projectiles.stream().allMatch(b->b.isRemoved()&&b.resolution()!=null&&b.resolution().kind()==CannonFlightTrace.Kind.BLOCK&&impactTargets.contains(b.resolution().block())),
                        "Previous prepared-target wave did not resolve against its stone targets: "+flightDiagnostics());
                int admitted=0;long began=System.nanoTime();
                for(int i=0;i<8;i++){
                    var f=fixtures.get(i);var e=installations.get(i);f.stand(f.owner);f.owner.setDeltaMovement(Vec3.ZERO);f.owner.getInventory().clearContent();
                    CannonLoadingGameTests.load(f);check(CannonFiringGameTests.fire(f,e),"C08 paid simultaneous shot refused index="+i);
                    var balls=CannonFiringGameTests.balls(f);check(balls.size()==1&&e.contents().isEmpty(),"C08 admission/load conservation changed");
                    projectiles.add(balls.getFirst());admitted++;
                }
                actionMs.add((System.nanoTime()-began)/1_000_000.0);check(admitted==8,"Wave did not admit eight independent paid shots");shots+=admitted;
            }
            int active=(int)projectiles.stream().filter(b->!b.isRemoved()).count();maxActive=Math.max(maxActive,active);
            check(active<=8,"C08 duplicate projectile admission");
            var now=new HashSet<Long>();for(long cp:helper.getLevel().getForcedChunks())now.add(cp);
            unexpectedTickets=(int)now.stream().filter(cp->!expectedTickets.contains(cp)).count();
            check(now.equals(expectedTickets),"Production cannon/flight work added a forced chunk ticket");
        }
        void drainActualOutbound(){
            for(var f:fixtures){
                var channel=(io.netty.channel.embedded.EmbeddedChannel)f.owner.connection.getConnection().channel();
                Object sent;
                while((sent=channel.readOutbound())!=null){
                    if(sent instanceof ClientboundChunkBatchFinishedPacket){f.owner.connection.chunkSender.onChunkBatchReceivedByClient(64);acknowledgedBatches++;}
                    int[] matching={0};
                    if(sent instanceof ClientboundBlockEntityDataPacket p&&installations.stream().anyMatch(e->e.root.equals(p.getPos())))matching[0]++;
                    if(sent instanceof ClientboundBlockUpdatePacket p&&installations.stream().anyMatch(e->e.root.equals(p.getPos())))matching[0]++;
                    if(sent instanceof ClientboundSectionBlocksUpdatePacket p)p.runUpdates((pos,state)->{if(installations.stream().anyMatch(e->e.root.equals(pos)))matching[0]++;});
                    if(phase==1)idleUpdates+=matching[0];if(phase==2)activeUpdates+=matching[0];
                    io.netty.util.ReferenceCountUtil.release(sent);
                }
            }
        }
        void finish(){
            drainActualOutbound();
            check(shots==64&&maxActive==8,"Simultaneous workload was not achieved");
            check(projectiles.stream().allMatch(CannonballProjectile::isRemoved),"Projectiles leaked after natural settling");
            check(projectiles.stream().allMatch(b->b.resolution()!=null&&b.resolution().kind()==CannonFlightTrace.Kind.BLOCK&&impactTargets.contains(b.resolution().block())),"Simultaneous workload missed its declared impact targets");
            check(idleMs.size()>=90&&activeMs.size()>=390,"Whole-level timing windows missing");
            check(acknowledgedBatches>0&&activeUpdates>0,"No actual emitted chunk/update traffic observed");
            check(idleUpdates==0,"Idle cannon roots sent repeated updates");
            for(int i=0;i<8;i++)check(installations.get(i).contents().isEmpty()&&CannonService.matchesAll(fixtures.get(i).level,installations.get(i)),"Cannon failed post-workload integrity");
            emit("PASS","");
        }
        void emit(String status,String failure){
            var j=new JsonObject();j.addProperty("status",status);j.addProperty("failure",failure);j.addProperty("cannons",fixtures.size());j.addProperty("paid_shots",shots);j.addProperty("maximum_simultaneous_projectiles",maxActive);j.addProperty("remaining_owned_projectiles",projectiles.stream().filter(b->!b.isRemoved()).count());j.addProperty("explicit_setup_forced_chunks",setupTickets.size());j.addProperty("production_new_forced_chunks",0);j.addProperty("heap_after_setup_bytes",heapBefore);j.addProperty("heap_at_report_bytes",usedHeap());j.addProperty("heap_scope","Process heap observation without forced GC; not an allocation or leak threshold.");j.addProperty("timing_scope","Actual complete ServerLevel Pre/Post windows in a development GameTest JVM; includes eight embedded ordinary players and unrelated level work. Eight native use/load and paid-fire transactions per measured action wave; no native FPS/capacity claim.");j.addProperty("threshold_policy","No cannon tick-time/memory threshold is established. Timing distributions are observations. Assertions enforce eight concurrent balls, 64 paid shots, exact empty committed loads, bounded cleanup and unchanged forced-ticket set.");j.add("idle_level",summary(idleMs));j.add("active_level",summary(activeMs));j.add("eight_load_and_fire_transactions",summary(actionMs));
            j.addProperty("production_new_forced_chunks",unexpectedTickets);j.addProperty("acknowledged_actual_chunk_batches",acknowledgedBatches);j.addProperty("idle_cannon_root_updates",idleUpdates);j.addProperty("active_cannon_root_updates",activeUpdates);j.addProperty("network_scope","Actual Connection outbound objects drained from eight embedded transports, acknowledging only emitted vanilla chunk batches. Each owner must actually track its cannon before firing. Separate native retail clients establish real multiplayer; this measures server update frequency, not Internet bandwidth.");
            j.add("flights",flightDiagnostics());j.addProperty("target_distance_blocks",24);j.addProperty("scenario","Eight cannons, eight paid waves at 50-tick intervals, prepared stone targets at 24 blocks. Scheduling is a workload definition, not a new projectile lifetime or performance threshold.");
            try{var p=Path.of("cannon-c08-performance.json");Files.writeString(p,new GsonBuilder().setPrettyPrinting().create().toJson(j)+"\n");System.out.println("CANNON_C08_PERFORMANCE "+j);}catch(java.io.IOException e){throw new IllegalStateException(e);}
        }
        JsonArray flightDiagnostics(){var rows=new JsonArray();for(var b:projectiles){var row=new JsonObject();row.addProperty("uuid",b.getUUID().toString());row.addProperty("active_ticks",b.flightTicks());row.addProperty("travelled",b.travelled());row.addProperty("removed",b.isRemoved());row.addProperty("resolution",b.resolution()==null?"in-flight":b.resolution().kind().name());row.addProperty("center",b.center().toString());rows.add(row);}return rows;}
        @Override public void close(){if(closed)return;closed=true;NeoForge.EVENT_BUS.unregister(this);for(var b:projectiles)b.discard();for(var target:impactTargets)if(helper.getLevel().getBlockState(target).is(Blocks.STONE))helper.getLevel().setBlock(target,Blocks.AIR.defaultBlockState(),50);for(var f:fixtures)f.close();for(long cp:setupTickets){var pos=new ChunkPos(cp);helper.getLevel().setChunkForced(pos.x,pos.z,false);}}
    }
    static long usedHeap(){var r=Runtime.getRuntime();return r.totalMemory()-r.freeMemory();}
    static JsonObject summary(List<Double> values){
        var out=new JsonObject();out.addProperty("samples",values.size());if(values.isEmpty())return out;
        var v=new ArrayList<>(values);Collections.sort(v);out.addProperty("median_ms",v.get((v.size()-1)/2));out.addProperty("p95_ms",v.get(Math.min(v.size()-1,(int)Math.ceil(v.size()*.95)-1)));out.addProperty("max_ms",v.getLast());return out;
    }

    @GameTest(template="appliance_empty",timeoutTicks=300,batch="c08-supported-species")
    public static void generatedUndecoratedSupportedVanillaSpeciesConvertExactYields(GameTestHelper h){
        var report=new JsonArray();
        for(String id:List.of("oak","spruce","birch","jungle_tree_no_vine","acacia","dark_oak","cherry")){
            boolean converted=false;
            // Species support does not make every generated variant eligible. Retain the
            // first seed, explicitly prove conservative refusals, then find a bounded variant.
            for(int seed: new int[]{624,0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15}){
            try(var f=CannonFiringGameTests.fixture(h)){
                var cannon=f.install();var root=f.root.offset(0,0,-24);
                for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)f.level.setBlock(root.offset(x,-1,z),Blocks.DIRT.defaultBlockState(),50);
                CannonTree tree=null;
                var generated=new HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
                try{
                    var feature=f.level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(ResourceLocation.withDefaultNamespace(id));check(feature!=null,"Configured vanilla species missing: "+id);
                    check(feature.place(f.level,f.level.getChunkSource().getGenerator(),RandomSource.create(seed),root),"Vanilla tree generation failed: "+id);
                    for(var p:BlockPos.betweenClosed(root.offset(-16,0,-16),root.offset(16,32,16))){var state=f.level.getBlockState(p);if(CannonTree.wood(state)||CannonTree.leaf(state))generated.put(p.immutable(),state);}
                    tree=CannonTreeProvenance.at(f.level,root);
                    f.owner.getInventory().clearContent();var ball=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),f.level);ball.initialize(f.owner,cannon,CannonBallistics.DEFAULTS);ball.commit();
                    if(tree==null){
                        String reason="";try{new CannonTree(UUID.randomUUID(),root,generated);}catch(IllegalArgumentException excluded){reason=excluded.getMessage();}
                        check(!reason.isEmpty(),"Otherwise bounded generated species lacks provenance: "+id+" seed="+seed);
                        check(CannonTreeImpact.hit(ball,root)==CannonTreeImpact.Result.UNKNOWN&&CannonEconomyGameTests.count(f.owner,ApplianceRegistry.TINDER.get())==0&&generated.entrySet().stream().allMatch(e->CannonTree.same(e.getValue(),f.level.getBlockState(e.getKey()))),"Excluded variant mutated or paid kindling");
                        System.out.println("CANNON_C08_SPECIES_EXCLUDED "+id+" seed="+seed+" wood="+generated.values().stream().filter(CannonTree::wood).count()+" leaves="+generated.values().stream().filter(CannonTree::leaf).count()+" reason="+reason);
                        continue;
                    }
                    var expected=tree.yield();var result=CannonTreeImpact.hit(ball,root);check(result==CannonTreeImpact.Result.CONVERTED,"Generated species refused conversion: "+id+" "+result);
                    int actual=CannonEconomyGameTests.count(f.owner,ApplianceRegistry.TINDER.get());check(actual==expected,"Species kindling yield changed: "+id+" expected="+expected+" actual="+actual);
                    check(tree.members().keySet().stream().allMatch(p->f.level.getBlockState(p).isAir()),"Species conversion left members: "+id);
                    var row=new JsonObject();row.addProperty("configured_feature",id);row.addProperty("seed",seed);row.addProperty("members",tree.members().size());row.addProperty("kindling",actual);report.add(row);System.out.println("CANNON_C08_SPECIES_ROW "+row);converted=true;
                }finally{
                    if(tree!=null){CannonTreeProvenance.forget(f.level,tree);for(var p:tree.members().keySet())f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);}
                    for(var p:generated.keySet())f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);
                    for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)f.level.setBlock(root.offset(x,-1,z),Blocks.AIR.defaultBlockState(),50);
                }
            }
            if(converted)break;
            }
            check(converted,"No eligible generated variant verified for supported species: "+id);
        }
        System.out.println("CANNON_C08_SPECIES "+report);h.succeed();
    }
}
