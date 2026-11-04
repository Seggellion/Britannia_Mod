package com.seggellion.britannia_mod.mill;

import com.seggellion.britannia_mod.baking.Grain;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Installation-owned stacks; callers only receive copies, including saved escrow. */
public final class MillContents {
    public static final int CAPACITY=40;
    private final List<ItemStack> input=new ArrayList<>();
    private ItemStack output=ItemStack.EMPTY;
    private MillMode mode=MillMode.FINE;
    private Job job;

    public record Job(ResourceLocation recipe,MillMode mode,List<ItemStack> escrow,ItemStack result,
                      int duration,int elapsed,long epoch) {
        public Job {
            if(recipe==null || mode==null || result==null || result.isEmpty() || result.getCount()!=1
                    || duration!=100 || elapsed<0 || elapsed>duration || epoch<1) throw new IllegalArgumentException("Mill job fields");
            escrow=copies(escrow); result=result.copy();
            if(escrow.isEmpty() || escrow.stream().anyMatch(s->s.isEmpty() || s.getCount()>s.getMaxStackSize())
                    || escrow.stream().mapToInt(ItemStack::getCount).sum()!=10) throw new IllegalArgumentException("Mill job needs ten paid inputs");
            String identity=kind(escrow.getFirst()).orElseThrow();
            if(escrow.stream().anyMatch(s->!kind(s).orElse("").equals(identity))) throw new IllegalArgumentException("Mixed mill escrow");
        }
        @Override public List<ItemStack> escrow() { return copies(escrow); }
        @Override public ItemStack result() { return result.copy(); }
    }

    public MillMode mode() { return mode; }
    public boolean busy() { return job!=null; }
    public Optional<Job> job() { return Optional.ofNullable(job); }
    public List<ItemStack> input() { return copies(input); }
    public ItemStack output() { return output.copy(); }
    public int storedCount() { return input.stream().mapToInt(ItemStack::getCount).sum()+(job==null?0:10); }
    public int fillStage() { int n=storedCount(); return n==0?0:(n+9)/10; }
    public boolean empty() { return input.isEmpty() && output.isEmpty() && job==null; }

    public boolean toggle() {
        if(busy()) return false;
        mode=mode.toggle(); return true;
    }
    public boolean selectMode(MillMode selected) {
        if(busy() || selected==null) return false;
        mode=selected;return true;
    }

    /** Prepend exact paid components and restore the original order; partial work earns nothing. */
    public boolean cancelAttempt() {
        if(job==null) return false;
        var restored=new ArrayList<ItemStack>(job.escrow());restored.addAll(input());
        input.clear();job=null;
        for(var stack:restored) {
            if(!input.isEmpty() && ItemStack.isSameItemSameComponents(input.getLast(),stack)
                    && input.getLast().getCount()+stack.getCount()<=stack.getMaxStackSize()) input.getLast().grow(stack.getCount());
            else input.add(stack.copy());
        }
        return true;
    }
    /** A failed spawn returns ownership only after the service has claimed the one completed output. */
    boolean restoreOutput(ItemStack stack) {
        if(busy() || !output.isEmpty() || stack.isEmpty() || stack.getCount()!=1) return false;
        output=stack.copy();return true;
    }

    /** Does not mutate the payment stack. The server service owns its live revalidation/payment. */
    public int insert(ItemStack held) {
        var identity=kind(held);
        if(busy() || identity.isEmpty() || held.getCount()>held.getMaxStackSize()
                || !input.isEmpty() && !kind(input.getFirst()).equals(identity)) return 0;
        int amount=Math.min(held.getCount(),CAPACITY-storedCount());
        if(amount<=0) return 0;
        var addition=held.copyWithCount(amount);
        if(!input.isEmpty() && ItemStack.isSameItemSameComponents(input.getLast(),addition)
                && input.getLast().getCount()+amount<=input.getLast().getMaxStackSize()) input.getLast().grow(amount);
        else input.add(addition);
        return amount;
    }

    public ItemStack firstInput() { return busy() || input.isEmpty()?ItemStack.EMPTY:input.getFirst().copy(); }
    public boolean claimFirstInput(ItemStack expected) {
        if(busy() || input.isEmpty() || !ItemStack.matches(input.getFirst(),expected)) return false;
        input.removeFirst(); return true;
    }
    public boolean claimOutput(ItemStack expected) {
        if(busy() || output.isEmpty() || !ItemStack.matches(output,expected)) return false;
        output=ItemStack.EMPTY; return true;
    }

    public List<ItemStack> previewBatch() {
        if(busy() || storedCount()<10) return List.of();
        var paid=new ArrayList<ItemStack>();int remaining=10;
        for(var source:input) {
            int n=Math.min(remaining,source.getCount());paid.add(source.copyWithCount(n));remaining-=n;
            if(remaining==0) break;
        }
        return List.copyOf(paid);
    }
    /** Domain validation belongs to the recipe/service; this boundary owns only exact payment/state. */
    public boolean begin(ResourceLocation recipe,MillMode expectedMode,List<ItemStack> expectedBatch,ItemStack result,long epoch) {
        if(busy() || !output.isEmpty() || mode!=expectedMode) return false;
        var paid=previewBatch();
        if(paid.isEmpty() || paid.size()!=expectedBatch.size()) return false;
        for(int i=0;i<paid.size();i++) if(!ItemStack.matches(paid.get(i),expectedBatch.get(i))) return false;
        final Job prepared;
        try {prepared=new Job(recipe,mode,paid,result,100,0,epoch);} catch(RuntimeException invalid) {return false;}
        var remainder=new ArrayList<ItemStack>();int left=10;
        for(var source:input) {
            int n=Math.min(left,source.getCount());left-=n;
            if(source.getCount()>n) remainder.add(source.copyWithCount(source.getCount()-n));
        }
        input.clear();input.addAll(remainder);job=prepared;return true;
    }
    public enum WorkStep { IDLE, RUNNING, COMPLETED }
    /** One call per eligible server tick, enforced by the installation service. */
    public WorkStep advanceEligibleTick() {
        if(job==null) return WorkStep.IDLE;
        if(job.elapsed+1>=job.duration) {output=job.result();job=null;return WorkStep.COMPLETED;}
        job=new Job(job.recipe,job.mode,job.escrow,job.result,job.duration,job.elapsed+1,job.epoch);
        return WorkStep.RUNNING;
    }

