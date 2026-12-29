package com.seggellion.britannia_mod.gametest;

import java.util.concurrent.TimeUnit;

/** GameTest servers can advance hundreds of ticks before a loopback HTTP response arrives. */
final class QuestGameTestTimeout {
    // The per-stage elapsed deadlines are authoritative. This only bounds a stuck test.
    static final int BACKSTOP_TICKS = 1_000_000;

    private QuestGameTestTimeout() {}

    static long deadline(int normalTicks) {
        return System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(normalTicks * 50L);
    }

    static boolean expired(long deadline) {
        return System.nanoTime() - deadline >= 0;
    }
}
