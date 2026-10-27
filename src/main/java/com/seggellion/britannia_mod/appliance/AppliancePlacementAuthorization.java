package com.seggellion.britannia_mod.appliance;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Exact, short-lived bridge to house geography for our one aggregate placement event. */
public final class AppliancePlacementAuthorization {
    private record Context(ServerLevel level, ServerPlayer actor, ApplianceStructures.Installation entry,
                           Set<BlockPos> changed) {}
    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();
    private AppliancePlacementAuthorization() {}

    static boolean around(ServerLevel level, ServerPlayer actor, ApplianceStructures.Installation entry,
                          BooleanSupplier postEvent) {
        if (CURRENT.get() != null) throw new IllegalStateException("Nested appliance placement event");
        CURRENT.set(new Context(level, actor, entry, Set.copyOf(entry.cells.keySet())));
        try { return postEvent.getAsBoolean(); } finally { CURRENT.remove(); }
    }

    public static boolean permits(BlockEvent.EntityPlaceEvent event, ServerPlayer actor) {
        Context c = CURRENT.get();
        if (c == null || c.actor != actor || event.getEntity() != actor || c.level != event.getLevel()
                || actor.serverLevel() != c.level || !c.changed.contains(event.getPos())
                || !(event instanceof BlockEvent.EntityMultiPlaceEvent multi)) return false;
        if (multi.getReplacedBlockSnapshots().size() != c.changed.size()
                || multi.getReplacedBlockSnapshots().stream().anyMatch(s -> s.getLevel() != c.level)) return false;
        Set<BlockPos> actual = new HashSet<>();
        multi.getReplacedBlockSnapshots().forEach(s -> actual.add(s.getPos()));
        return actual.equals(c.changed) && c.entry.status == ApplianceStructures.Status.PREPARING
                && ApplianceStructures.get(c.level).byId(c.entry.id) == c.entry
                && ApplianceService.authorizedEnvelope(c.level, actor, c.entry)
                && ApplianceService.matchesAll(c.level, c.entry);
    }
}