    public static Optional<String> kind(ItemStack stack) {
        if(stack.isEmpty()) return Optional.empty();
        if(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("britannia_mod:malted_barley")) return Optional.of("malted_barley");
        return Grain.fromSheaf(stack).map(Grain::id);
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        var tag=new CompoundTag();tag.putInt("Schema",1);tag.putString("Mode",mode.name());
        tag.put("Input",saveStacks(input,registries));
        if(!output.isEmpty()) tag.put("Output",output.save(registries));
        if(job!=null) {
            var saved=new CompoundTag();saved.putString("Recipe",job.recipe.toString());saved.putString("Mode",job.mode.name());
            saved.put("Escrow",saveStacks(job.escrow,registries));saved.put("Result",job.result.save(registries));
            saved.putInt("Duration",job.duration);saved.putInt("Elapsed",job.elapsed);saved.putLong("Epoch",job.epoch);tag.put("Job",saved);
        }
        return tag;
    }

    /** Throws to the journal's quarantine boundary; no empty/full fallback can mint a payout. */
    public static MillContents load(CompoundTag tag,HolderLookup.Provider registries) {
        if(!tag.contains("Schema",Tag.TAG_INT) || tag.getInt("Schema")!=1 || !tag.contains("Mode",Tag.TAG_STRING)) throw new IllegalArgumentException("Mill contents schema");
        var contents=new MillContents();contents.mode=MillMode.valueOf(tag.getString("Mode"));
        contents.input.addAll(loadStacks(tag,"Input",registries,CAPACITY));
        if(tag.contains("Output")) contents.output=readStack(tag,"Output",registries);
        if(tag.contains("Job")) {
            if(!tag.contains("Job",Tag.TAG_COMPOUND)) throw new IllegalArgumentException("Job type");
            var saved=tag.getCompound("Job");
            if(!saved.contains("Recipe",Tag.TAG_STRING) || !saved.contains("Mode",Tag.TAG_STRING)
                    || !saved.contains("Duration",Tag.TAG_INT) || !saved.contains("Elapsed",Tag.TAG_INT)
                    || !saved.contains("Epoch",Tag.TAG_LONG)) throw new IllegalArgumentException("Job fields");
            contents.job=new Job(ResourceLocation.parse(saved.getString("Recipe")),MillMode.valueOf(saved.getString("Mode")),
                    loadStacks(saved,"Escrow",registries,10),readStack(saved,"Result",registries),
                    saved.getInt("Duration"),saved.getInt("Elapsed"),saved.getLong("Epoch"));
            if(contents.job.mode!=contents.mode || !contents.output.isEmpty()) throw new IllegalArgumentException("Busy mill mode/output");
        }
        if(contents.storedCount()>CAPACITY || !contents.output.isEmpty() && contents.output.getCount()!=1) throw new IllegalArgumentException("Mill capacity/output");
        String identity=contents.input.isEmpty()?null:kind(contents.input.getFirst()).orElseThrow();
        for(var stack:contents.input) if(!kind(stack).orElseThrow().equals(identity)) throw new IllegalArgumentException("Mixed input");
        if(contents.job!=null && identity!=null && !kind(contents.job.escrow.getFirst()).orElseThrow().equals(identity)) throw new IllegalArgumentException("Escrow identity");
        return contents;
    }

    static ListTag saveStacks(List<ItemStack> stacks,HolderLookup.Provider registries) {
        var tag=new ListTag();stacks.forEach(s->tag.add(s.save(registries)));return tag;
    }
    static List<ItemStack> loadStacks(CompoundTag parent,String key,HolderLookup.Provider registries,int maximum) {
        if(!(parent.get(key) instanceof ListTag list) || !list.isEmpty() && list.getElementType()!=Tag.TAG_COMPOUND || list.size()>maximum) throw new IllegalArgumentException("Stack list "+key);
        var stacks=new ArrayList<ItemStack>();int count=0;
        for(int i=0;i<list.size();i++) {
            var stack=ItemStack.parse(registries,list.getCompound(i)).orElseThrow();
            if(stack.isEmpty() || stack.getCount()<1 || stack.getCount()>stack.getMaxStackSize()) throw new IllegalArgumentException("Stack quantity");
            stacks.add(stack);count+=stack.getCount();
        }
        if(count>maximum) throw new IllegalArgumentException("Stack list quantity");
        return stacks;
    }
    static ItemStack readStack(CompoundTag parent,String key,HolderLookup.Provider registries) {
        if(!parent.contains(key,Tag.TAG_COMPOUND)) throw new IllegalArgumentException("Stack type");
        var stack=ItemStack.parse(registries,parent.getCompound(key)).orElseThrow();
        if(stack.isEmpty() || stack.getCount()!=1) throw new IllegalArgumentException("Output quantity");
        return stack;
    }
    private static List<ItemStack> copies(List<ItemStack> stacks) {
        return stacks.stream().map(ItemStack::copy).toList();
    }
}
