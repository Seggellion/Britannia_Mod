package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.gametest.*;

/** Real historical body shapes/parts, not current geometry with an old version number. */
@GameTestHolder("britannia_baking")
@PrefixGameTestTemplate(false)
public final class BakingHistoricalGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=250,skyAccess=true,batch="baking-historical-geometry")
    public static void paidFoodWorksInSavedOvenGeometriesTwoThroughSevenWithoutResizing(GameTestHelper h) throws ReflectiveOperationException {
        int cases=0;
        for(int version=2;version<=7;version++) for(var variant:List.of(ApplianceVariant.COBBLESTONE_OVEN,ApplianceVariant.SANDSTONE_OVEN)) for(var facing:Direction.Plane.HORIZONTAL) {
            try(var f=new ApplianceGameTests.Fixture(h)) {
                var e=install(f,variant,facing,version);var members=Set.copyOf(e.cells.keySet());var id=e.id;
                var cavity=ApplianceCorrectedGeometry.cavity(e.root,facing,version);check(cavity.getY()==e.root.getY()+(version<=4?2:1),"historical cavity relocated");
                var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.OATS,1,0,2371).write(loaf);f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf);
                f.owner.gameMode.useItemOn(f.owner,f.level,loaf,InteractionHand.MAIN_HAND,BakingOvenGameTests.aim(f,f.owner,e,false));
                check(f.owner.getMainHandItem().isEmpty() && f.level.getBlockEntity(cavity) instanceof BakingContentBlockEntity,"historical native insertion "+version+"/"+variant+"/"+facing);
                var food=(BakingContentBlockEntity)f.level.getBlockEntity(cavity);check(BakingState.read(food.payload()).orElseThrow().heatedTicks()==2371,"historical insertion reset heat");
                var tag=food.saveWithoutMetadata(f.level.registryAccess());var restored=new BakingContentBlockEntity(cavity,food.getBlockState());restored.loadWithComponents(tag,f.level.registryAccess());check(ItemStack.matches(food.payload(),restored.payload()),"historical content serialization");
                check(ApplianceService.redeedRefusal(f.level,f.owner,e).isPresent(),"historical paid food ignored by re-deed");
                f.owner.gameMode.useItemOn(f.owner,f.level,ItemStack.EMPTY,InteractionHand.MAIN_HAND,BakingOvenGameTests.aim(f,f.owner,e,true));
                check(f.level.isEmptyBlock(cavity) && BakingState.read(f.owner.getMainHandItem()).orElseThrow().heatedTicks()==2371,"historical extraction reset/lost food");
                check(e.geometryVersion==version && e.id.equals(id) && e.cells.keySet().equals(members) && ApplianceService.matchesAll(f.level,e),"historical oven resized or identity changed");
                var saved=ApplianceStructures.load(f.data().save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess());check(!saved.quarantined() && saved.byId(id).geometryVersion==version,"historical journal roundtrip");cases++;
            }
        }
        check(cases==48,"historical coverage");System.out.println("BAKING_HISTORICAL_GEOMETRY PASS versions=2..7 materials=2 facings=4 native_paid_insert_extract_cases="+cases);h.succeed();
    }
    private static void check(boolean v,String m) {if(!v) throw new GameTestAssertException(m);}
    private static ApplianceStructures.Installation install(ApplianceGameTests.Fixture f,ApplianceVariant variant,Direction facing,int version) throws ReflectiveOperationException {
        if(version==7) return f.install(variant,facing);
        f.prepareDeed(variant,facing);
        if(version==2) {
            var place=ApplianceService.class.getDeclaredMethod("placeLegacy",ServerPlayer.class,BlockPos.class,Direction.class,ApplianceVariant.class);place.setAccessible(true);
            check((boolean)place.invoke(null,f.owner,f.root.below(),facing,variant),"legacy2 placement");return f.data().at(f.root);
        }
        var shaft=f.shaft(facing);var terminal=shaft.above();var pieces=new LinkedHashMap<BlockPos,String>();
        for(var row:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,version)) pieces.put(ApplianceGeometry.world(f.root,facing,row.offset()),row.piece());
        for(int y=shaft.getY();y<=terminal.getY();y++) for(var row:ApplianceCorrectedGeometry.shaft(y==terminal.getY(),version)) pieces.put(ApplianceGeometry.world(new BlockPos(shaft.getX(),y,shaft.getZ()),facing,row.offset()),row.piece());
        var cells=new LinkedHashMap<BlockPos,ApplianceStructures.Cell>();
        for(var row:pieces.entrySet()) {
            var p=row.getKey();var original=f.level.getBlockState(p);check(original.isAir(),"occupied historical fixture");
            var placed=p.equals(f.root)?ApplianceRegistry.ROOTS.get(variant).get().defaultBlockState().setValue(AppliancePartBlock.FACING,facing).setValue(AppliancePartBlock.PART,1)
                :(p.equals(ApplianceCorrectedGeometry.bakingSupport(f.root,facing,version))?ApplianceRegistry.BAKING_FLOORS:ApplianceRegistry.FRAGMENTS).get(variant.material()).get().defaultBlockState().setValue(ApplianceFragmentBlock.TERMINAL,p.equals(terminal));
            cells.put(p,new ApplianceStructures.Cell(original,new CompoundTag(),placed,ApplianceFragmentBlockEntity.descriptor(row.getValue(),facing)));
        }
        var e=new ApplianceStructures.Installation(UUID.randomUUID(),f.owner.getUUID(),f.house.getHouseUuid(),variant,f.root,facing,terminal,cells,ApplianceStructures.Status.PREPARING,version,Map.of(),Integer.MIN_VALUE,null);
        var apply=ApplianceService.class.getDeclaredMethod("applyPlacement",ServerLevel.class,ServerPlayer.class,ItemStack.class,ApplianceStructures.Installation.class,ApplianceStructures.class,StructureRecord.class);
        var mutation=ApplianceService.class.getDeclaredMethod("mutation",Supplier.class);apply.setAccessible(true);mutation.setAccessible(true);
        check((boolean)mutation.invoke(null,(Supplier<Boolean>)()->{try {return (boolean)apply.invoke(null,f.level,f.owner,f.owner.getMainHandItem(),e,f.data(),f.house);} catch(ReflectiveOperationException ex) {throw new IllegalStateException(ex);}}),"historical transaction "+version);
        return e;
    }
}
