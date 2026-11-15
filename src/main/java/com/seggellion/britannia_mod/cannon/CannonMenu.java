package com.seggellion.britannia_mod.cannon;
import com.seggellion.britannia_mod.registry.MenuRegistry;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Existing machine-menu pattern: view/control only, never client-managed paid slots. */
public final class CannonMenu extends AbstractContainerMenu {
    public static final int LEFT=0,RIGHT=1,UP=2,DOWN=3;
    private final BlockPos root,target;
    private final UUID installation,viewer;
    private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    private final ContainerData data;
    public CannonMenu(int id,Inventory inventory,BlockPos root,UUID installation,BlockPos target){
        super(MenuRegistry.CANNON.get(),id);this.root=root.immutable();this.target=target.immutable();this.installation=installation;viewer=inventory.player.getUUID();dimension=inventory.player.level().dimension();
        if(inventory.player instanceof ServerPlayer p)data=new ContainerData(){
            public int getCount(){return 4;}public void set(int i,int v){}
            public int get(int i){var e=CannonStructures.get(p.serverLevel()).byId(installation);if(e==null)return 0;return switch(i){case 0->e.aim.yaw();case 1->e.aim.pitch();case 2->e.contents.stage().ordinal();case 3->e.contents.charges();default->0;};}
        };else data=new SimpleContainerData(4);addDataSlots(data);
    }
    public int yaw(){return data.get(0);}public int pitch(){return data.get(1);}public int stage(){return data.get(2);}public int charges(){return data.get(3);}
    @Override public boolean stillValid(Player p){
        if(!viewer.equals(p.getUUID())||!p.isAlive()||p.level().dimension()!=dimension||!p.canInteractWithBlock(target,0))return false;
        if(p instanceof ServerPlayer s){var e=CannonStructures.get(s.serverLevel()).byId(installation);return e!=null&&e.root.equals(root)&&CannonService.canOperate(s.serverLevel(),s,e,target);}
        return p.level().getBlockState(root).is(CannonRegistry.CANNON.get());
    }
    @Override public boolean clickMenuButton(Player p,int id){
        if(!(p instanceof ServerPlayer s)||p.containerMenu!=this||!stillValid(p))return false;
        var e=CannonStructures.get(s.serverLevel()).byId(installation);
        return switch(id){case LEFT->CannonActions.aim(s,e,target,1,0);case RIGHT->CannonActions.aim(s,e,target,-1,0);case UP->CannonActions.aim(s,e,target,0,1);case DOWN->CannonActions.aim(s,e,target,0,-1);default->false;};
    }
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
