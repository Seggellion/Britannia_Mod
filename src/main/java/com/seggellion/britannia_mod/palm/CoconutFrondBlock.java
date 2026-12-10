package com.seggellion.britannia_mod.palm;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CoconutFrondBlock extends PalmVisualBlock {
    enum Section implements StringRepresentable {
        LEGACY, CROWN, YOUNG, SHORT, INNER, OUTER, EXTENDED, TIP;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);

    public enum CrownArt implements StringRepresentable {
        CLASSIC, COVERAGE, LAYERED, REFINED;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<CrownArt> ART = EnumProperty.create("art", CrownArt.class);
    public static final IntegerProperty HABIT = IntegerProperty.create("habit", 0, 2);

    CoconutFrondBlock(VoxelShape shape, Properties properties) {
        super("Coconut Palm Frond", shape, false, properties);
        registerDefaultState(defaultBlockState().setValue(SECTION, Section.LEGACY).setValue(ART, CrownArt.CLASSIC).setValue(HABIT, 0));
    }

    BlockState section(Direction facing, int form, Section section) {
        return form(facing, form).setValue(SECTION, section).setValue(ART, CrownArt.REFINED);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SECTION, ART, HABIT);
    }
}
