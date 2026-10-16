package com.seggellion.britannia_mod.quest.v2;

/** Explicit opt-in; absent or any value other than true leaves the v2 consumer disabled. */
public final class QuestV2Feature {
    public static final String ENVIRONMENT = "ULTIMACRAFT_QUEST_V2_ENABLED";
    private QuestV2Feature() {}
    public static boolean enabled() { return "true".equalsIgnoreCase(System.getenv(ENVIRONMENT)); }
}
