package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class CocoonSkyScreen extends Screen {
    private final Screen parent;
    CocoonSkyScreen(Screen parent) {
        super(Component.translatable("projection.miststar.cocoon_sky"));
        this.parent=parent;
    }
    private int page;
    private int rows() { return Math.max(1,Math.min((CocoonTide.SCENES.length+1)/2,(height-50)/21)); }
    private int step() { return Math.min(24,(height-50)/rows()); }
    private int lastPage() { return (CocoonTide.SCENES.length-1)/(rows()*2); }
    private void turn(int change) {
        page=Math.clamp(page+change,0,lastPage());
        rebuildWidgets();
    }
    private int top() { return height/2-step()*rows()/2-5; }
    @Override protected void init() {
        int cell=Math.min(194,(width-8)/2),left=width/2-cell;
        page=Math.min(page,lastPage());
        int first=page*rows()*2;
        for (int i=0;i<rows()*2 && first+i<CocoonTide.SCENES.length;i++) {
            String option=CocoonTide.SCENES[first+i];
            var label=Component.translatable(CocoonTide.name(first+i));
            addRenderableWidget(Button.builder(label,b->{
                minecraft.player.connection.sendCommand(AdminFeather.COMMAND+" cocoon_sky "+option);
                minecraft.setScreen(null);
            }).bounds(left+i%2*cell+2,top()+i/2*step(),cell-4,20).build());
        }
        if (lastPage()>0) {
            int footer=top()+rows()*step()+6;
            addRenderableWidget(Button.builder(Component.translatable("admin.miststar.sky_previous"),b->turn(-1))
                    .bounds(width/2-136,footer,84,20).build()).active=page>0;
            addRenderableWidget(Button.builder(Component.translatable("admin.miststar.sky_next"),b->turn(1))
                    .bounds(width/2+52,footer,84,20).build()).active=page<lastPage();
        }
        addRenderableWidget(Button.builder(net.minecraft.network.chat.CommonComponents.GUI_BACK,b->onClose())
                .bounds(width/2-45,top()+rows()*step()+6,90,20).build());
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        super.render(g,x,y,delta);
        int orbitRow=java.util.Arrays.asList(CocoonTide.SCENES).indexOf(WatermoonOrbit.SCENE)-page*rows()*2;
        if(orbitRow>=0 && orbitRow<rows()*2) {
            int cell=Math.min(194,(width-8)/2);
            if(font.width(Component.translatable("sky.miststar.watermoon_orbit"))+48<cell)
                g.blit(Cocoon.id("textures/gui/watermoon_orbit.png"),width/2-cell+orbitRow%2*cell+6,top()+orbitRow/2*step()+2,0,0,16,16,16,16);
        }
        int row=java.util.Arrays.asList(CocoonTide.SCENES).indexOf(TerminalCosmos.SCENE)-page*rows()*2;
        if(row>=0 && row<rows()*2) {
            int cell=Math.min(194,(width-8)/2);
            if(font.width(Component.translatable("sky.miststar.terminal_cosmos"))+48<cell)
                g.blit(Cocoon.id("textures/gui/terminal_cosmos.png"),width/2-cell+row%2*cell+6,top()+row/2*step()+2,0,0,16,16,16,16);
        }
        var heading=lastPage()==0?title:title.copy().append("  "+(page+1)+"/"+(lastPage()+1));
        g.drawCenteredString(font,heading,width/2,top()-20,0x8fece7);
    }
}
