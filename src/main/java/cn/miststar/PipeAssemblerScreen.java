package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PipeAssemblerScreen extends MachinePanel<PipeAssemblerMenu> {
    private Toggle mode,run;
    private final ItemStack[] samples=new ItemStack[BundleParts.KINDS.length];
    private int sampleTier=-1;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(PipeAssemblerMenu.TYPE.get(),PipeAssemblerScreen::new);
    }

    PipeAssemblerScreen(PipeAssemblerMenu menu,Inventory inv,Component title) {
        super(menu,inv,title,176,218,menu.tier,key->key==16?menu.read(16):menu.value(key));
    }

    @Override protected void init() {
        super.init();
        mode=addRenderableWidget(new Toggle(true,headerX()-50,5,48,16));
        run=addRenderableWidget(new Toggle(false,91,25,72,17));
    }

    private final class Toggle extends Button {
        private final boolean switcher;
        private int shown=-1;

        Toggle(boolean switcher,int x,int y,int w,int h) {
            super(leftPos+x,topPos+y,w,h,Component.empty(),
                    b->send(switcher?20:menu.armed()?PipeAssembler.STOP:PipeAssembler.START),DEFAULT_NARRATION);
            this.switcher=switcher;
            update();
        }

        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }

        void update() {
            active=switcher?menu.canSwitch():menu.armed() || menu.canStart();
            int state=(switcher?menu.split():menu.armed())?1:0;
            if (!active) state+=2;
            if (state==shown) return;
            shown=state;
            if (switcher) {
                setMessage(PipeAssembler.label(menu.split()?"split":"assemble"));
                setTooltip(Tooltip.create(PipeAssembler.label(active?"switch":"empty")));
            } else {
                setMessage(PipeAssembler.label(menu.armed()?"edit":"confirm"));
                setTooltip(Tooltip.create(PipeAssembler.label(menu.armed()?"edit_help":active?"confirm_help":"choose")));
            }
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            if (switcher || !menu.armed()) {
                super.renderWidget(g,mx,my,partial);
                return;
            }
            // 缺料、满仓或红石暂停时仍可手动停止
            int x=getX(),y=getY(),right=x+getWidth(),bottom=y+getHeight();
            g.fill(x,y,right,bottom,isHoveredOrFocused()?0xffffffff:0xff511714);
            g.fill(x+1,y+1,right-1,bottom-1,0xff8b1f1a);
            g.fill(x+1,y+1,right-2,bottom-2,isHoveredOrFocused()?0xffe9513f:0xffc9382d);
            g.fill(x+1,y+1,right-2,y+2,0xffff8976);
            g.fill(x+7,y+5,x+14,y+12,0xffffffff);
            fit(g,getMessage(),x+getWidth()/2+5,y+5,getWidth()-26,0xffffffff,true);
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        mode.update();
        run.update();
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
            if (i<5) tip=menu.split()?PipeAssembler.label("source").append("\n").append(PipeAssembler.label("restore"))
                    :BundleParts.KINDS[i].label().copy().append("\n").append(PipeAssembler.label(locked(i)?"occupied":"material"));
            else if (i<10) tip=menu.split()?BundleParts.KINDS[i-5].label():PipeAssembler.label("result");
            else if (i==10 && menu.tier>0) tip=menu.tier==1?label("fuel_help"):LogisticsDriver.label("battery_help");
        }
        if (tip!=null) g.renderTooltip(font,font.split(tip,180),x,y);
        else renderTooltip(g,x,y);
    }

    private boolean locked(int slot) { return menu.armed() && (menu.mask()&(1<<slot))==0; }

    // 第一根单管决定其余空槽的示例档位，样品只画在背景层
    private void updateSamples() {
        int tier=menu.tier;
        for (int i=0;i<samples.length;i++) {
            var stack=menu.getSlot(i).getItem();
            if (!stack.isEmpty() && Block.byItem(stack.getItem()) instanceof Conduits.Pipe pipe) {
                tier=pipe.tier;
                break;
            }
        }
        if (sampleTier==tier) return;
        sampleTier=tier;
        for (int i=0;i<samples.length;i++) samples[i]=new ItemStack(Conduits.pipe(BundleParts.KINDS[i],tier));
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        mode.setX(leftPos+headerX()-50);
        fit(g,title,8,9,headerX()-62,DARK,false);
        fit(g,label("input"),61,30,47,0xff00567a,true);
        if (!menu.split()) updateSamples();
        int first=menu.slots.size()-36;
        for (var slot:menu.slots) {
            if (!slot.isActive()) continue;
            int i=slot.index;
            well(g,slot.x,slot.y,i>=first?0:i<5?IN:i<10?OUT:menu.tier==1?IN:FE);
            if (i<5 && !menu.split() && !slot.hasItem()) {
                g.renderFakeItem(samples[i],slot.x,slot.y);
                g.fill(slot.x,slot.y,slot.x+16,slot.y+16,170,locked(i)?0xc0444444:0x998b8b8b);
            }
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
        } else {
            boolean waiting=!menu.armed() && !menu.canStart();
            fit(g,waiting?PipeAssembler.label("choose"):label("output"),64,98,100,waiting?0xff00567a:0xff843e09,false);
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
