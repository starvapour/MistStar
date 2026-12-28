package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class GridPowerScreen extends MachinePanel<GridPowerMenu> {
    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(GridPowerMenu.TYPE.get(),GridPowerScreen::new);
    }

    GridPowerScreen(GridPowerMenu menu,Inventory inv,Component title) {
        super(menu,inv,title,176,198,menu.tier,key->key==16?PowerStation.rate(menu.line(),menu.tier):menu.value(key));
    }

    private static Component grid(String key,Object... args) {
        return Component.translatable("menu.miststar.grid."+key,args);
    }

    private Component station(int key) {
        return Component.translatable("factory.miststar.plan."+Factories.PLANS.get(menu.value(key)-1).id());
    }

    private Component fuelHint(Factories.Line line) {
        if (menu.kind.equals(MachineGuide.HAND)) return grid("hand_hint");
        if (line.id().equals("solar") || menu.water()>0)
            return grid("water_hint",menu.water(),PowerTuning.waterCapacity(),PowerTuning.waterUse());
        if (PowerStation.renewable(line,menu.kind)) return grid("ambient");
        if (line.id().equals("fusion") || line.id().equals("fission")) return grid(line.id()+"_fuel");
        return grid(menu.kind.equals("generator")?"fuel_help":menu.kind+"_fuel");
    }

    @Override int portCount() { return 3; }
    @Override int portColor(int state) {
        if (state==2 || state==1 && !menu.generator) return FE;
        if (state==1 && !menu.tower() && PowerStation.renewable(menu.line(),menu.kind)) return super.portColor(0);
        return super.portColor(state);
    }

    @Override void portMark(GuiGraphics g,int x,int y,int width,int state) {
        if (portColor(state)!=FE) return;
        // 顶部箭头与实物一致，地热复用口另带橙色空桶条
        int cx=x+width/2;
        for (int i=0;i<3;i++) {
            int row=y+(state==2?2+i:4-i);
            g.fill(cx-1-i,row,cx+1+i,row+1,DARK);
        }
        if (menu.geothermal && state==2) g.fill(x+2,y+16,x+width-2,y+18,OUT);
    }
    @Override Component portLabel(int state) {
        if (state==0) return super.portLabel(state);
        if (state==2) return grid(menu.geothermal?"bucket_out":"output");
        if (menu.tower()) return grid("water");
        if (!menu.generator) return grid("input");
        return grid(PowerStation.renewable(menu.line(),menu.kind)?"inactive_input":"fuel");
    }
    @Override Component ironHint() { return grid("direct"); }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        var line=menu.line();
        Component tip=null;
        if (portsOpen() && isHovering(206,45,22,20,mx,my)) tip=label("front_help");
        else if (isHovering(8,61,160,24,mx,my)) tip=grid("stored",menu.energy(),GridPower.capacity(menu.tier,menu.generator));
        else if (menu.kind.equals(MachineGuide.HAND) && isHovering(9,20,120,13,mx,my)) tip=grid("hand_hint");
        else if ((menu.tower() || menu.water()>0) && isHovering(9,85,158,13,mx,my)) tip=fuelHint(line);
        else if (menu.paused() && isHovering(9,85,158,13,mx,my)) tip=grid("rebuild",station(17));
        else if (menu.generator && isHovering(9,85,158,13,mx,my)) tip=grid("actual",menu.output());
        else if (!line.id().isEmpty() && isHovering(40,20,menu.geothermal?70:90,39,mx,my))
            tip=grid("station_help",station(21),PowerStation.production(line,menu.kind,menu.tier),
                    PowerStation.rate(line,menu.tier),line.saving()+line.recovery());
        else if (menu.generator && isHovering(8,20,32,15,mx,my)) tip=fuelHint(line);
        else if (isHovering(44,32,menu.geothermal?66:84,25,mx,my)) tip=menu.generator?grid("actual",menu.output()):grid("portable");
        else if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            if (hoveredSlot.index==0) tip=fuelHint(line);
            if (hoveredSlot.index==1) tip=grid("charge_help");
            if (menu.geothermal && hoveredSlot.index==2) tip=grid("bucket_help");
        }
        if (tip!=null) g.renderTooltip(font,font.split(tip,179),mx,my);
        else renderTooltip(g,mx,my);
    }

    private void center(GuiGraphics g,Component text,int x,int y,int width,int color) {
        fit(g,text,x,y,width,color,true);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        var line=menu.line();
        boolean inlet=menu.getSlot(0).isActive();
        int left=inlet?(menu.geothermal?34:46):10;
        int right=menu.geothermal?110:130;
        int center=(left+right)/2;
        center(g,title,79,10,141,DARK);
        if (!line.id().isEmpty()) center(g,station(21),center,24,right-left-4,0xff00594e);
        if (menu.kind.equals(MachineGuide.HAND)) center(g,grid("hand"),center,24,right-left-4,0xff00594e);
        if (inlet) center(g,grid(menu.kind.equals("solar_generator")?"water":"fuel"),
                menu.geothermal?20:29,24,menu.geothermal?28:38,0xff00567a);
        if (menu.geothermal) center(g,grid("bucket"),124,24,28,0xff803600);
        center(g,grid("charge"),menu.geothermal?156:147,24,menu.geothermal?28:40,0xff155929);
        for (var slot:menu.slots) if (slot.isActive()) {
            well(g,slot.x,slot.y,slot.index==0?IN:slot.index==1?FE:menu.geothermal && slot.index==2?OUT:0);
            if (slot.index==1 && !slot.hasItem()) bolt(g,slot.x,slot.y);
        }
        g.fill(left,33,right,58,0xffededed);
        g.fill(left,33,right-1,57,0xff222d36);
        boolean running=menu.value(4)!=0;
        Component status=grid(menu.paused()?"paused":!running?"idle":menu.generator?"generating":"flow");
        center(g,status,center,36,right-left-6,running?0xff8df8df:0xffc6cccb);
        int max=GridPower.capacity(menu.tier,menu.generator);
        long percent=Math.min(100,100L*menu.energy()/max);
        center(g,Component.literal(menu.generator?PowerStation.production(line,menu.kind,menu.tier)+" FE/t":percent+"%"),
                center,47,right-left-6,0xffffdc7d);
        // 额定容量高于一百万时仍按精确读数绘制刻度
        g.fill(9,61,167,72,DARK);
        g.fill(10,62,166,71,0xff505356);
        int end=10+(int)Math.min(156,156L*menu.energy()/max);
        g.fill(10,62,end,71,0xff34bab6);
        g.fill(10,62,end,64,0xffa5fff7);
        for (int i=1;i<12;i++) g.fill(10+13*i,68,11+13*i,71,0x99000000);
        center(g,grid("stored",menu.energy(),max),88,75,160,DARK);
        if (menu.paused()) center(g,grid("rebuild",station(17)),88,87,160,0xff9e381a);
        else if (menu.condition()!=PowerStation.Condition.READY) center(g,menu.condition().label(),88,87,160,0xff9e381a);
        else if (menu.tower() || menu.water()>0)
            center(g,label("water",menu.water(),PowerTuning.waterCapacity()),88,87,160,0xff00567a);
        else if (PowerStation.renewable(line,menu.kind)) center(g,grid("actual",menu.output()),88,87,160,0xff00594e);
        else center(g,menu.generator?grid("heat",menu.heat()):grid("portable"),88,87,160,0xff4c5161);
        g.fill(8,98,168,99,0xff999999);
        g.drawString(font,playerInventoryTitle,8,103,DARK,false);
        g.pose().popPose();
    }
}
