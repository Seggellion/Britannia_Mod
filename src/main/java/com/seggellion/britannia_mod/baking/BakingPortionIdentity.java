package com.seggellion.britannia_mod.baking;

/** Identifies an individually paid portion, including one that owns a preparation bowl. */
public interface BakingPortionIdentity {
    BakingState.Kind kind();
}
