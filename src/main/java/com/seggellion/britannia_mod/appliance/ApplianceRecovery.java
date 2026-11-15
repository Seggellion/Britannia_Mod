package com.seggellion.britannia_mod.appliance;

import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-owned recovery journal. Unloaded cells stay pending; foreign replacements stay untouched.
 * Credits are recorded at payment/fuel boundaries, never inferred from a missing controller.
 * Claims precede inventory/spawn callbacks, and the installation stays reserved until completion. */
public final class ApplianceRecovery extends SavedData {
    private static final Map<ServerLevel,LinkedHashSet<UUID>> INSPECT=new WeakHashMap<>();
    private static final Map<ServerLevel,LinkedHashSet<UUID>> EXTINGUISH=new WeakHashMap<>();
    private static final Set<ServerLevel> STARTED=Collections.newSetFromMap(new WeakHashMap<>());
    private static final class Credit {
        boolean deedKnown,paid,fuelKnown;int queued,pending,charcoal;
    }
    private static final class Task {
        UUID beneficiary;final LinkedHashSet<BlockPos> remaining=new LinkedHashSet<>();
        final ArrayList<ItemStack> owed=new ArrayList<>();boolean foodDone;
        CompoundTag original=new CompoundTag();
    }
    private final Map<UUID,Credit> credits=new LinkedHashMap<>();
    private final Map<UUID,Task> tasks=new LinkedHashMap<>();
    private final Map<UUID,CompoundTag> archive=new LinkedHashMap<>();
    private final ListTag rejected=new ListTag();private CompoundTag unknown;private boolean working;private int taskCursor;
    public static ApplianceRecovery get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(ApplianceRecovery::new,ApplianceRecovery::load),"britannia_appliance_recovery");
    }
    public static void schedule(ServerLevel level,UUID id) {INSPECT.computeIfAbsent(level,k->new LinkedHashSet<>()).add(id);}
    public static void deferExtinguish(ServerLevel level,UUID id){EXTINGUISH.computeIfAbsent(level,k->new LinkedHashSet<>()).add(id);schedule(level,id);}
    public int pendingCount(){return tasks.size();}
    public int owedCount(){return tasks.values().stream().flatMap(t->t.owed.stream()).mapToInt(ItemStack::getCount).sum();}
    public void recordPlacement(ServerLevel level,ApplianceStructures.Installation e,boolean paid) {
        var c=credits.computeIfAbsent(e.id,k->new Credit());c.deedKnown=true;c.paid=paid;capture(level,e);setDirty();
    }
    public void forget(UUID id){if(credits.remove(id)!=null)setDirty();}
    public void capture(ServerLevel level,ApplianceStructures.Installation e) {
        if(tasks.containsKey(e.id))return;
        var root=ApplianceService.controller(level,e);
        if(root==null || !e.id.equals(root.installationId) || root.invalidFuel)return;
        var c=credits.computeIfAbsent(e.id,k->new Credit());
        int queued=root.fuel.queuedTinder(),pending=root.fuel.pendingTinder(),charcoal=root.charcoal.pending();
        if(!c.fuelKnown || c.queued!=queued || c.pending!=pending || c.charcoal!=charcoal) {c.fuelKnown=true;c.queued=queued;c.pending=pending;c.charcoal=charcoal;setDirty();}
    }
    /** Called only after native axe confirmation, or after a loaded member mismatch is verified. */
    public boolean begin(ServerLevel level,ApplianceStructures.Installation e,ServerPlayer admin) {
        var data=ApplianceStructures.get(level);
        if(working || ApplianceService.mutating() || unknown!=null || data.quarantined() || data.byId(e.id)!=e
                || e.status==ApplianceStructures.Status.PREPARING
                || admin!=null && (admin.serverLevel()!=level || admin.isSpectator() || !ApplianceAuthorization.isAdmin(admin)))return false;
        if(tasks.containsKey(e.id)){process(level,e);return true;}
        capture(level,e);var c=credits.get(e.id);var task=new Task();
        task.beneficiary=admin==null?e.creator:admin.getUUID();task.remaining.addAll(e.cells.keySet());
        // Preserve the complete original restoration scope and any malformed runtime for inspection.
        for(var raw:data.save(new CompoundTag(),level.registryAccess()).getList("Installations",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)raw;if(row.hasUUID("Id")&&row.getUUID("Id").equals(e.id)){task.original.put("Installation",row.copy());break;}
        }
        var root=ApplianceService.controller(level,e);
        if(root!=null && e.id.equals(root.installationId))task.original.put("Controller",root.saveWithFullMetadata(level.registryAccess()));
        boolean creative=admin!=null && admin.hasInfiniteMaterials();
        // An intact legacy journal already authorizes the established manual re-deeding entitlement.
        // Damaged/automatic recovery needs the explicit paid receipt; never guess a failed placement.
        boolean legacyManual=admin!=null && e.status==ApplianceStructures.Status.COMMITTED && ApplianceService.matchesAll(level,e);
        if(!creative && (c!=null&&c.deedKnown?c.paid:legacyManual))task.owed.add(new ItemStack(ApplianceRegistry.DEEDS.get(e.variant).get()));
        int whole=c!=null&&c.fuelKnown?(creative?c.pending:c.queued+c.pending):0;
        while(whole>0){int n=Math.min(64,whole);task.owed.add(new ItemStack(ApplianceRegistry.TINDER.get(),n));whole-=n;}
        if(c!=null&&c.fuelKnown&&c.charcoal>0)task.owed.add(new ItemStack(net.minecraft.world.item.Items.CHARCOAL,c.charcoal));
        if(c==null || !c.deedKnown)task.original.putString("DeedReceipt","Legacy or missing: automatic/damaged recovery grants no guessed deed");
        if(c==null || !c.fuelKnown)task.original.putString("FuelReceipt","Missing: no guessed fuel");
        tasks.put(e.id,task);e.status=ApplianceStructures.Status.REMOVING;e.dirty=true;data.setDirty();setDirty();
        if(root!=null && e.id.equals(root.installationId)){root.fuel.extinguish();root.synchronize();}
        process(level,e);
        if(admin!=null)ApplianceService.tell(admin,"Recovery recorded. Verified members are restored as their chunks load; any blocked delivery remains owed.");
        return true;
    }
    public void tick(ServerLevel level) {
        var data=ApplianceStructures.get(level);
        if(STARTED.add(level))for(var e:data.all())schedule(level,e.id);
        if(working || ApplianceService.mutating() || unknown!=null || data.quarantined())return;
        var effects=EXTINGUISH.computeIfAbsent(level,k->new LinkedHashSet<>());
        for(int n=0;n<32&&!effects.isEmpty();n++) {
            var id=effects.iterator().next();effects.remove(id);var e=data.byId(id);if(e==null)continue;
            var root=ApplianceService.controller(level,e);if(root!=null&&e.id.equals(root.installationId)){root.fuel.extinguish();root.synchronize();}
            ApplianceService.refresh(level,e,false);
        }
        var queue=INSPECT.computeIfAbsent(level,k->new LinkedHashSet<>());
        for(int n=0;n<32&&!queue.isEmpty();n++) {
            var id=queue.iterator().next();queue.remove(id);var e=data.byId(id);if(e==null || tasks.containsKey(id) || e.status==ApplianceStructures.Status.PREPARING)continue;
            capture(level,e);boolean damaged=false;
            // A loaded mismatch is evidence. An unloaded member is neither air nor evidence.
            for(var row:e.cells.entrySet())if(ApplianceService.available(level,row.getKey())&&!ApplianceService.matches(level,row.getKey(),row.getValue(),e)){com.mojang.logging.LogUtils.getLogger().warn("Appliance {} loaded structural mismatch at {}: {}; scheduling saved recovery",e.id,row.getKey(),level.getBlockState(row.getKey()));damaged=true;break;}
            if(damaged)begin(level,e,null);
        }
        if(level.getGameTime()%20==0&&!tasks.isEmpty()) {
            var ids=List.copyOf(tasks.keySet());for(int n=0;n<Math.min(32,ids.size());n++) {var id=ids.get(Math.floorMod(taskCursor++,ids.size()));var e=data.byId(id);if(e!=null)process(level,e);}
        }
    }
    private boolean owned(ServerLevel level,BlockPos pos,ApplianceStructures.Cell cell,ApplianceStructures.Installation e) {
        var state=level.getBlockState(pos);
        if(state.getBlock()!=cell.placed().getBlock())return false;
        if(pos.equals(e.root))return level.getBlockEntity(pos) instanceof ApplianceBlockEntity root&&e.id.equals(root.installationId);
        if(state.getBlock() instanceof ApplianceFragmentBlock)return level.getBlockEntity(pos) instanceof ApplianceFragmentBlockEntity f&&e.id.equals(f.installationId);
        return ApplianceService.matches(level,pos,cell,e); // Older no-BE members require the exact saved type/part/facing.
    }
    private void process(ServerLevel level,ApplianceStructures.Installation e) {
        if(working)return;var task=tasks.get(e.id);if(task==null)return;
        if(!e.cells.keySet().containsAll(task.remaining) || !task.original.getCompound("Installation").hasUUID("Id") || !e.id.equals(task.original.getCompound("Installation").getUUID("Id")))return;
        working=true;
        try {ApplianceService.mutation(()->{
            if(!task.foodDone) {
                boolean checked=true;
                if(e.variant.kind()==ApplianceKind.OVEN)for(var pos:List.of(ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion),ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion))) {
                    if(!ApplianceService.available(level,pos)){checked=false;continue;}
                    if(level.getBlockEntity(pos) instanceof BakingContentBlockEntity food) {
                        // Baking validates its saved payment identity before detaching.
                        if(!BakingOvenService.recoverInstallation(food,e.id))checked=false;
                    }else if(level.getBlockEntity(pos) instanceof GrabbyPlacedItemBlockEntity host&&host.grabbyState().grabbyManaged()&&!host.grabbyPayload().isEmpty()) {
                        var paid=host.grabbyPayload().copy();
                        // The opaque host's exact payload enters this same persisted outbox, once.
                        task.owed.add(paid);host.detachGrabbyPayload();setDirty();level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
                task.foodDone=checked;setDirty();
            }
            var positions=new ArrayList<>(task.remaining);positions.remove(e.root);Collections.reverse(positions);positions.add(e.root);
            for(var pos:positions) {
                if(!task.remaining.contains(pos)||!ApplianceService.available(level,pos))continue;
                var cell=e.cells.get(pos);var state=level.getBlockState(pos);
                if(owned(level,pos,cell,e) || state.isAir() && level.getBlockEntity(pos)==null) {
                    if(!ApplianceRoofAdapter.restore(level,pos,cell.original(),cell.roofData()))continue;
                } else if(!state.equals(cell.original()) || !ApplianceRoofAdapter.capture(level.getBlockEntity(pos)).equals(cell.roofData())) {
                    // Never erase a foreign replacement or its inventory. Keep its displaced original journal.
                    var skipped=task.original.getList("PreservedReplacements",Tag.TAG_LONG);skipped.add(LongTag.valueOf(pos.asLong()));task.original.put("PreservedReplacements",skipped);
                }
                task.remaining.remove(pos);setDirty();
            }
            deliver(level,e,task);
            if(task.remaining.isEmpty()&&task.foodDone&&task.owed.isEmpty()) {
                archive.put(e.id,task.original.copy());tasks.remove(e.id);credits.remove(e.id);ApplianceStructures.get(level).remove(e);setDirty();
            }
            return null;
        });}finally{working=false;}
    }
    private void deliver(ServerLevel level,ApplianceStructures.Installation e,Task task) {
        var player=level.getServer().getPlayerList().getPlayer(task.beneficiary);
        if(player!=null && player.serverLevel()==level && player.isAlive()&&!player.isSpectator()&&!task.owed.isEmpty()) {
            var items=task.owed.stream().map(ItemStack::copy).toList();
            var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(player),player.getInventory().selected,player.getMainHandItem(),player.getOffhandItem(),items);
            if(plan.isPresent()&&plan.get().apply(player,()->{task.owed.clear();setDirty();return true;}))return;
        }
        var pos=e.root.relative(e.facing,2);if(!ApplianceService.available(level,pos))return;
        while(!task.owed.isEmpty()) {
            var paid=task.owed.removeFirst();setDirty();
            var item=new ItemEntity(level,pos.getX()+.5,pos.getY()+.2,pos.getZ()+.5,paid.copy());item.setDefaultPickUpDelay();item.setTarget(task.beneficiary);
            if(!level.addFreshEntity(item)){task.owed.addFirst(paid);setDirty();break;}
        }
    }
    public static ApplianceRecovery load(CompoundTag tag,HolderLookup.Provider provider) {
        var out=new ApplianceRecovery();
        if(!tag.contains("Schema",Tag.TAG_INT) || tag.getInt("Schema")!=1 || !(tag.get("Credits") instanceof ListTag cr) || !(tag.get("Tasks") instanceof ListTag ts) || cr.size()>10000 || ts.size()>10000){out.unknown=tag.copy();return out;}
        out.rejected.addAll(tag.getList("Rejected",Tag.TAG_COMPOUND).copy());
        for(var raw:cr)try {
            var row=(CompoundTag)raw;if(!row.hasUUID("Id")||!row.contains("DeedKnown",Tag.TAG_BYTE)||!row.contains("Paid",Tag.TAG_BYTE)||!row.contains("FuelKnown",Tag.TAG_BYTE)||!row.contains("Queued",Tag.TAG_INT)||!row.contains("Pending",Tag.TAG_INT))throw new IllegalArgumentException();var c=new Credit();c.deedKnown=row.getBoolean("DeedKnown");c.paid=row.getBoolean("Paid");c.fuelKnown=row.getBoolean("FuelKnown");c.queued=row.getInt("Queued");c.pending=row.getInt("Pending");
            if(row.contains("Charcoal")&&!row.contains("Charcoal",Tag.TAG_INT))throw new IllegalArgumentException();
            c.charcoal=row.getInt("Charcoal");
            if(c.queued<0||c.queued>10||c.pending<0||c.pending>60||c.charcoal<0||c.charcoal>ApplianceCharcoal.CAPACITY||out.credits.putIfAbsent(row.getUUID("Id"),c)!=null)throw new IllegalArgumentException();
        }catch(RuntimeException ex){out.rejected.add(raw.copy());}
        for(var raw:ts)try {
            var row=(CompoundTag)raw;if(!row.hasUUID("Id")||!row.hasUUID("Beneficiary")||!(row.get("Remaining") instanceof ListTag rem)||rem.size()>1024||!(row.get("Owed") instanceof ListTag owed)||owed.size()>100)throw new IllegalArgumentException();
            var t=new Task();t.beneficiary=row.getUUID("Beneficiary");for(var p:rem){if(!(p instanceof LongTag)||!t.remaining.add(BlockPos.of(((LongTag)p).getAsLong())))throw new IllegalArgumentException();}
            for(var item:owed){var stack=ItemStack.parse(provider,item).orElseThrow();if(stack.isEmpty()||stack.getCount()>stack.getMaxStackSize())throw new IllegalArgumentException();t.owed.add(stack);}t.foodDone=row.getBoolean("FoodDone");t.original=row.getCompound("Original").copy();
            if(out.tasks.putIfAbsent(row.getUUID("Id"),t)!=null)throw new IllegalArgumentException();
        }catch(RuntimeException ex){out.rejected.add(raw.copy());}
        for(var raw:tag.getList("Archive",Tag.TAG_COMPOUND)){var row=(CompoundTag)raw;if(row.hasUUID("Id"))out.archive.put(row.getUUID("Id"),row.getCompound("Original").copy());}
        // Malformed recovery authority is retained, and blocks automatic payouts until inspected.
        if(!out.rejected.isEmpty())out.unknown=tag.copy();return out;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        if(unknown!=null)return unknown.copy();tag.putInt("Schema",1);tag.put("Rejected",rejected.copy());var cr=new ListTag();var ts=new ListTag();var ar=new ListTag();
        credits.forEach((id,c)->{var row=new CompoundTag();row.putUUID("Id",id);row.putBoolean("DeedKnown",c.deedKnown);row.putBoolean("Paid",c.paid);row.putBoolean("FuelKnown",c.fuelKnown);row.putInt("Queued",c.queued);row.putInt("Pending",c.pending);row.putInt("Charcoal",c.charcoal);cr.add(row);});
        tasks.forEach((id,t)->{var row=new CompoundTag();row.putUUID("Id",id);row.putUUID("Beneficiary",t.beneficiary);row.putBoolean("FoodDone",t.foodDone);row.put("Original",t.original.copy());var rem=new ListTag();t.remaining.forEach(p->rem.add(LongTag.valueOf(p.asLong())));row.put("Remaining",rem);var owed=new ListTag();t.owed.forEach(s->owed.add(s.save(provider)));row.put("Owed",owed);ts.add(row);});
        archive.forEach((id,original)->{var row=new CompoundTag();row.putUUID("Id",id);row.put("Original",original.copy());ar.add(row);});tag.put("Credits",cr);tag.put("Tasks",ts);tag.put("Archive",ar);return tag;
    }
}
