package com.seggellion.britannia_mod.gametest.cannon;

import com.seggellion.britannia_mod.cannon.CannonModelSpace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.registries.RegisterEvent;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** C01 development-only art anchor. No item, survival placement, occupancy, or gameplay. */
@EventBusSubscriber(modid="britannia_mod", bus=EventBusSubscriber.Bus.MOD)
public final class CannonArtPreview {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("britannia_mod", "cannon_art_preview");
    public static Block block;
    public static BlockEntityType<Controller> type;
    private CannonArtPreview() {}
    public static boolean enabled() { return !FMLLoader.isProduction() && Boolean.getBoolean("britannia.cannonArtPreview"); }

    @SubscribeEvent public static void register(RegisterEvent event) {
        if (!enabled()) return;
        if (event.getRegistryKey().equals(Registries.BLOCK)) {
            block = new ArtBlock(); event.register(Registries.BLOCK, ID, () -> block);
        } else if (event.getRegistryKey().equals(Registries.BLOCK_ENTITY_TYPE)) {
            type = BlockEntityType.Builder.of(Controller::new, block).build(null);
            event.register(Registries.BLOCK_ENTITY_TYPE, ID, () -> type);
        }
    }

    private static final class ArtBlock extends Block implements EntityBlock {
        ArtBlock() {
            super(Properties.of().noOcclusion().strength(-1, 3600000));
            registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(BlockStateProperties.HORIZONTAL_FACING); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Controller(pos, state); }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            // Fixture outline only; C03 owns per-member physical shapes.
            Direction facing=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            var a=CannonModelSpace.world(BlockPos.ZERO,facing,new net.minecraft.world.phys.Vec3(-15.91,.02,-35.8));
            var b=CannonModelSpace.world(BlockPos.ZERO,facing,new net.minecraft.world.phys.Vec3(15.91,31,44));
            return Shapes.create(new AABB(a,b));
        }
        @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return Shapes.empty(); }
    }

    public static final class Controller extends BlockEntity implements GeoBlockEntity {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
        private double yaw, elevation;
        public Controller(BlockPos pos,BlockState state) { super(CannonArtPreview.type,pos,state); }
        public double yaw() { return yaw; }
        public double elevation() { return elevation; }
        public void setArtPose(double yaw,double elevation) {
            if (!Double.isFinite(yaw)||!Double.isFinite(elevation)||Math.abs(yaw)>8||elevation<0||elevation>30)
                throw new IllegalArgumentException("C01 art study pose outside tested domain");
            this.yaw=yaw;this.elevation=elevation;setChanged();
            if(level!=null&&!level.isClientSide) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);tag.putInt("CannonArtSchema",1);tag.putDouble("Yaw",yaw);tag.putDouble("Elevation",elevation);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            double y=tag.getDouble("Yaw"),e=tag.getDouble("Elevation");
            yaw=Double.isFinite(y)?Math.clamp(y,-8,8):0;elevation=Double.isFinite(e)?Math.clamp(e,0,30):0;
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { var tag=new CompoundTag();saveAdditional(tag,registries);return tag; }
        @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries) { loadAdditional(tag,registries); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        @Override public void onDataPacket(Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries) { handleUpdateTag(packet.getTag(),registries); }
        public AABB getRenderBoundingBox() { return CannonModelSpace.renderBounds(worldPosition); }
        @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
        @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }
}
