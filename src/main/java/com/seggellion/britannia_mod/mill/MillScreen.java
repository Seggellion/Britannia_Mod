package com.seggellion.britannia_mod.mill;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Oak boards, dark joinery and brass fittings; no texture generated outside the resource pack. */
public final class MillScreen extends AbstractContainerScreen<MillMenu> {
    private static final ResourceLocation OAK=ResourceLocation.withDefaultNamespace("textures/block/oak_planks.png");
    private Button fine,coarse,returns;
    public MillScreen(MillMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=250;imageHeight=206;}
    private Button button(int x,int y,int width,String key,int id){
        return addRenderableWidget(new Button(leftPos+x,topPos+y,width,22,Component.translatable(key),b->{if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);},narration->narration.get()){
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial){
                int edge=active?(isHoveredOrFocused()?0xffd0ac61:0xffa28046):0xff55442f;
                g.fill(getX(),getY(),getX()+getWidth(),getY()+getHeight(),0xff302315);
                g.fill(getX()+1,getY()+1,getX()+getWidth()-1,getY()+getHeight()-1,edge);
                g.fill(getX()+3,getY()+3,getX()+getWidth()-3,getY()+getHeight()-3,active?0xff62462a:0xff453727);
                g.drawCenteredString(font,getMessage(),getX()+getWidth()/2,getY()+7,active?0xfff2dfb4:0xffa29278);
            }
        });
    }
    @Override protected void init(){super.init();fine=button(18,112,103,"mill.britannia_mod.mode.fine",MillMenu.FINE);coarse=button(129,112,103,"mill.britannia_mod.mode.coarse",MillMenu.COARSE);returns=button(18,139,214,"mill.britannia_mod.return_input",MillMenu.RETURN_INPUT);}
    @Override protected void containerTick(){super.containerTick();fine.active=!menu.busy()&&menu.mode()!=MillMode.FINE;coarse.active=!menu.busy()&&menu.mode()!=MillMode.COARSE;returns.active=!menu.busy()&&menu.count()>0;}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        int x=leftPos,y=topPos;g.fill(x-3,y-3,x+imageWidth+3,y+imageHeight+3,0xff281c11);
        for(int row=0;row<imageHeight;row+=16)for(int col=0;col<imageWidth;col+=16)g.blit(OAK,x+col,y+row,0,0,Math.min(16,imageWidth-col),Math.min(16,imageHeight-row),16,16);
        g.fill(x+6,y+6,x+imageWidth-6,y+imageHeight-6,0xdc332315);
        g.fill(x+13,y+35,x+imageWidth-13,y+36,0xffb39356);
        for(int bx:new int[]{x+3,x+imageWidth-7})for(int by:new int[]{y+3,y+imageHeight-7}){g.fill(bx,by,bx+4,by+4,0xffba9955);g.fill(bx+1,by+1,bx+3,by+3,0xffead095);}
        g.fill(x+18,y+94,x+232,y+102,0xff20190f);g.fill(x+19,y+95,x+19+Math.min(212,menu.count()*212/40),y+101,0xffc3a369);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawCenteredString(font,title,imageWidth/2,16,0xfff2dfb4);
        g.drawString(font,Component.translatable("mill.britannia_mod.screen_mode",Component.translatable("mill.britannia_mod.mode."+menu.mode().name().toLowerCase(java.util.Locale.ROOT))),18,44,0xffedd8ad,false);
        g.drawString(font,Component.translatable("mill.britannia_mod.screen_grain",menu.grain(),menu.count()),18,60,0xffedd8ad,false);
        g.drawString(font,Component.translatable(menu.pending()?"mill.britannia_mod.pending":menu.busy()?"mill.britannia_mod.active":"mill.britannia_mod.ready"),18,77,0xffd9bc84,false);
        g.drawCenteredString(font,Component.translatable("mill.britannia_mod.screen_hint"),imageWidth/2,171,0xffedd8ad);
        g.drawCenteredString(font,Component.translatable("mill.britannia_mod.screen_hold_hint"),imageWidth/2,185,0xffd9bc84);
    }
}
