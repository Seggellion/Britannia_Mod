package com.seggellion.britannia_mod.mill;

public enum MillMode {
    FINE, COARSE;
    public MillMode toggle() { return this==FINE ? COARSE : FINE; }
}
