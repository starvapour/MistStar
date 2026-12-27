package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import static cn.miststar.PhaseTank.Mode;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class TankPortScreen extends AbstractContainerScreen<TankPortMenu> {
    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(Miststar.TANK_PORT_MENU.get(),TankPortScreen::new);
    }

    private TankPortScreen(TankPortMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=240;
        imageHeight=144;
    }

    private static Component name(Direction side) {
        return Component.translatable("hint.miststar.tank_side."+side.getName());
    }

    @Override protected void init() {
        super.init();
        // 菜单初次同步前不知道罐体等级。收到等级后才显示可用的按钮。
        for (var side:new Direction[]{Direction.UP,Direction.DOWN})
            for (var mode:Mode.ALL) addRenderableWidget(new PortButton(side,mode));
        addRenderableWidget(Button.builder(Component.literal("×"),b->onClose())
                .bounds(leftPos+211,topPos+10,18,18).build());
        updateButtons();
    }

    private void updateButtons() {
        for (var widget:children()) if (widget instanceof PortButton button) {
            button.visible=button.mode.available(menu.tier());
            button.setX(leftPos+77+button.mode.ordinal()*26+(menu.tier()==2?26:0));
        }
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        updateButtons();
        int x=leftPos,y=topPos;
        g.fill(x,y,x+240,y+144,0xff09151d);
        g.fill(x+1,y+1,x+239,y+143,0xff547785);
        g.fillGradient(x+2,y+2,x+238,y+142,0xff203745,0xff0c1925);
        if (menu.tier()<2) return;
        g.pose().pushPose();
        g.pose().translate(x+9,y+6,0);
        g.pose().scale(1.6f,1.6f,1);
        g.renderItem(new ItemStack(Wildlife.get(PhaseTank.tank(menu.gas(),menu.tier()))),0,0);
        g.pose().popPose();
        g.drawString(font,title,x+40,y+10,0xfff3fafc,false);
        g.drawString(font,Component.translatable("menu.miststar.tank_ports"),x+40,y+22,0xff9ac4d5,false);
        row(g,Direction.UP,y+56);
        row(g,Direction.DOWN,y+91);
        g.fill(x+10,y+113,x+230,y+114,0xff405867);
        var limit=Component.translatable(menu.tier()==2?"hint.miststar.tank_passive":"hint.miststar.tank_flow",
                PhaseTank.rate(menu.gas(),menu.tier()));
        g.drawString(font,limit,x+13,y+123,0xffbed5e0,false);
    }

    private void row(GuiGraphics g,Direction side,int y) {
        int x=leftPos;
        var mode=menu.mode(side);
        g.fill(x+8,y-16,x+232,y+16,0xff0b1823);
        g.fill(x+8,y-13,x+10,y,mode==Mode.BOTH?Mode.INPUT.color():mode.color());
        g.fill(x+8,y,x+10,y+13,mode==Mode.BOTH?Mode.OUTPUT.color():mode.color());
        g.drawString(font,name(side),x+16,y-10,0xfff2f5f9,false);
        g.drawString(font,mode.label(),x+16,y+2,mode==Mode.OFF?0xffa4b4bf:mode.color(),false);
    }

    private final class PortButton extends Button {
        private final Direction side;
        private final Mode mode;

        PortButton(Direction side,Mode mode) {
            super(0,topPos+(side==Direction.UP?45:80),22,22,
                    Component.empty().append(name(side)).append(" · ").append(mode.label()),
                    b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,TankPortMenu.button(side,mode)),
                    DEFAULT_NARRATION);
            this.side=side;
            this.mode=mode;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX()+11,y=getY()+11;
            boolean selected=menu.mode(side)==mode;
            int border=isHoveredOrFocused()?0xfff7ffff:selected?mode.color():0xff3d5361;
            g.fill(x-11,y-11,x+11,y+11,border);
            g.fill(x-10,y-10,x+10,y+10,selected?0xff263f50:0xff122431);
            if (selected) g.fill(x-6,y+8,x+6,y+10,0xfff4fcff);
            int inward=side==Direction.UP?1:-1;
            switch (mode) {
                case OFF -> {
                    for (int i=-4;i<=4;i++) {
                        g.fill(x+i-1,y+i-1,x+i+1,y+i+1,mode.color());
                        g.fill(x-i-1,y+i-1,x-i+1,y+i+1,mode.color());
                    }
                }
                case BOTH -> {
                    arrow(g,x-4,y,inward,Mode.INPUT.color(),false);
                    arrow(g,x+4,y,-inward,Mode.OUTPUT.color(),false);
                }
                default -> arrow(g,x,y,mode.input()?inward:-inward,mode.color(),mode==Mode.PUSH || mode==Mode.PULL);
            }
        }

        private static void arrow(GuiGraphics g,int x,int y,int sign,int color,boolean active) {
            g.fill(x-1,y-6,x+1,y+6,color);
            for (int i=0;i<4;i++) {
                int h=y+(5-i)*sign;
                g.fill(x-i-1,h-1,x+i+1,h+1,color);
                if (active) g.fill(x-i-1,h-6*sign-1,x+i+1,h-6*sign+1,color);
            }
        }
    }
}
