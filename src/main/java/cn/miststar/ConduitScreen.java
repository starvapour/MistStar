package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import static cn.miststar.PhaseTank.Mode;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ConduitScreen extends AbstractContainerScreen<ConduitMenu> {
    private final Button[] buttons=new Button[41];
    private Button channel;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(ConduitMenu.TYPE.get(),ConduitScreen::new);
    }

    private ConduitScreen(ConduitMenu menu,Inventory inv,Component title) {
        super(menu,inv,title);
        imageWidth=274;
        imageHeight=210;
    }

    private Component name(Direction side) { return Component.translatable("conduit.miststar."+side.getName()); }
    private boolean wire() { return menu.kind().signal(); }
    private Component label(Mode mode) {
        return wire() && mode==Mode.BOTH?Component.translatable("conduit.miststar.connected"):mode.label();
    }
    private int color(Mode mode) { return wire() && mode==Mode.BOTH
            ?(menu.kind()==Conduits.Kind.COMPUTE?0xffd697ff:0xff65e895):mode.color(); }

    @Override protected void init() {
        super.init();
        for (var side:Conduits.SIDES) for (var mode:Mode.ALL) {
            int index=6*side.ordinal()+mode.ordinal();
            var label=Component.empty().append(name(side)).append(" · ").append(label(mode));
            buttons[index]=addRenderableWidget(new Selector(index,label));
        }
        for (int i=0;i<5;i++) {
            int index=i+36;
            var label=Component.literal(i==0?"1":"1/"+(1<<i));
            buttons[index]=addRenderableWidget(Button.builder(label,b->click(index))
                    .bounds(leftPos+87+i*35,topPos+180,33,20).build());
        }
        channel=addRenderableWidget(Button.builder(Component.empty(),b->click(41))
                .bounds(leftPos+159,topPos+6,83,20).build());
        channel.setTooltip(Tooltip.create(Component.translatable("conduit.miststar.cycle")));
        addRenderableWidget(Button.builder(Component.literal("×"),b->onClose()).bounds(leftPos+246,topPos+6,18,18).build());
        refresh();
    }

    private void refresh() {
        channel.visible=menu.channels()!=0;
        channel.active=Integer.bitCount(menu.channels())>1;
        if (channel.visible) channel.setMessage(Component.empty().append(menu.kind().label()).append(channel.active?"  ›":""));
        boolean electric=wire();
        for (int i=0;i<36;i++) {
            var mode=Mode.ALL[i%6];
            var button=(Selector)buttons[i];
            button.visible=mode.available(menu.tier()) && (!electric || mode==Mode.BOTH || mode==Mode.OFF);
            if (!button.visible) continue;
            if (button.electric!=electric || button.kind!=menu.kind()) {
                button.electric=electric;
                button.kind=menu.kind();
                var description=Component.empty().append(name(Conduits.SIDES[i/6])).append(" · ").append(label(mode));
                button.setMessage(description);
                button.setTooltip(Tooltip.create(electric?description.copy().append("\n")
                        .append(Component.translatable(menu.kind()==Conduits.Kind.COMPUTE?"conduit.miststar.auto_compute":"conduit.miststar.electric")):description));
            }
            button.setWidth(electric?64:21);
            button.setX(electric?leftPos+(mode==Mode.BOTH?129:197):leftPos+121+(i%6)*24+(menu.tier()==2?24:0));
        }
        int last=menu.kind().lastStep(menu.tier());
        for (int i=0;i<5;i++) {
            buttons[i+36].visible=menu.tier()>=3 && i<=last;
            buttons[i+36].setWidth(173/(last+1)-2);
            buttons[i+36].setX(leftPos+87+i*173/(last+1));
            buttons[i+36].active=menu.speed()!=i;
        }
    }

    private void click(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id); }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {}

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        refresh();
        int x=leftPos,y=topPos;
        g.fill(x,y,x+274,y+210,0xff081018);
        g.fill(x+1,y+1,x+273,y+209,0xff547785);
        g.fillGradient(x+2,y+2,x+272,y+208,0xff203745,0xff0c1925);
        if (menu.tier()<2) return;
        int maxWidth=channel.visible?144:230;
        g.drawString(font,font.substrByWidth(title,maxWidth).getString(),x+12,y+7,0xfff5fafc,false);
        var limit=menu.kind().reading(Math.max(1,menu.kind().rate(menu.tier())>>menu.speed()));
        var reading=Component.translatable("conduit.miststar.limit",limit);
        g.drawString(font,font.width(reading)>maxWidth?limit:reading,x+12,y+19,0xffa9cfdd,false);
        for (var side:Conduits.SIDES) {
            int top=y+33+24*side.ordinal();
            var mode=menu.mode(side);
            g.fill(x+8,top,x+266,top+22,0xff0b1823);
            g.fill(x+8,top+1,x+10,top+21,color(mode));
            g.drawString(font,name(side),x+15,top+7,0xffddebf1,false);
            g.drawString(font,label(mode),x+51,top+7,color(mode),false);
        }
        g.drawString(font,Component.translatable(menu.tier()!=2?"conduit.miststar.speed":
                        wire()?"conduit.miststar.electric":"conduit.miststar.external"),
                x+12,y+186,0xffbed5e0,false);
    }

    private final class Selector extends Button {
        private final int index;
        private boolean electric;
        private Conduits.Kind kind;
        Selector(int index,Component label) {
            super(0,topPos+34+index/6*24,21,20,label,b->click(index),DEFAULT_NARRATION);
            this.index=index;
            setTooltip(Tooltip.create(label));
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY();
            var mode=Mode.ALL[index%6];
            boolean selected=menu.mode(Conduits.SIDES[index/6])==mode;
            int color=color(mode);
            if (electric) {
                g.fill(x,y,x+getWidth(),y+20,isHoveredOrFocused()?0xffffffff:selected?color:0xff384f61);
                g.fill(x+1,y+1,x+getWidth()-1,y+19,selected?0xff284455:0xff122431);
                g.drawCenteredString(font,label(mode),x+getWidth()/2,y+6,selected?0xffffffff:0xffc8dce3);
                if (selected) g.fill(x+6,y+17,x+getWidth()-6,y+19,color);
                return;
            }
            g.fill(x,y,x+21,y+20,isHoveredOrFocused()?0xffffffff:selected?color:0xff384f61);
            g.fill(x+1,y+1,x+20,y+19,selected?0xff284455:0xff122431);
            if (selected) g.fill(x+5,y+17,x+16,y+19,0xffe8f8ff);
            if (mode==Mode.OFF) {
                for (int i=-4;i<=4;i++) {
                    g.fill(x+10+i,y+9+i,x+12+i,y+11+i,color);
                    g.fill(x+10-i,y+9+i,x+12-i,y+11+i,color);
                }
                return;
            }
            if (mode.input()) arrow(g,x+10,y+(mode==Mode.BOTH?6:9),1,Mode.INPUT.color(),mode==Mode.PULL);
            if (mode.output()) arrow(g,x+10,y+(mode==Mode.BOTH?13:9),-1,Mode.OUTPUT.color(),mode==Mode.PUSH);
        }
        private static void arrow(GuiGraphics g,int x,int y,int sign,int color,boolean active) {
            g.fill(x-6,y,x+7,y+2,color);
            for (int i=0;i<4;i++) {
                int tip=x+(6-i)*sign;
                g.fill(tip-1,y-i,tip+1,y+i+2,color);
                if (active) g.fill(tip-1-5*sign,y-i,tip+1-5*sign,y+i+2,color);
            }
        }
    }
}
