package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

final class TowelScreen extends AbstractContainerScreen<TowelMenu> {
    private static final ResourceLocation PANEL=ResourceLocation.withDefaultNamespace("textures/gui/container/dispenser.png");
    private static final int[] WEAVE={0xffb94169,0xffdd753e,0xffe7bd49,0xff66985a,0xff479eae,0xff55539a,0xff9453a5};

    TowelScreen(TowelMenu menu,Inventory inv,Component title) {
        super(menu,inv,title);
    }

    @Override protected void init() {
        super.init();
        titleLabelX=(imageWidth-font.width(title))/2;
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int l=leftPos,t=topPos;
        g.blit(PANEL,l,t,0,0,imageWidth,imageHeight);
        g.fill(l+60,t+15,l+116,t+71,0xffc6c6c6);
        for (int i=0;i<WEAVE.length;i++) {
            int yy=t+30+2*i;
            int fringe=(i%2)*3;
            g.fill(l+29+fringe,yy,l+78,yy+2,WEAVE[i]);
            g.fill(l+98,yy,l+147-fringe,yy+2,WEAVE[i]);
        }
        g.fill(l+77,t+26,l+99,t+48,0xff51415a);
        g.fill(l+78,t+27,l+98,t+47,menu.locked()?0xffffcc52:0xffd6f5ef);
        g.blit(PANEL,l+79,t+28,79,34,18,18);
        var name=Component.translatable(menu.locked()?"towel.miststar.locked":"towel.miststar.slot");
        g.drawString(font,name,l+(imageWidth-font.width(name))/2,t+16,0x403049,false);
        var hint=font.split(Component.translatable("towel.miststar.hint"),imageWidth-16);
        int yy=t+60-hint.size()*font.lineHeight/2;
        for (var line:hint) {
            g.drawString(font,line,l+(imageWidth-font.width(line))/2,yy,0x404040,false);
            yy+=font.lineHeight;
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
    }
}
