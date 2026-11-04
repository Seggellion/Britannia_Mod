package com.seggellion.britannia_mod.baking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** Recipe selection changes no already paid exposure. Default schedule is the owner's fixed contract. */
public record OvenCookingRecipe(String kind,int duration) implements Recipe<OvenRecipeInput> {
    private static final MapCodec<OvenCookingRecipe> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
            Codec.STRING.fieldOf("kind").forGetter(OvenCookingRecipe::kind),Codec.INT.fieldOf("duration").forGetter(OvenCookingRecipe::duration)).apply(i,OvenCookingRecipe::new));
    private static final StreamCodec<RegistryFriendlyByteBuf,OvenCookingRecipe> STREAM=StreamCodec.of(
            (b,r)->{b.writeUtf(r.kind,16);b.writeVarInt(r.duration);},b->new OvenCookingRecipe(b.readUtf(16),b.readVarInt()));
    public OvenCookingRecipe {
        if(!kind.equals("bread") && !kind.equals("barley") || duration!=(kind.equals("bread")?4200:1200))
            throw new IllegalArgumentException("Unknown oven interpretation/timing");
    }
    @Override public boolean matches(OvenRecipeInput input,Level level) {
        var state=BakingState.read(input.stack());if(state.isEmpty()) return false;var s=state.get();
        return kind.equals("bread")?(s.kind()==BakingState.Kind.LOAF || s.kind()==BakingState.Kind.DOUGH && s.ready(input.overworldTime()))
                :s.kind()==BakingState.Kind.BARLEY_BOWL && s.ready(input.overworldTime());
    }
    @Override public ItemStack assemble(OvenRecipeInput input,HolderLookup.Provider registries) {
        if(!matches(input,null)) return ItemStack.EMPTY;
        var source=input.stack();var s=BakingState.read(source).orElseThrow();
        if(s.kind()!=BakingState.Kind.DOUGH) return source;
        var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());BakingHandRecipes.copyProvenance(source,loaf);
        new BakingState(BakingState.Kind.LOAF,s.grain(),1,0,0).write(loaf);return loaf;
    }
    @Override public boolean canCraftInDimensions(int width,int height) {return false;}
    @Override public boolean isSpecial() {return true;}
    @Override public boolean isIncomplete() {return false;}
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) {return new ItemStack(kind.equals("bread")?ItemRegistry.STAGED_LOAF.get():ItemRegistry.MALTED_BARLEY.get());}
    @Override public RecipeSerializer<?> getSerializer() {return BakingRegistry.RECIPE_SERIALIZER.get();}
    @Override public RecipeType<?> getType() {return BakingRegistry.RECIPE_TYPE.get();}
    public static final class Serializer implements RecipeSerializer<OvenCookingRecipe> {
        @Override public MapCodec<OvenCookingRecipe> codec() {return CODEC;}
        @Override public StreamCodec<RegistryFriendlyByteBuf,OvenCookingRecipe> streamCodec() {return STREAM;}
    }
}
