package com.seggellion.britannia_mod.quest.v2;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Immutable shard-only identity carried by a spawned escort entity across chunk unloads. */
public record QuestV2EscortBinding(UUID runPublicId, UUID objectivePublicId, UUID activationPublicId,
                                   UUID bindingUuid, UUID entityUuid, UUID ownerPlayerUuid,
                                   UUID giverPublicId, String destinationKey,
                                   QuestV2Models.DestinationBinding destinationBinding) {
    public static final String NBT_KEY = "QuestV2EscortBinding";

    public QuestV2EscortBinding {
        Objects.requireNonNull(runPublicId, "runPublicId");
        Objects.requireNonNull(objectivePublicId, "objectivePublicId");
        Objects.requireNonNull(activationPublicId, "activationPublicId");
        Objects.requireNonNull(bindingUuid, "bindingUuid");
        Objects.requireNonNull(entityUuid, "entityUuid");
        Objects.requireNonNull(ownerPlayerUuid, "ownerPlayerUuid");
        Objects.requireNonNull(giverPublicId, "giverPublicId");
        Objects.requireNonNull(destinationBinding, "destinationBinding");
        if (destinationKey == null || destinationKey.isBlank()
                || destinationKey.getBytes(StandardCharsets.UTF_8).length > QuestV2Models.MAX_FREE_TEXT_BYTES) {
            throw new IllegalArgumentException("destinationKey");
        }
    }

    public CompoundTag toNbt() {
        CompoundTag root = new CompoundTag();
        root.putUUID("RunPublicId", runPublicId);
        root.putUUID("ObjectivePublicId", objectivePublicId);
        root.putUUID("ActivationPublicId", activationPublicId);
        root.putUUID("BindingUuid", bindingUuid);
        root.putUUID("EntityUuid", entityUuid);
        root.putUUID("OwnerPlayerUuid", ownerPlayerUuid);
        root.putUUID("GiverPublicId", giverPublicId);
        root.putString("DestinationKey", destinationKey);
        CompoundTag destination = new CompoundTag();
        destination.putString("DimensionKey", destinationBinding.dimensionKey());
        destination.putDouble("PlayerRadius", destinationBinding.playerRadius());
        destination.putDouble("EscortRadius", destinationBinding.escortRadius());
        ListTag blocks = new ListTag();
        for (QuestV2Models.DestinationBlock block : destinationBinding.blockPositions()) {
            CompoundTag value = new CompoundTag();
            value.putInt("X", block.x());
            value.putInt("Y", block.y());
            value.putInt("Z", block.z());
            blocks.add(value);
        }
        destination.put("Blocks", blocks);
        root.put("Destination", destination);
        return root;
    }

    public static QuestV2EscortBinding fromNbt(CompoundTag root) {
        if (root == null || !root.hasUUID("RunPublicId") || !root.hasUUID("ObjectivePublicId")
                || !root.hasUUID("ActivationPublicId") || !root.hasUUID("BindingUuid")
                || !root.hasUUID("EntityUuid") || !root.hasUUID("OwnerPlayerUuid")
                || !root.hasUUID("GiverPublicId") || !root.contains("Destination", Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("escort binding identity");
        }
        CompoundTag destination = root.getCompound("Destination");
        ListTag blocks = destination.getList("Blocks", Tag.TAG_COMPOUND);
        List<QuestV2Models.DestinationBlock> positions = new ArrayList<>();
        for (int index = 0; index < blocks.size(); index++) {
            CompoundTag block = blocks.getCompound(index);
            positions.add(new QuestV2Models.DestinationBlock(block.getInt("X"), block.getInt("Y"),
                    block.getInt("Z")));
        }
        return new QuestV2EscortBinding(root.getUUID("RunPublicId"), root.getUUID("ObjectivePublicId"),
                root.getUUID("ActivationPublicId"), root.getUUID("BindingUuid"), root.getUUID("EntityUuid"),
                root.getUUID("OwnerPlayerUuid"), root.getUUID("GiverPublicId"),
                root.getString("DestinationKey"), new QuestV2Models.DestinationBinding(
                destination.getString("DimensionKey"), positions, destination.getDouble("PlayerRadius"),
                destination.getDouble("EscortRadius")));
    }
}
