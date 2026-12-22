package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class FigurineLightScreen extends AbstractContainerScreen<FigurineLightMenu> {
    private Slider slider;
    private int synced;

    @SubscribeEvent public static void setup(RegisterMenuScreensEvent event) {
        event.register(Miststar.FIGURINE_LIGHT_MENU.get(),FigurineLightScreen::new);
    }

    FigurineLightScreen(FigurineLightMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=202;
        imageHeight=110;
    }

    @Override protected void init() {
        super.init();
        synced=menu.light();
        slider=addRenderableWidget(new Slider(leftPos+14,topPos+44,synced));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE,b->onClose()).bounds(leftPos+55,topPos+79,92,20).build());
    }

    @Override protected void containerTick() {
        if (!isDragging() && synced!=menu.light()) {
            synced=menu.light();
            slider.show(synced);
        }
    }

    // 容器默认的拖动路径用于分堆，调光面板将左键拖动交给滑条
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (button==0 && isDragging() && getFocused()==slider) return slider.mouseDragged(x,y,button,dx,dy);
        return super.mouseDragged(x,y,button,dx,dy);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int l=leftPos,t=topPos;
        g.fill(l,t,l+imageWidth,t+imageHeight,0xff09151d);
        g.fill(l+1,t+1,l+201,t+109,0xff47747a);
        g.fillGradient(l+2,t+2,l+200,t+108,0xff1a333e,0xff0c1c29);
        g.fill(l+12,t+9,l+42,t+39,0xff0d1c25);
        g.fill(l+12,t+38,l+42,t+39,0xffd2ad72);
        int index=menu.model();
        if (index>=0 && index<Figurines.KEYS.size()) {
            FigurineRenderer.album(g,index,l+27,t+23,28,true);
            String label=Component.translatable(Figurines.item(index).getDescriptionId()).getString();
            if (font.width(label)>140) label=font.plainSubstrByWidth(label,140-font.width("…"))+"…";
            g.drawString(font,label,l+49,t+27,0xffb3cdd3,false);
        }
        g.drawString(font,title,l+49,t+13,0xffeffaf9,false);
        for (int i=0;i<16;i++) {
            int left=l+16+i*11;
            int color=i==slider.step?0xffffecaf:i<slider.step?0xffdea954:0xff395764;
            g.fill(left,t+68,left+5,t+72,color);
        }
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    private final class Slider extends AbstractSliderButton {
        private int step;
        Slider(int x,int y,int initial) {
            super(x,y,174,20,Component.empty(),initial/15.0);
            show(initial);
        }
        void show(int next) {
            step=next;
            value=step/15.0;
            updateMessage();
        }
        @Override protected void updateMessage() {
            setMessage(Component.translatable("screen.miststar.figurine_light.level",step));
        }
        @Override protected void applyValue() {
            int next=(int)Math.round(value*15);
            value=next/15.0;
            if (next==step) return;
            show(next);
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,next);
        }
        @Override public boolean keyPressed(int key,int scan,int mods) {
            int next=switch (key) {
                case GLFW.GLFW_KEY_LEFT -> Math.max(0,step-1);
                case GLFW.GLFW_KEY_RIGHT -> Math.min(15,step+1);
                case GLFW.GLFW_KEY_HOME -> 0;
                case GLFW.GLFW_KEY_END -> 15;
                default -> -1;
            };
            if (next<0) return super.keyPressed(key,scan,mods);
            value=next/15.0;
            applyValue();
            return true;
        }
    }
}
