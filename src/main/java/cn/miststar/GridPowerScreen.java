package cn.miststar;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class GridPowerScreen extends MachinePanel<GridPowerMenu> {
    private FactoryPlansScreen plans;
    private boolean planClick;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(GridPowerMenu.TYPE.get(),GridPowerScreen::new);
    }

    GridPowerScreen(GridPowerMenu menu,Inventory inv,Component title) {
        super(menu,inv,title,176,198,menu.tier,key->key==16?PowerStation.rate(menu.line(),menu.tier):menu.value(key));
    }

    @Override protected void init() {
        super.init();
        if (menu.generator) addRenderableWidget(Button.builder(Component.literal("?"),button->
                plans=new FactoryPlansScreen(this,"generator")).bounds(leftPos+152,topPos+5,16,14)
                .tooltip(Tooltip.create(Component.translatable("factory.miststar.plan.title"))).build());
    }

    public void closePlans() {
        plans=null;
        setDragging(false);
        setFocused(null);
    }

    public List<Rect2i> planAreas() {
        return plans==null?List.of():List.of(new Rect2i((width-304)/2,(height-220)/2,304,220));
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (plans!=null) {
            planClick=true;
            return plans.mouseClicked(x,y,button);
        }
        boolean result=super.mouseClicked(x,y,button);
        if (plans!=null) planClick=true;
        return result;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return plans!=null || planClick || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (plans==null && !planClick) return super.mouseReleased(x,y,button);
        planClick=false;
        return true;
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        return plans==null?super.mouseScrolled(x,y,horizontal,vertical):plans.mouseScrolled(x,y,horizontal,vertical);
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        return plans==null?super.keyPressed(key,scan,modifiers):plans.keyPressed(key,scan,modifiers);
    }

    private static Component grid(String key,Object... args) {
        return Component.translatable("menu.miststar.grid."+key,args);
    }

    private Component station(int key) {
        return Component.translatable("factory.miststar.plan."+Factories.PLANS.get(menu.value(key)-1).id());
    }

    @Override int portCount() { return 3; }
    @Override Component portLabel(int state) {
        return state==0?super.portLabel(state):grid(state==2?"output":menu.generator?"fuel":"input");
    }
    @Override Component ironHint() { return grid("direct"); }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        if (plans!=null) {
            hoveredSlot=null;
            plans.render(g,mx,my,partial);
            return;
        }
        super.render(g,mx,my,partial);
        var line=menu.line();
        Component tip=null;
        if (isHovering(206,45,22,20,mx,my)) tip=label("front_help");
        else if (isHovering(8,61,160,24,mx,my)) tip=grid("stored",menu.energy(),GridPower.capacity(menu.tier,menu.generator));
        else if (menu.paused() && isHovering(9,85,158,13,mx,my)) tip=grid("rebuild",station(17));
        else if (!line.id().isEmpty() && isHovering(46,20,84,39,mx,my))
            tip=grid("station_help",station(21),PowerStation.production(line,menu.tier),
                    PowerStation.rate(line,menu.tier),line.saving()+line.recovery());
        else if (isHovering(44,32,84,25,mx,my)) tip=menu.generator?grid("heat",menu.heat()):grid("portable");
        else if (line.id().equals("fusion") && isHovering(8,20,36,15,mx,my)) tip=grid("fusion_fuel");
        else if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            if (hoveredSlot.index==0) tip=grid(line.id().equals("fusion")?"fusion_fuel":"fuel_help");
            if (hoveredSlot.index==1) tip=grid("charge_help");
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
        center(g,title,menu.generator?79:88,10,menu.generator?140:160,DARK);
        if (!line.id().isEmpty()) center(g,station(21),88,24,80,0xff00594e);
        if (menu.generator) center(g,grid("fuel"),29,24,46,0xff00567a);
        center(g,grid("charge"),147,24,46,0xff803600);
        for (var slot:menu.slots) if (slot.isActive()) {
            well(g,slot.x,slot.y,slot.index==0?IN:slot.index==1?OUT:0);
            if (slot.index==1 && !slot.hasItem()) bolt(g,slot.x,slot.y);
        }
        int left=menu.generator?46:10;
        g.fill(left,33,130,58,0xffededed);
        g.fill(left,33,129,57,0xff222d36);
        int center=(left+130)/2;
        boolean running=menu.value(4)!=0;
        Component status=grid(menu.paused()?"paused":!running?"idle":menu.generator?"generating":"flow");
        center(g,status,center,36,124-left,running?0xff8df8df:0xffc6cccb);
        int max=GridPower.capacity(menu.tier,menu.generator);
        int percent=(int)(100L*menu.energy()/max);
        center(g,Component.literal(menu.generator?PowerStation.production(line,menu.tier)+" FE/t":percent+"%"),
                center,47,124-left,0xffffdc7d);
        // 额定容量高于一百万时仍按精确读数绘制刻度
        g.fill(9,61,167,72,DARK);
        g.fill(10,62,166,71,0xff505356);
        int end=10+(int)(156L*menu.energy()/max);
        g.fill(10,62,end,71,0xff34bab6);
        g.fill(10,62,end,64,0xffa5fff7);
        for (int i=1;i<12;i++) g.fill(10+13*i,68,11+13*i,71,0x99000000);
        center(g,grid("stored",menu.energy(),max),88,75,160,DARK);
        if (menu.paused()) center(g,grid("rebuild",station(17)),88,87,160,0xff9e381a);
        else center(g,menu.generator?grid("heat",menu.heat()):grid("portable"),88,87,160,0xff4c5161);
        g.fill(8,98,168,99,0xff999999);
        g.drawString(font,playerInventoryTitle,8,103,DARK,false);
        g.pose().popPose();
    }
}
