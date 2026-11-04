package com.seggellion.britannia_mod.mill;

import com.seggellion.britannia_mod.baking.Grain;
import com.seggellion.britannia_mod.registry.MenuRegistry;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** View/control only: paid stacks never become client-managed menu slots. */
public final class MillMenu extends AbstractContainerMenu {
    public static final int FINE=0,COARSE=1,RETURN_INPUT=2;
    private final BlockPos root,anchor;private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;private final UUID installation,viewer;
    private final ContainerData data;
    public MillMenu(int id,Inventory inventory,BlockPos root,UUID installation,BlockPos anchor){
        super(MenuRegistry.GRAIN_MILL.get(),id);this.root=root.immutable();this.anchor=anchor.immutable();dimension=inventory.player.level().dimension();this.installation=installation;viewer=inventory.player.getUUID();
        if(inventory.player instanceof ServerPlayer p)data=new ContainerData(){
            public int getCount(){return 6;}public void set(int i,int v){}
            public int get(int i){
                var e=MillStructures.get(p.serverLevel()).byId(installation);if(e==null)return 0;
                return switch(i){
                    case 0->e.contents.mode().ordinal();case 1->e.contents.storedCount();
                    case 2->e.contents.busy()||MillHoldSessions.operating(p.serverLevel(),installation)?1:0;
                    case 3->!e.contents.output().isEmpty()?1:0;
                    case 4->e.contents.job().map(MillContents.Job::elapsed).orElse(0);
                    case 5->{var stacks=e.contents.input();String kind=!stacks.isEmpty()?MillContents.kind(stacks.getFirst()).orElse(""):e.contents.job().map(j->MillContents.kind(j.escrow().getFirst()).orElse("")).orElse("");yield kind.equals("malted_barley")?7:Grain.byId(kind).map(g->g.ordinal()+1).orElse(0);}
                    default->0;
                };
            }
        };else data=new SimpleContainerData(6);
        addDataSlots(data);
    }
    public MillMode mode(){return data.get(0)==1?MillMode.COARSE:MillMode.FINE;}
    public int count(){return data.get(1);}public boolean busy(){return data.get(2)!=0;}
    public boolean pending(){return data.get(3)!=0;}public int progress(){return data.get(4);}
    public Component grain(){int n=data.get(5);return Component.translatable(n==0?"mill.britannia_mod.empty":n==7?"item.britannia_mod.malted_barley":"grain.britannia_mod."+Grain.values()[Math.max(0,Math.min(5,n-1))].id());}
    @Override public boolean stillValid(Player player){
        if(!viewer.equals(player.getUUID())||!player.isAlive()||dimension!=player.level().dimension()||!player.canInteractWithBlock(anchor,0))return false;
        if(player instanceof ServerPlayer p){var e=MillStructures.get(p.serverLevel()).byId(installation);return e!=null&&e.root.equals(root)&&MillService.canOperate(p.serverLevel(),p,e,anchor);}
        return player.level().getBlockState(root).getBlock() instanceof MillBlock;
    }
    @Override public boolean clickMenuButton(Player player,int id){
        if(!(player instanceof ServerPlayer p)||!stillValid(player)||p.containerMenu!=this)return false;
        var e=MillStructures.get(p.serverLevel()).byId(installation);
        if(id==FINE||id==COARSE)return MillService.selectMode(p,e,id==FINE?MillMode.FINE:MillMode.COARSE,anchor);
        return id==RETURN_INPUT&&MillService.returnInput(p,e,anchor);
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}
