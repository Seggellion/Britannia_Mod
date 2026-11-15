package com.seggellion.britannia_mod.cannon.client;
import com.seggellion.britannia_mod.cannon.CannonMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Reuses the mill's oak/brass machine presentation and native inventory-button protocol. */
public final class CannonScreen extends AbstractContainerScreen<CannonMenu> {
    private static final ResourceLocation OAK=ResourceLocation.withDefaultNamespace("textures/block/oak_planks.png");
    private Button left,right,up,down;
    public CannonScreen(CannonMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=270;imageHeight=220;}
    private Button button(int x,int y,int width,String key,int id){return addRenderableWidget(Button.builder(Component.translatable("cannon.britannia_mod."+key),b->{if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}).bounds(leftPos+x,topPos+y,width,20).build());}
    @Override protected void init(){super.init();left=button(16,108,115,"left",CannonMenu.LEFT);right=button(139,108,115,"right",CannonMenu.RIGHT);up=button(16,133,115,"up",CannonMenu.UP);down=button(139,133,115,"down",CannonMenu.DOWN);}
    @Override protected void containerTick(){super.containerTick();left.active=menu.yaw()<8;right.active=menu.yaw()>-8;up.active=menu.pitch()<30;down.active=menu.pitch()>0;}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        int x=leftPos,y=topPos;g.fill(x-3,y-3,x+imageWidth+3,y+imageHeight+3,0xff281c11);
        for(int row=0;row<imageHeight;row+=16)for(int col=0;col<imageWidth;col+=16)g.blit(OAK,x+col,y+row,0,0,Math.min(16,imageWidth-col),Math.min(16,imageHeight-row),16,16);
        g.fill(x+6,y+6,x+imageWidth-6,y+imageHeight-6,0xdc332315);g.fill(x+13,y+34,x+imageWidth-13,y+35,0xffb39356);
    }
    private void line(GuiGraphics g,int y,String key,Object...args){g.drawString(font,Component.translatable("cannon.britannia_mod."+key,args),16,y,0xffedd8ad,false);}
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawCenteredString(font,title,imageWidth/2,16,0xfff2dfb4);line(g,44,"aim_value",menu.yaw(),menu.pitch());
        line(g,61,"status_value",Component.translatable("cannon.britannia_mod.stage_name_"+Math.max(0,Math.min(3,menu.stage()))));line(g,78,"charges_value",menu.charges());
        line(g,168,menu.stage()==3?"menu_fire_hint":"menu_hint");line(g,184,"menu_unload_hint");line(g,200,"menu_limits");
    }
}
