package com.seggellion.britannia_mod.mill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.seggellion.britannia_mod.baking.BakingState;
import com.seggellion.britannia_mod.baking.Grain;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.Locale;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** Data-driven identities with the owner's fixed ten-unit / one-bag / hundred-tick contract. */
public record MillingRecipe(String input,MillMode mode,int count,int duration,ItemStack result) implements Recipe<MillRecipeInput> {
    private static final Codec<MillMode> MODE=Codec.STRING.comapFlatMap(value->{
        for(var m:MillMode.values()) if(m.name().equalsIgnoreCase(value)) return DataResult.success(m);
        return DataResult.error(()->"Unknown milling mode: "+value);
    },value->value.name().toLowerCase(Locale.ROOT));
    private static final MapCodec<MillingRecipe> CODEC=RecordCodecBuilder.mapCodec(instance->instance.group(
            Codec.STRING.fieldOf("input").forGetter(MillingRecipe::input),MODE.fieldOf("mode").forGetter(MillingRecipe::mode),
            Codec.INT.fieldOf("count").forGetter(MillingRecipe::count),Codec.INT.fieldOf("duration").forGetter(MillingRecipe::duration),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MillingRecipe::result)).apply(instance,MillingRecipe::new));
    private static final StreamCodec<RegistryFriendlyByteBuf,MillingRecipe> STREAM_CODEC=StreamCodec.of(
            (buffer,recipe)->{buffer.writeUtf(recipe.input,32);buffer.writeEnum(recipe.mode);buffer.writeVarInt(recipe.count);
                buffer.writeVarInt(recipe.duration);ItemStack.STREAM_CODEC.encode(buffer,recipe.result);},
            buffer->new MillingRecipe(buffer.readUtf(32),buffer.readEnum(MillMode.class),buffer.readVarInt(),buffer.readVarInt(),ItemStack.STREAM_CODEC.decode(buffer)));

    public MillingRecipe {
        if(input==null || mode==null || count!=10 || duration!=100 || result==null || result.getCount()!=1)
            throw new IllegalArgumentException("Milling requires ten inputs, one bag and 100 ticks");
        var expected=canonical(input,mode);
        if(!ItemStack.matches(expected,result)) throw new IllegalArgumentException("Milling result must be the canonical approved full bag");
        result=result.copy();
    }
    @Override public ItemStack result() {return result.copy();}
    private static Item expectedItem(String kind,MillMode mode) {
        if(kind.equals("malted_barley")) {
            if(mode!=MillMode.COARSE) throw new IllegalArgumentException("Malt can only make coarse grist");
            return ItemRegistry.GRIST_BAG.get();
        }
        var grain=Grain.byId(kind).orElseThrow(()->new IllegalArgumentException("Excluded milling ingredient: "+kind));
        return mode==MillMode.FINE?ItemRegistry.flourFor(grain):ItemRegistry.CRACKED_GRAIN_BAGS.get(grain).get();
    }
    private static ItemStack canonical(String input,MillMode mode) {return new ItemStack(expectedItem(input,mode));}
    @Override public boolean matches(MillRecipeInput input,Level level) {
        return input.mode()==mode && input.count()>=count && input.count()<=MillContents.CAPACITY && input.allOf(this.input);
    }
    @Override public ItemStack assemble(MillRecipeInput paid,HolderLookup.Provider registries) {
        if(paid.count()!=10 || !matches(paid,null)) return ItemStack.EMPTY;
        var output=result.copy();MillingProvenance.apply(paid.stacks(),output,registries);return output;
    }
    /** Reload-independent validation of the captured, already paid interpretation. */
    public static boolean validSnapshot(MillContents.Job job) {
        try {
            String kind=MillContents.kind(job.escrow().getFirst()).orElseThrow();
            var expected=canonical(kind,job.mode());var actual=job.result();
            if(actual.getCount()!=1 || !actual.is(expected.getItem()) || job.duration()!=100
                    || job.escrow().stream().anyMatch(s->!MillContents.kind(s).orElse("").equals(kind))) return false;
            if(job.mode()==MillMode.FINE) {
                var state=BakingState.read(actual);
                if(state.isEmpty() || state.get().kind()!=BakingState.Kind.BAG || state.get().portions()!=20 || state.get().opened()
                        || state.get().grain()!=Grain.byId(kind).orElseThrow()) return false;
            } else if(actual.getOrDefault(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag().contains(BakingState.KEY)) return false;
            var normalized=actual.copy();
            if(expected.has(DataComponents.CUSTOM_DATA)) normalized.set(DataComponents.CUSTOM_DATA,expected.get(DataComponents.CUSTOM_DATA));
            else normalized.remove(DataComponents.CUSTOM_DATA);
            return ItemStack.matches(normalized,expected);
        } catch(RuntimeException invalid) {return false;}
    }
    @Override public boolean canCraftInDimensions(int width,int height) {return false;}
    @Override public boolean isSpecial() {return true;}
    @Override public boolean isIncomplete() {return false;}
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) {return result.copy();}
    @Override public RecipeSerializer<?> getSerializer() {return MillRecipes.SERIALIZER.get();}
    @Override public RecipeType<?> getType() {return MillRecipes.TYPE.get();}

    public static final class Serializer implements RecipeSerializer<MillingRecipe> {
        @Override public MapCodec<MillingRecipe> codec() {return CODEC;}
        @Override public StreamCodec<RegistryFriendlyByteBuf,MillingRecipe> streamCodec() {return STREAM_CODEC;}
    }
}
