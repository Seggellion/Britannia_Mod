package com.seggellion.britannia_mod.grabbyhands.blockentity;

import com.seggellion.britannia_mod.grabbyhands.GrabbyInstanceState;
import com.seggellion.britannia_mod.grabbyhands.GrabbyPayloadHolder;
import com.seggellion.britannia_mod.grabbyhands.GrabbyProvenanceHolder;
import com.seggellion.britannia_mod.registry.GrabbyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Holds a complete {@link ItemStack} as a physical world object. Flour hosts may additionally
 * carry two independent, ordered sack payloads; ordinary Grabby items retain the single-payload path.
 *
 * <p>The payload is stored and restored <em>opaquely</em>. This class never inspects what the item
 * is, never enumerates its components, and never rebuilds it from a registry ID. That is the whole
 * point: a future item property cannot become a data-loss bug here, because nothing here knows what
 * properties exist.
 *
 * <p>Every payload is synced to clients because the renderer needs it. Provenance is synced in its
 * redacted form, so the placer's UUID stays server-side.
 */
public class GrabbyPlacedItemBlockEntity extends BlockEntity
        implements GrabbyProvenanceHolder, GrabbyPayloadHolder {

    private static final String TAG_PAYLOAD = "Payload";

    private ItemStack payload = ItemStack.EMPTY;
    // Bottom-to-top opaque extra sacks. Missing in old saves means exactly one Payload, never three.
    private final List<ItemStack> additionalBags = new ArrayList<>();
    private GrabbyInstanceState grabbyState = GrabbyInstanceState.worldPlaced();

    public GrabbyPlacedItemBlockEntity(BlockPos pos, BlockState state) {
        super(GrabbyRegistry.PLACED_ITEM_BLOCK_ENTITY.get(), pos, state);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof net.minecraft.server.level.ServerLevel server
                && payload.getItem() instanceof com.seggellion.britannia_mod.baking.FlourBagItem)
            server.scheduleTick(worldPosition,getBlockState().getBlock(),1);
    }

    // ------------------------------------------------------------------
    // Payload
    // ------------------------------------------------------------------

    @Override
    public ItemStack grabbyPayload() {
        return payload;
    }

    @Override
    public void setGrabbyPayload(ItemStack payload) {
        this.payload = Objects.requireNonNull(payload, "payload").copy();
        additionalBags.clear();
        synchronise();
    }

    /** Defensive complete snapshots; individual components and flour identities are never merged. */
    public List<ItemStack> flourBags() {
        var result = new ArrayList<ItemStack>();
        if (!payload.isEmpty()) result.add(payload.copy());
        additionalBags.forEach(item -> result.add(item.copy()));
        return List.copyOf(result);
    }

    public void setFlourBags(List<ItemStack> bags) {
        if (bags.isEmpty() || bags.size()>3 || bags.stream().anyMatch(ItemStack::isEmpty))
            throw new IllegalArgumentException("One to three complete bag payloads required");
        payload = bags.getFirst().copy();
        additionalBags.clear();
        bags.stream().skip(1).forEach(item -> additionalBags.add(item.copy()));
        synchronise();
    }

    @Override
    public void detachGrabbyPayload() {
        this.payload = ItemStack.EMPTY;
        additionalBags.clear();
        setChanged();
    }

    public net.minecraft.world.phys.AABB getRenderBoundingBox(){
        if(payload.getItem() instanceof com.seggellion.britannia_mod.baking.FlourBagItem)
            return com.seggellion.britannia_mod.baking.FlourBagGeometry.stackShape(flourBags(),
                    getBlockState().getValue(com.seggellion.britannia_mod.grabbyhands.block.GrabbyPlacedItemBlock.FACING)).bounds().move(worldPosition);
        return new net.minecraft.world.phys.AABB(worldPosition);
    }

    // ------------------------------------------------------------------
    // Provenance
    // ------------------------------------------------------------------

    @Override
    public GrabbyInstanceState grabbyState() {
        return grabbyState;
    }

    @Override
    public void setGrabbyState(GrabbyInstanceState state) {
        this.grabbyState = Objects.requireNonNull(state, "state");
        setChanged();
    }

    private void synchronise() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writePayload(tag, registries);
        grabbyState.write(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        readPayload(tag, registries);
        this.grabbyState = GrabbyInstanceState.read(tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        // The client needs the stack to draw it, but not who put it there.
        writePayload(tag, registries);
        grabbyState.writeClient(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        readPayload(tag, registries);
        this.grabbyState = GrabbyInstanceState.read(tag);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void writePayload(CompoundTag tag, HolderLookup.Provider registries) {
        if (!payload.isEmpty()) {
            tag.put(TAG_PAYLOAD, payload.save(registries));
        }
        if (!additionalBags.isEmpty()) {
            var list = new ListTag();
            additionalBags.forEach(item -> list.add(item.save(registries)));
            tag.put("AdditionalFlourBags", list);
        }
    }

    private void readPayload(CompoundTag tag, HolderLookup.Provider registries) {
        this.payload = tag.contains(TAG_PAYLOAD)
                ? ItemStack.parse(registries, tag.getCompound(TAG_PAYLOAD)).orElse(ItemStack.EMPTY)
                : ItemStack.EMPTY;
        additionalBags.clear();
        var list = tag.getList("AdditionalFlourBags", Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++)
            ItemStack.parse(registries,list.getCompound(i)).filter(item -> !item.isEmpty()).ifPresent(additionalBags::add);
    }
}
