package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class AssemblerScreen extends MachinePanel<AssemblerMenu> {
    private static final int GOLD=0xffffcc57;
    private int painting=-1,painted;
    private Button previous,next,lock;
    private boolean shownLocked;

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(AssemblerMenu.TYPE.get(),AssemblerScreen::new);
    }

    private AssemblerScreen(AssemblerMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,206,222,menu.tier,id->id==16?
                MachineMenu.join(menu.value(16),menu.value(MachineMenu.RATE_HIGH)):menu.value(id));
    }

    private static Component text(String key,Object... args) {
        return Component.translatable("menu.miststar.assembler."+key,args);
    }

    @Override protected void init() {
        super.init();
        painting=-1;
        previous=addRenderableWidget(new RecipeButton(8,20,AssemblerMenu.PREVIOUS,"previous"));
        next=addRenderableWidget(new RecipeButton(67,20,AssemblerMenu.NEXT,"next"));
        lock=addRenderableWidget(new RecipeButton(114,84,AssemblerMenu.LOCK,"lock"));
        shownLocked=false;
        updateChoices();
    }

    private void updateChoices() {
        boolean fixed=menu.locked();
        previous.active=next.active=!fixed && menu.count()>(menu.choice()>0?1:0);
        lock.active=fixed || menu.choice()>0;
        if (fixed!=shownLocked) {
            shownLocked=fixed;
            lock.setMessage(text(fixed?"unlock":"lock"));
        }
    }

    private final class RecipeButton extends Button {
        private final int action;

        RecipeButton(int x,int width,int action,String name) {
            super(leftPos+x,topPos+114,width,20,text(name),button->send(
                    action==AssemblerMenu.LOCK && shownLocked?AssemblerMenu.UNLOCK:action),DEFAULT_NARRATION);
            this.action=action;
        }

        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY(),w=getWidth();
            boolean hold=action==AssemblerMenu.LOCK && menu.locked();
            g.fill(x,y,x+w,y+20,active && isHoveredOrFocused()?0xffffffff:DARK);
            g.fill(x+1,y+1,x+w-1,y+19,0xff686868);
            g.fill(x+1,y+1,x+w-2,y+18,active?0xffededed:FACE);
            g.fill(x+2,y+2,x+w-2,y+18,hold?GOLD:active?0xffc0c0c0:0xffa9a9a9);
            int ink=active?0xff202020:0xff656565;
            if (action==AssemblerMenu.LOCK) {
                int latch=x+(hold?7:10);
                g.fill(latch,y+4,latch+6,y+6,ink);
                g.fill(latch,y+6,latch+2,y+10,ink);
                g.fill(latch+4,y+6,latch+6,y+(hold?10:8),ink);
                g.fill(x+5,y+9,x+15,y+16,ink);
                g.fill(x+9,y+11,x+11,y+14,hold?GOLD:FACE);
                fit(g,getMessage(),x+49,y+6,63,ink);
            } else {
                for (int i=0;i<5;i++) {
                    int px=x+(action==AssemblerMenu.NEXT?13-i:6+i);
                    g.fill(px,y+9-i,px+1,y+10+i,ink);
                }
            }
        }
    }

    private int sampleAt(double x,double y) {
        for (int i=0;i<9;i++) {
            var slot=menu.getSlot(AssemblerMenu.SAMPLE+i);
            if (isHovering(slot.x,slot.y,16,16,x,y)) return i;
        }
        return -1;
    }

    private void paint(int index) {
        if (menu.locked() || index<0 || (painted&(1<<index))!=0) return;
        painted|=1<<index;
        if (painting==1) send(AssemblerMenu.CLEAR+index);
        else if (!menu.getCarried().isEmpty()) send(AssemblerMenu.MARK+index);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        int index=sampleAt(x,y);
        if (index<0 || button!=0 && button!=1) return super.mouseClicked(x,y,button);
        painting=button;
        painted=0;
        paint(index);
        return true;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (painting<0) return super.mouseDragged(x,y,button,dx,dy);
        paint(sampleAt(x,y));
        return true;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (painting<0) return super.mouseReleased(x,y,button);
        painting=-1;
        return true;
    }

    private ItemStack sample(int index) { return menu.getSlot(AssemblerMenu.SAMPLE+index).getItem(); }

    private int energyCapacity() {
        return MachineMenu.join(menu.value(MachineMenu.ENERGY_CAP),menu.value(MachineMenu.ENERGY_CAP+1));
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        updateChoices();
        super.render(g,mx,my,partial);
        Component tip=null;
        int index=sampleAt(mx,my);
        if (index>=0) {
            var sample=sample(index);
            if (menu.locked()) tip=sample.isEmpty()?text("locked"):
                    Component.empty().append(sample.getHoverName()).append("\n").append(text("locked"));
            else tip=sample.isEmpty()?text("help"):text("marked",sample.getHoverName());
        } else if (isHovering(8,114,80,20,mx,my)) {
            tip=menu.locked()?text("locked"):text("choose");
            if (previous.isHovered() || next.isHovered()) tip=Component.empty()
                    .append(previous.isHovered()?previous.getMessage():next.getMessage()).append("\n").append(tip);
        } else if (isHovering(90,114,20,20,mx,my)) {
            var result=sample(9);
            var id=menu.getSlot(AssemblerMenu.LABEL).getItem();
            tip=result.isEmpty()?(id.isEmpty()?text("help"):text("missing")):
                    text("preview",result.getHoverName(),result.getCount());
            if (!id.isEmpty()) tip=Component.empty().append(tip).append("\n").append(id.getHoverName());
        } else if (isHovering(114,114,84,20,mx,my)) {
            tip=menu.locked()?text("locked"):menu.choice()>0?text("lock_help"):text("help");
        } else if (isHovering(8,24,15,44,mx,my)) tip=label("charge",menu.energy(),energyCapacity(),
                MachineMenu.join(menu.value(16),menu.value(MachineMenu.RATE_HIGH)));
        else if (portsOpen() && isHovering(236,45,22,20,mx,my)) tip=label("front_help");
        else if (isHovering(35,94,160,8,mx,my)) tip=label("progress",menu.value(0),MachineAssembler.STEPS);
        else if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            int i=hoveredSlot.index;
            if (i==AssemblerMenu.POWER) tip=label("supply");
            else if (i==AssemblerMenu.SIDE) tip=text("returns");
            else if (i==AssemblerMenu.OUTPUT && !sample(9).isEmpty())
                tip=text("preview",sample(9).getHoverName(),sample(9).getCount());
            else if (i<9 && !sample(i).isEmpty()) tip=text("feed",sample(i).getHoverName());
        }
        if (tip==null) renderTooltip(g,mx,my);
        else g.renderTooltip(font,font.split(tip,188),mx,my);
    }

    private Component status() {
        if (sample(9).isEmpty()) {
            if (!menu.getSlot(AssemblerMenu.LABEL).getItem().isEmpty()) return text("missing");
            for (int i=0;i<9;i++) if (!sample(i).isEmpty()) return text("invalid");
            return text("start");
        }
        if (menu.blocked()) return text("blocked");
        for (int i=0;i<9;i++) {
            var slot=menu.getSlot(i);
            if (slot.hasItem() && !slot.mayPlace(slot.getItem())) return text("remove");
        }
        for (int i=0;i<9;i++) if (!sample(i).isEmpty() && !menu.getSlot(i).hasItem()) return text("supply");
        if (menu.energy()<menu.value(MachineMenu.STEP_COST)) return text("power");
        return Component.literal(menu.value(0)*100/MachineAssembler.STEPS+"%");
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        fit(g,title,94,8,170,DARK);
        fit(g,text("pattern"),61,23,58,0xff805100);
        fit(g,label("input"),128,23,58,0xff00567a);
        fit(g,label("output"),187,23,33,0xff803600);
        fit(g,text("side"),187,59,33,0xff803600);
        g.fill(32,34,90,92,GOLD);
        g.fill(99,34,157,92,IN);
        int hover=sampleAt(mx,my);
        for (var slot:menu.slots) {
            int i=slot.index,x=slot.x,y=slot.y;
            if (i==AssemblerMenu.PREVIEW || i==AssemblerMenu.LABEL) continue;
            well(g,x,y,i==AssemblerMenu.POWER?FE:i==AssemblerMenu.OUTPUT || i==AssemblerMenu.SIDE?OUT:0);
            if (i>=AssemblerMenu.SAMPLE && i<AssemblerMenu.PREVIEW) {
                if (slot.hasItem()) g.renderItem(slot.getItem(),x,y);
                else {
                    g.fill(x+7,y+4,x+9,y+12,0xffbcb49b);
                    g.fill(x+4,y+7,x+12,y+9,0xffbcb49b);
                }
                if (i==AssemblerMenu.SAMPLE+hover) g.fill(x,y,x+16,y+16,180,0x75fff6b0);
            } else if (!slot.hasItem() && (i<9 || i==AssemblerMenu.OUTPUT)) {
                var hint=sample(i);
                if (hint.isEmpty()) continue;
                g.renderItem(hint,x,y);
                g.fill(x,y,x+16,y+16,170,0x998b8b8b);
                if (i==AssemblerMenu.OUTPUT) g.renderItemDecorations(font,hint,x,y);
            } else if (!slot.hasItem() && i==AssemblerMenu.POWER) bolt(g,x,y);
        }
        for (int i=0;i<13;i++) {
            int h=i<7?2:13-i;
            g.fill(160+i,45-h,161+i,45+h,DARK);
            g.fill(160+i,45-h+1,161+i,45+h,i*MachineAssembler.STEPS<menu.value(0)*13?GOLD:0xff969696);
        }
        int top=66-Math.clamp(menu.energy()*41L/Math.max(1,energyCapacity()),0,41);
        g.fill(10,24,24,67,DARK);
        g.fill(11,25,23,66,0xff535353);
        g.fill(11,top,23,66,FE);
        g.fill(11,top,13,66,0x4affffff);
        for (int y=30;y<66;y+=6) g.fill(19,y,23,y+1,0x88000000);
        g.fill(35,95,195,100,DARK);
        g.fill(36,96,194,99,0xff787878);
        g.fill(36,96,36+158*menu.value(0)/MachineAssembler.STEPS,99,GOLD);
        fit(g,status(),103,104,174,menu.blocked()?0xff82251f:DARK);
        fit(g,Component.literal(menu.choice()+" / "+menu.count()),47,120,35,DARK);
        well(g,92,116,menu.locked()?GOLD:OUT);
        if (!sample(9).isEmpty()) {
            g.renderItem(sample(9),92,116);
            g.renderItemDecorations(font,sample(9),92,116);
        }
        g.pose().popPose();
    }

    private void fit(GuiGraphics g,Component line,int x,int y,int limit,int color) {
        fit(g,line,x,y,limit,color,true);
    }
}
