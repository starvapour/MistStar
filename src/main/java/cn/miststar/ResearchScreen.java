package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import static cn.miststar.Research.text;

final class ResearchScreen extends AbstractContainerScreen<ResearchMenu> {
    private static final int EDGE=0xff596e86,ICE=0xff42f5e9,INK=0xff0c1622,WHITE=0xffe3f3ff,MUTED=0xffaac7dd;
    private Button run,push;

    static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event)->event.register(Research.MENU.get(),ResearchScreen::new));
    }

    ResearchScreen(ResearchMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=216;
        imageHeight=203;
    }

    @Override protected void init() {
        super.init();
        run=addRenderableWidget(Button.builder(Component.empty(),b->send(0)).bounds(leftPos+149,topPos+80,56,20).build());
        if (!menu.tank) push=addRenderableWidget(Button.builder(Component.empty(),b->send(2))
                .bounds(leftPos+178,topPos+52,20,20).build());
        updateButton();
    }

    private void send(int id) {
        if (minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }

    private void updateButton() {
        run.active=!menu.locked();
        run.setMessage(text(menu.locked()?"hold":menu.enabled()?"stop":"start"));
        if (push!=null) push.setMessage(Component.literal(menu.push()?"↓":"–").withColor(menu.push()?0xffb660:0xabc2d6));
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (!menu.tank && button==0 && isHovering(24,23,20,50,mx,my) && !menu.getCarried().isEmpty()) {
            send(1);
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        updateButton();
        super.render(g,mx,my,partial);
        Component hint=null;
        if (isHovering(10,23,8,50,mx,my)) {
            hint=menu.tank?text("supply",menu.powered()?ResearchCore.FIELD:0,ResearchCore.FIELD):
                    text("pulse",menu.pulse(),ResearchCore.STORED);
        } else if (isHovering(24,23,20,50,mx,my)) {
            hint=menu.tank?text("stock",menu.stock(),ResearchCore.STOCK_CAP).append("\n").append(text("hazard")):
                    text("hydrogen",menu.gas(),ResearchCore.GAS_CAP).append("\n").append(text("decant"));
        } else if (!menu.tank && isHovering(154,24,47,23,mx,my) && (hoveredSlot==null || !hoveredSlot.hasItem())) {
            hint=text("modules");
        } else if (!menu.tank && isHovering(155,51,22,22,mx,my) && !menu.getSlot(ResearchMenu.OUTPUT).hasItem()) {
            hint=text("data_slot").append("\n").append(text("data_port"));
        } else if (!menu.tank && isHovering(178,52,20,20,mx,my)) {
            hint=Component.translatable("menu.miststar.machine."+(menu.push()?"on":"off"),
                    Component.translatable("menu.miststar.machine.push")).append("\n").append(text("data_port"));
        } else if (!menu.tank && isHovering(49,57,100,16,mx,my)) {
            hint=text("compute",menu.compute(),menu.demand()).append("\n").append(text("pins"));
        } else if (isHovering(9,79,136,21,mx,my)) {
            var detail=menu.status().label().copy().append("\n").append(text(menu.tank?"trap_ports":"collider_ports"));
            var last=menu.lastDelivery();
            if (!menu.tank) detail.append("\n").append(text("byproduct"));
            if (last!=null) detail.append("\n").append(last.label());
            hint=detail;
        } else if (menu.locked() && isHovering(149,80,56,20,mx,my)) {
            hint=text("hazard");
        } else if (isHovering(48,23,menu.tank?157:101,50,mx,my)) {
            hint=text(menu.tank?"trap_load":"collider_load");
        }
        if (hint==null) renderTooltip(g,mx,my);
        else g.renderTooltip(font,font.split(hint,194),mx,my);
    }

    private void center(GuiGraphics g,Component name,int x,int y,int width,int color) {
        int size=font.width(name);
        float scale=Math.min(1,(float)width/Math.max(1,size));
        g.pose().pushPose();
        g.pose().translate(x-size*scale/2,y+4*(1-scale),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,name,0,0,color,false);
        g.pose().popPose();
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        center(g,title,108,7,190,WHITE);
        g.drawString(font,playerInventoryTitle,26,106,MUTED,false);
        var fault=menu.fault();
        center(g,menu.status().label(),76,fault==null?86:80,128,fault==null?WHITE:0xffffb364);
        if (fault!=null) center(g,Component.literal(fault.toShortString()),76,91,128,MUTED);
    }

    private void display(GuiGraphics g) {
        int width=menu.tank?156:100;
        MachinePanel.frame(g,49,23,width,50,EDGE);
        if (menu.tank) {
            var icon=new ItemStack(Research.get(Research.TRAP));
            g.renderItem(icon,59,40);
            center(g,text("antimatter"),139,35,118,ICE);
            center(g,text(menu.stock()==0?"empty":"contained"),139,51,118,MUTED);
            return;
        }
        int tick=menu.progress();
        int length=90*tick/ResearchCore.CYCLE;
        center(g,text(tick<ResearchCore.CHARGE_TICKS?"synchronize":"accelerate"),99,27,91,WHITE);
        g.fill(54,39,144,45,INK);
        g.fill(54,39,54+length,45,tick<ResearchCore.CHARGE_TICKS?0xff448dfa:ICE);
        for (int i=1;i<6;i++) g.fill(54+15*i,39,55+15*i,45,INK);
        center(g,Component.literal(tick*100/ResearchCore.CYCLE+"%"),99,48,90,MUTED);
        int load=menu.compute()*4/menu.demand();
        for (int i=0;i<4;i++) g.fill(56+i*22,61,76+i*22,68,i<load?0xffc397fa:0xff52476d);
        MachinePanel.well(g,158,28,MachinePanel.PART_EDGE);
        MachinePanel.well(g,180,28,MachinePanel.PART_EDGE);
        MachinePanel.well(g,158,54,MachinePanel.OUT);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,imageWidth,imageHeight,INK);
        g.fill(2,2,imageWidth-2,imageHeight-2,EDGE);
        g.fill(3,3,imageWidth-3,imageHeight-3,0xff223245);
        g.fill(9,19,207,20,EDGE);
        g.fill(10,19,45,20,ICE);
        g.fill(9,79,143,100,INK);
        MachinePanel.meter(g,10,23,menu.tank?(menu.powered()?1:0):menu.pulse(),menu.tank?1:ResearchCore.STORED,
                MachinePanel.CHARGE,MachinePanel.FE);
        if (menu.tank) {
            MachinePanel.tank(g,24,23,FluidStack.EMPTY,menu.stock(),ResearchCore.STOCK_CAP,0xff148683,ICE);
            int fill=MachinePanel.length(menu.stock(),ResearchCore.STOCK_CAP,46);
            for (int i=0;i<fill;i+=2) {
                int x=26+(i*5+i/4)%14;
                g.fill(x,70-i,x+2,71-i,i%6==0?WHITE:ICE);
            }
        } else {
            var hydrogen=new FluidStack(ReactorGases.hydrogen(),1);
            MachinePanel.tank(g,24,23,hydrogen,menu.gas(),ResearchCore.GAS_CAP,ReactorGases.tint(hydrogen.getFluid()),MachinePanel.IN);
        }
        display(g);
        for (int i=0;i<36;i++) {
            var slot=menu.getSlot(i);
            MachinePanel.well(g,slot.x,slot.y,0);
        }
        g.pose().popPose();
    }
}
