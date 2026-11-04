package com.seggellion.britannia_mod.appliance;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Cell-clipped owned masonry; no segment ticker or full-cube edge collision. */
public final class ApplianceFragmentBlock extends Block implements EntityBlock {
    public static final BooleanProperty TERMINAL=BooleanProperty.create("terminal");
    public static final IntegerProperty LEVEL=IntegerProperty.create("level",0,10);
    public final ApplianceMaterial material;
    public final boolean bakingSupport;
    public ApplianceFragmentBlock(ApplianceMaterial material){this(material,false);}
    public ApplianceFragmentBlock(ApplianceMaterial material,boolean bakingSupport){super(properties(bakingSupport));this.material=material;this.bakingSupport=bakingSupport;registerDefaultState(stateDefinition.any().setValue(TERMINAL,false).setValue(LEVEL,0));}
    private static Properties properties(boolean bakingSupport){var p=Properties.of().strength(3.5f).noOcclusion().dynamicShape().pushReaction(PushReaction.BLOCK);return bakingSupport?p.forceSolidOn():p;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(TERMINAL,LEVEL);}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ApplianceFragmentBlockEntity(p,s);}
    @Override protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){if(!l.isClientSide&&s.getValue(TERMINAL))l.scheduleTick(p,this,100);}
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,net.minecraft.util.RandomSource r){
        if(!s.getValue(TERMINAL))return;
        var e=ApplianceStructures.get(l).at(p);var root=e==null?null:ApplianceService.controller(l,e);
        boolean active=e!=null&&!e.dirty&&e.status==ApplianceStructures.Status.COMMITTED&&e.terminal.equals(p)&&root!=null&&root.fuel.ignited();
        if(!active){if(s.getValue(LEVEL)!=0)l.setBlock(p,s.setValue(LEVEL,0),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);if(l.getBlockEntity(p) instanceof ApplianceFragmentBlockEntity f&&f.burning)f.synchronizeFuel(root,e==null?ApplianceKind.FIREPLACE:e.variant.kind(),false);}
        l.scheduleTick(p,this,100);
    }
    @Override public void animateTick(BlockState s,Level l,BlockPos p,net.minecraft.util.RandomSource r){if(s.getValue(TERMINAL))ApplianceClientEffects.terminalSeen.accept(l,p);}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return l.getBlockEntity(p) instanceof ApplianceFragmentBlockEntity f?f.shape(l,p,c):Shapes.empty();}
    @Override protected VoxelShape getBlockSupportShape(BlockState s,BlockGetter l,BlockPos p){
        // An overhanging roof does not change the real floor's sturdy top at y=1.
        return bakingSupport?Shapes.box(0,.8125,0,1,1,1):super.getBlockSupportShape(s,l,p);
    }
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder b){return List.of();}
    @Override protected ItemInteractionResult useItemOn(ItemStack s,BlockState state,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){return ApplianceInteraction.use(l,p,player,hand,s);}
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){return ApplianceInteraction.empty(l,p,player);}
    @Override protected void onRemove(BlockState old,Level l,BlockPos p,BlockState next,boolean moving){if(l instanceof ServerLevel server&&old.getBlock()!=next.getBlock())ApplianceService.damage(server,p);if(!ApplianceService.removeInertEntity(l,p,old,next))super.onRemove(old,l,p,next,moving);}
}
