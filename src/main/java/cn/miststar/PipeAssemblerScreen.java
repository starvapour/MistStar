package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PipeAssemblerScreen extends MachinePanel<PipeAssemblerMenu> {
    private Toggle mode,lock;
    private final Toggle[] choices=new Toggle[5];

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(PipeAssemblerMenu.TYPE.get(),PipeAssemblerScreen::new);
    }

    PipeAssemblerScreen(PipeAssemblerMenu menu,Inventory inv,Component title) {
        super(menu,inv,title,176,218,menu.tier,key->key==16?menu.read(16):menu.value(key));
    }

    @Override protected void init() {
        super.init();
        mode=addRenderableWidget(new Toggle(20,103,5,48,16,ItemStack.EMPTY,PipeAssembler.label("assemble")));
        lock=addRenderableWidget(new Toggle(26,91,93,72,18,ItemStack.EMPTY,PipeAssembler.label("confirm")));
        for (int i=0;i<5;i++) {
            var kind=BundleParts.KINDS[i];
            var sample=new ItemStack(Conduits.pipe(kind,menu.tier));
            choices[i]=addRenderableWidget(new Toggle(21+i,PipeAssemblerMenu.left(i)-2,22,20,20,sample,kind.label()));
        }
    }

    private final class Toggle extends Button {
        private final ItemStack icon;
        private final int index;
        private int shown=-1;

        Toggle(int id,int x,int y,int w,int h,ItemStack icon,Component name) {
            super(leftPos+x,topPos+y,w,h,name,b->send(id),DEFAULT_NARRATION);
            this.icon=icon;
            index=id-21;
        }

        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }

        void update() {
            if (index==5) {
                visible=!menu.split();
                active=visible && menu.value(0)==0 && Integer.bitCount(menu.mask())>=2;
                int value=menu.armed()?1:0;
                if (shown!=value) {
                    shown=value;
                    setMessage(PipeAssembler.label(menu.armed()?"edit":"confirm"));
                    setTooltip(Tooltip.create(PipeAssembler.label(menu.armed()?"edit_help":"confirm_help")));
                }
                return;
            }
            boolean switcher=index<0;
            visible=switcher || !menu.split();
            active=switcher?menu.canSwitch():!menu.armed() && menu.value(0)==0 && !menu.getSlot(index).hasItem();
            int state=(switcher?menu.split():menu.enabled(index))?1:0;
            if (!active) state+=2;
            if (!switcher && menu.armed()) state+=4;
            if (state==shown) return;
            shown=state;
            if (switcher) {
                setMessage(PipeAssembler.label(menu.split()?"split":"assemble"));
                setTooltip(Tooltip.create(PipeAssembler.label(active?"switch":"empty")));
            } else {
                var tip=getMessage().copy().append(" · ").append(PipeAssembler.label(menu.enabled(index)?"enabled":"disabled"));
                setTooltip(Tooltip.create(tip.append("\n").append(PipeAssembler.label(menu.armed()?"edit_help":active?"select":"occupied"))));
            }
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            if (icon.isEmpty()) {
                super.renderWidget(g,mx,my,partial);
                return;
            }
            int x=getX(),y=getY();
            boolean selected=menu.enabled(index);
            g.fill(x,y,x+20,y+20,isHoveredOrFocused()?0xffffffff:selected?IN:0xff6a6a6a);
            g.fill(x+2,y+2,x+18,y+18,selected?0xffd4efff:0xffa4a4a4);
            g.renderItem(icon,x+2,y+2);
            if (!selected) g.fill(x+2,y+2,x+18,y+18,170,0x88979797);
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        mode.update();
        lock.update();
        for (var button:choices) button.update();
        super.render(g,x,y,partial);
        Component tip=null;
        if (isHovering(13,25,METER_W,HEIGHT,x,y)) {
            if (menu.tier==0) tip=Component.translatable("machine.miststar.uses_left",8-menu.value(4));
            else if (menu.tier==1) tip=label("burn",menu.read(18));
            else tip=Component.translatable("menu.miststar.grid.stored",menu.read(2),menu.read(14)).append("\n")
                    .append(Component.translatable("stats.miststar.transfer",menu.read(22)));
        } else if (isHovering(36,68,128,22,x,y)) tip=label("progress",menu.value(0),menu.value(1));
        else if (portsOpen() && isHovering(206,45,22,20,x,y)) tip=label("front_help");
        else if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            int i=hoveredSlot.index;
            if (i<5) tip=PipeAssembler.label(menu.split()?"source":"material");
            else if (i<10) tip=PipeAssembler.label("result");
            else if (i==10 && menu.tier>0) tip=menu.tier==1?label("fuel_help"):LogisticsDriver.label("battery_help");
        }
        if (tip!=null) g.renderTooltip(font,font.split(tip,180),x,y);
        else renderTooltip(g,x,y);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        fit(g,title,8,9,91,DARK,false);
        int first=menu.slots.size()-36;
        for (var slot:menu.slots) {
            if (!slot.isActive()) continue;
            int i=slot.index;
            well(g,slot.x,slot.y,i>=first?0:i<5?IN:i<10?OUT:menu.tier==1?IN:FE);
        }
        if (menu.tier>=2) {
            meter(g,13,25,menu.read(2),menu.read(14),CHARGE,FE);
            if (!menu.getSlot(10).hasItem()) bolt(g,9,94);
        } else if (menu.tier==1) {
            meter(g,13,25,menu.read(18),menu.read(20),0xffd36e24,IN);
            MachineScreen.flame(g,10,76,menu.read(18),menu.read(20));
        } else meter(g,13,25,8-menu.value(4),8,0xffecc05a,0xffb99643);
        if (menu.split()) {
            fit(g,PipeAssembler.label("source"),66,52,100,0xff00567a,false);
            fit(g,PipeAssembler.label("restore"),39,28,126,DARK,false);
        } else {
            fit(g,label("output"),72,98,28,0xff843e09,true);
            if (Integer.bitCount(menu.mask())<2) fit(g,PipeAssembler.label("choose"),101,52,126,0xff00567a,true);
        }
        g.fill(46,69,152,72,0xff696969);
        g.fill(46,69,46+length(menu.value(0),menu.value(1),106),72,0xfffafafa);
        for (int i=0;i<5;i++) {
            if (!menu.split() && i>0) break;
            int x=PipeAssemblerMenu.left(i)+8;
            g.fill(x-2,74,x+2,82,0xff737373);
            for (int k=0;k<5;k++) g.fill(x-5+k,82+k,x+5-k,83+k,0xff737373);
        }
        g.fill(8,116,168,117,0xff999999);
        g.drawString(font,playerInventoryTitle,8,122,DARK,false);
        g.pose().popPose();
    }
}
