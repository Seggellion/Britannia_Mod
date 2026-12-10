package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.farming.FarmingClimate;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.RandomSource;

public enum PalmSpecies implements StringRepresentable {
    COCONUT("coconut", 30, 300, 900, 1560, 2100),
    DWARF_PALMETTO("dwarf_palmetto", 25, 180, 480, 900, 1320),
    ARECA("areca_palm", 25, 240, 600, 1020, 1440),
    BISMARCKIA("bismarckia_palm", 45, 360, 840, 1440, 2040),
    SPINDLE("spindle_palm", 40, 300, 720, 1260, 1800),
    NEEDLE("needle_palm", 35, 180, 480, 900, 1320),
    SAW_PALMETTO("saw_palmetto", 30, 240, 600, 1140, 1620),
    MEDITERRANEAN_FAN("mediterranean_fan_palm", 35, 240, 600, 1080, 1560),
    LADY("lady_palm", 25, 180, 540, 960, 1380),
    PAUROTIS("paurotis_palm", 30, 240, 660, 1200, 1800),
    FLORIDA_THATCH("florida_thatch_palm", 35, 240, 660, 1200, 1740),
    CHINESE_FAN("chinese_fan_palm", 35, 300, 720, 1260, 1860),
    WINDMILL("windmill_palm", 35, 240, 660, 1140, 1740),
    SABAL("sabal_palm", 45, 300, 840, 1440, 2100),
    MEXICAN_FAN("mexican_fan_palm", 30, 240, 600, 1200, 1860),
    CALIFORNIA_FAN("california_fan_palm", 40, 300, 780, 1320, 2040),
    CANARY_ISLAND_DATE("canary_island_date_palm", 45, 300, 780, 1440, 2160),
    SYLVESTER_DATE("sylvester_date_palm", 40, 300, 720, 1380, 2040),
    MEDJOOL("medjool_palm", 40, 300, 720, 1380, 2100),
    ROEBELENII("roebelenii_palm", 30, 240, 540, 960, 1440),
    PINDO("pindo_palm", 40, 300, 720, 1260, 1920),
    MONTGOMERY("montgomery_palm", 30, 240, 600, 1140, 1680),
    KING_ALEXANDER("king_alexander_palm", 30, 240, 600, 1200, 1800),
    ROYAL("royal_palm", 35, 300, 720, 1320, 1980),
    ADONIDIA("adonidia_palm", 30, 240, 540, 1020, 1500),
    SOLITAIRE("solitaire_palm", 35, 240, 600, 1080, 1620),
    FOXTAIL("foxtail_palm", 35, 240, 660, 1200, 1800),
    QUEEN("queen_palm", 35, 240, 660, 1260, 1860),
    FISHTAIL("fishtail_palm", 35, 300, 720, 1320, 1920),
    QUEEN_SAGO("queen_sago_palm", 50, 360, 900, 1620, 2280);

    public static final int PROFILE_VERSION = 1;
    private final String id;
    private final int[] seconds;

