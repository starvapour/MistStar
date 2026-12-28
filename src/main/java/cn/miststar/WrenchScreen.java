package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class WrenchScreen extends AbstractContainerScreen<WrenchMenu> {
    private Button network;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(WrenchMenu.TYPE.get(),WrenchScreen::new);
    }

    private WrenchScreen(WrenchMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=232;
        imageHeight=166;
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(new Setting(0,49,"turn"));
        addRenderableWidget(new Setting(1,77,"cycle"));
        network=addRenderableWidget(new Setting(2,137,"scope"));
        network.active=menu.mode()==1;
        addRenderableWidget(Button.builder(Component.literal("×"),b->onClose())
                .bounds(leftPos+204,topPos+7,18,18).build());
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {}

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        network.active=menu.mode()==1;
        int x=leftPos,y=topPos;
        g.fill(x,y,x+232,y+166,0xff081018);
        g.fill(x+1,y+1,x+231,y+165,0xff547785);
        g.fillGradient(x+2,y+2,x+230,y+164,0xff203745,0xff0c1925);
        g.fill(x+10,y+30,x+222,y+31,0xff436471);
        g.renderItem(menu.icon(),x+11,y+8);
        g.drawString(font,font.substrByWidth(title,167).getString(),x+33,y+12,0xffe3f6fa,false);
        g.drawString(font,Component.translatable("wrench.miststar.pipe"),x+14,y+96,0xffbcdde2,false);
        g.drawString(font,Component.translatable("wrench.miststar.joint"),x+14,y+109,0xffbcdde2,false);
    }

    private final class Setting extends Button {
        private final int id;
        private final Component hint;

        Setting(int id,int row,String key) {
            super(leftPos+10,topPos+row-12,212,24,WrenchMenu.label(id),
                    b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id),DEFAULT_NARRATION);
            this.id=id;
            hint=Component.translatable("wrench.miststar."+key);
            if (id==2) setTooltip(Tooltip.create(hint));
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY();
            boolean selected=id==2?menu.network():menu.mode()==id;
            int ink=!active?0xff758c9b:selected?0xff71efec:0xffdaedf4;
            g.fill(x,y,x+width,y+height,active && isHoveredOrFocused()?0xffecfbfe:
                    selected && active?0xff55bdc3:0xff374e60);
            g.fill(x+1,y+1,x+width-1,y+height-1,selected && active?0xff17434e:0xff102231);
            g.fill(x+7,y+7,x+17,y+17,ink);
            g.fill(x+8,y+8,x+16,y+16,0xff0c1b28);
            if (selected) {
                if (id!=2) g.fill(x+10,y+10,x+14,y+14,ink);
                else for (int i=0;i<6;i++) {
                    int h=i<2?11+i:15-i;
                    g.fill(x+9+i,y+h,x+10+i,y+h+2,ink);
                }
            }
            g.drawString(font,getMessage(),x+24,y+8,ink,false);
            if (id!=2) g.drawString(font,hint,x+width-8-font.width(hint),y+8,0xffa1bdc9,false);
        }
    }
}