    PalmSpecies(String id, int... seconds) {
        this.id = id;
        this.seconds = seconds;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public int ticksForForm(int form) {
        return form == 0 ? 0 : seconds[form - 1] * 20;
    }

    public boolean allows(FarmingClimate climate) {
        return switch (this) {
            case COCONUT, SPINDLE -> climate == FarmingClimate.TROPICAL;
            case DWARF_PALMETTO -> climate == FarmingClimate.TEMPERATE || climate == FarmingClimate.WETLAND;
            case ARECA -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.TEMPERATE;
            case BISMARCKIA -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.ARID;
            case NEEDLE -> climate == FarmingClimate.TEMPERATE || climate == FarmingClimate.WETLAND;
            case SAW_PALMETTO, LADY -> climate == FarmingClimate.TEMPERATE || climate == FarmingClimate.TROPICAL;
            case MEDITERRANEAN_FAN -> climate == FarmingClimate.TEMPERATE || climate == FarmingClimate.ARID;
            case PAUROTIS -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.WETLAND;
            case FLORIDA_THATCH -> climate == FarmingClimate.TROPICAL;
            case CHINESE_FAN -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.TEMPERATE;
            case WINDMILL -> climate == FarmingClimate.TEMPERATE;
            case SABAL -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.TEMPERATE
                    || climate == FarmingClimate.WETLAND;
            case MEXICAN_FAN, CALIFORNIA_FAN, MEDJOOL -> climate == FarmingClimate.ARID;
            case CANARY_ISLAND_DATE, SYLVESTER_DATE -> climate == FarmingClimate.TROPICAL
                    || climate == FarmingClimate.TEMPERATE || climate == FarmingClimate.ARID;
            case ROEBELENII -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.WETLAND;
            case PINDO -> climate == FarmingClimate.TEMPERATE || climate == FarmingClimate.TROPICAL;
            case MONTGOMERY, KING_ALEXANDER, ADONIDIA, SOLITAIRE, FOXTAIL, FISHTAIL, QUEEN_SAGO ->
                    climate == FarmingClimate.TROPICAL;
            case QUEEN -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.TEMPERATE;
            case ROYAL -> climate == FarmingClimate.TROPICAL || climate == FarmingClimate.WETLAND;
        };
    }

    boolean tier1() {
        return this != COCONUT && this != DWARF_PALMETTO;
    }

    public boolean batch2() {
        return switch (this) {
            case NEEDLE, SAW_PALMETTO, MEDITERRANEAN_FAN, LADY, PAUROTIS -> true;
            default -> false;
        };
    }

    boolean batch3() {
        return switch (this) {
            case FLORIDA_THATCH, CHINESE_FAN, WINDMILL, SABAL, MEXICAN_FAN, CALIFORNIA_FAN -> true;
            default -> false;
        };
    }

    boolean batch4() {
        return switch (this) {
            case CANARY_ISLAND_DATE, SYLVESTER_DATE, MEDJOOL, ROEBELENII, PINDO -> true;
            default -> false;
        };
    }

    boolean batch5() {
        return switch (this) {
            case MONTGOMERY, KING_ALEXANDER, ROYAL, ADONIDIA, SOLITAIRE -> true;
            default -> false;
        };
    }

    boolean batch6() {
        return switch (this) {
            case FOXTAIL, QUEEN, FISHTAIL, QUEEN_SAGO -> true;
            default -> false;
        };
    }

    int profileVersion() {
        return PROFILE_VERSION;
    }

    int adultSaplings(RandomSource random) {
        return switch (this) {
            case COCONUT -> random.nextInt(5) == 0 ? 2 : 1;
            case DWARF_PALMETTO -> 1 + random.nextInt(2) + random.nextInt(2);
            case ARECA -> {
                int roll = random.nextInt(100);
                yield roll < 20 ? 1 : roll < 80 ? 2 : 3;
            }
            case BISMARCKIA -> random.nextInt(100) < 15 ? 2 : 1;
            case SPINDLE -> random.nextInt(100) < 10 ? 2 : 1;
            case NEEDLE, SAW_PALMETTO, MEDITERRANEAN_FAN -> clumpSaplings(random, 25, 85);
            case LADY, PAUROTIS -> clumpSaplings(random, 20, 80);
            case FLORIDA_THATCH, WINDMILL, SABAL, CALIFORNIA_FAN, CANARY_ISLAND_DATE, SYLVESTER_DATE,
                    ROEBELENII, ROYAL, SOLITAIRE, FOXTAIL, FISHTAIL -> random.nextInt(100) < 15 ? 2 : 1;
            case QUEEN_SAGO -> random.nextInt(100) < 5 ? 2 : 1;
            case PINDO -> random.nextInt(100) < 10 ? 2 : 1;
            case CHINESE_FAN, MEXICAN_FAN, MEDJOOL, MONTGOMERY, KING_ALEXANDER, ADONIDIA, QUEEN -> random.nextInt(100) < 20 ? 2 : 1;
        };
    }

    private static int clumpSaplings(RandomSource random, int single, int pair) {
        int roll = random.nextInt(100);
        return roll < single ? 1 : roll < pair ? 2 : 3;
    }
}
