package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import static cn.miststar.RocketMenu.*;

final class RocketScreen extends MachinePanel<RocketMenu> {
    private static final int BODY=234,CHECK_X=165;
    private static final int LIGHT=0xffe6f8fb,SOFT=0xffadc9da,
            MINT=0xff6ee7c7,INK=0xff081722,EDGE=0xff46667b;
    private Button launch;
    private int launchAction=ASSEMBLE;

    static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event)->event.register(Rocket.MENU.get(),RocketScreen::new));
        bus.addListener((EntityRenderersEvent.RegisterRenderers event)->event.registerEntityRenderer(Spaceflight.Seat.TYPE.get(),LanderView::new));
    }

    private RocketScreen(RocketMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,BODY,214,4,menu::panelValue);
    }

    @Override MachinePortState portOptions() { return RocketPorts.options(menu.pad); }
    @Override void faceControls(int x) {
        control(9,x+17,78,22);
        control(10,x+65,78,22);
        control(11,x+17,55,22);
        control(12,x+65,55,22);
        control(13,x+41,32,22);
    }
    @Override Component fixedFaceLabel() { return Rocket.text("controls"); }
    @Override Component faceLabel(int id) {
        return id==9 || id==10?Rocket.text(id==9?"front_left":"front_right"):super.faceLabel(id);
    }
    @Override boolean portAvailable(int index) { return menu.value(RocketMenu.PORT+index)>=0; }
    @Override boolean transferAvailable(int id) { return false; }
    @Override Component portHint() {
        return portAvailable(0)?label("passive"):Rocket.text("status."+RocketCore.INCOMPLETE);
    }
    @Override int demand() { return RocketCore.demand(menu.kind); }
    @Override int received() { return menu.value(RECEIVED); }

    private Button button(int type,int x,int y,int width,Component label) {
        return addRenderableWidget(Button.builder(label,b->send(type))
                .bounds(leftPos+x,topPos+y,width,17).build());
    }

    @Override protected void init() {
        super.init();
        button(CHECK,CHECK_X,4,tabX()-CHECK_X-4,Rocket.text("check_button"));
        if (menu.pad) launch=addRenderableWidget(Button.builder(Rocket.text("assemble"),b->send(launchAction))
                .bounds(leftPos+135,topPos+98,89,17).build());
        else {
            button(PREV,29,21,18,Component.literal("<"));
            button(NEXT,203,21,18,Component.literal(">"));
        }
    }

    private void panel(GuiGraphics g,int x,int y,int w,int h,int border,int fill) {
        g.fill(x,y,x+w,y+h,border);
        g.fill(x+1,y+1,x+w-1,y+h-1,fill);
    }

    private void line(GuiGraphics g,Component text,int x,int y,int max,int color) {
        String value=text.getString();
        if (font.width(value)>max) value=font.plainSubstrByWidth(value,max-7)+"…";
        g.drawString(font,value,x,y,color,false);
    }

    private List<ItemStack> bill() {
        if (!menu.pad) return Rocket.recipes(menu.name).get(menu.value(SELECTION)).inputs();
        var result=new ArrayList<ItemStack>();
        for (int i=menu.value(STAGE);i<RocketPlan.STAGES.size();i++) {
            var item=Rocket.get(RocketPlan.STAGES.get(i));
            if (!result.isEmpty() && result.getLast().is(item)) result.getLast().grow(1);
            else result.add(new ItemStack(item));
        }
        return result;
    }

    private ItemStack ghost(int index,List<ItemStack> inputs) {
        if (index==6) return menu.pad?new ItemStack(Miststar.TOWEL.get()):Rocket.recipes(menu.name).get(menu.value(SELECTION)).result();
        int pos=0;
        for (int i=0;i<index;i++) if (!menu.slots.get(i).hasItem()) pos++;
        for (var ingredient:inputs) {
            int count=ingredient.getCount();
            boolean present=false;
            for (int i=0;i<6;i++) {
                var stack=menu.slots.get(i).getItem();
                if (stack.is(ingredient.getItem())) {
                    count-=stack.getCount();
                    present=true;
                }
            }
            if (!present && count>0 && pos--==0) return ingredient.copyWithCount(count);
        }
        return ItemStack.EMPTY;
    }

    private void gauge(GuiGraphics g,int x,int current,int capacity,String liquid) {
        var medium=ProcessFluids.get(liquid);
        MachinePanel.tank(g,x,34,new FluidStack(medium,1),current,capacity,ProcessFluids.tint(medium),MachinePanel.IN);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        panel(g,0,0,BODY,imageHeight,INK,0xff203747);
        panel(g,2,2,BODY-4,imageHeight-4,EDGE,0xff132635);
        g.fill(9,8,12,17,MINT);
        fit(g,title,17,8,CHECK_X-21,LIGHT,false);
        g.fill(9,118,225,119,EDGE);
        MachinePanel.meter(g,12,34,menu.energy(),RocketCore.ENERGY,MachinePanel.CHARGE,MachinePanel.FE);
        if (menu.pad) {
            gauge(g,179,menu.value(HYDROGEN),RocketCore.HYDROGEN,"liquid_hydrogen");
            gauge(g,203,menu.value(OXYGEN),RocketCore.OXYGEN,"liquid_oxygen");
            String route=RocketCore.destination(menu.slots.get(6).getItem());
            Component navigation=route.isEmpty()?Rocket.text("insert_towel"):Component.translatable(
                    "atlas.miststar.lunar_"+Transit.MOONS.get(route).location().getPath());
            line(g,navigation,28,24,133,MINT);
            int stage=menu.value(STAGE);
            for (int i=0;i<7;i++) {
                int x=29+i*18;
                g.fill(x,88,x+16,91,i<stage?MINT:i==stage?LIGHT:EDGE);
            }
        } else {
            var recipe=Rocket.recipes(menu.name).get(menu.value(SELECTION));
            line(g,recipe.result().getHoverName(),51,25,150,MINT);
            line(g,Rocket.text("page",menu.value(SELECTION)+1,Rocket.recipes(menu.name).size()),169,45,52,LIGHT);
            line(g,Rocket.text("duration",recipe.ticks()/20),169,60,52,SOFT);
        }
        var inputs=bill();
        for (int i=0;i<menu.slots.size();i++) {
            var slot=menu.slots.get(i);
            int color=i>=7?0:i<6?MachinePanel.IN:menu.pad?MINT:MachinePanel.OUT;
            MachinePanel.well(g,slot.x,slot.y,color);
            if (i<7 && !slot.hasItem()) {
                var ghost=ghost(i,inputs);
                if (ghost.isEmpty()) continue;
                g.renderFakeItem(ghost,slot.x,slot.y);
                g.pose().pushPose();
                g.pose().translate(0,0,170);
                g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0x9a0b1921);
                g.pose().popPose();
                g.renderItemDecorations(font,ghost,slot.x,slot.y);
            }
        }
        panel(g,94,55,34,8,EDGE,INK);
        g.fill(96,57,96+menu.progress(30),61,MINT);
        int phase=menu.value(PHASE);
        line(g,Rocket.text("status."+phase),11,102,menu.pad?120:208,
                phase==RocketCore.WORK || phase==RocketCore.READY || phase==RocketCore.FLYING?MINT:SOFT);
        g.pose().popPose();
    }

    @Override public void render(GuiGraphics g,int x,int y,float tick) {
        if (launch!=null && menu.value(STAGE)<RocketPlan.STAGES.size()) {
            launchAction=ASSEMBLE;
            boolean assembling=menu.value(ASSEMBLING)!=0;
            launch.active=!assembling && menu.value(PHASE)==RocketCore.AWAITING && menu.value(FLIGHT)<0;
            launch.setMessage(Rocket.text(assembling?"assembling":"assemble"));
        } else if (launch!=null) {
            launchAction=BOARD;
            boolean boarding=menu.value(PREPARED)!=0;
            launch.active=menu.value(PHASE)==RocketCore.READY && menu.value(FLIGHT)<0
                    && RocketCore.withinBoardingRange(minecraft.player,menu.pos);
            launch.setMessage(boarding?Rocket.text("join",menu.value(CREW)):Rocket.text("launch"));
        }
        super.render(g,x,y,tick);
        renderTooltip(g,x,y);
        int dx=x-leftPos,dy=y-topPos;
        if (launch!=null && launch.isHovered() && launchAction==ASSEMBLE) {
            g.renderTooltip(font,font.split(Rocket.text("assemble_hint"),184),x,y);
        } else if (launch!=null && launch.isHovered()) {
            var route=RocketCore.destination(menu.slots.get(6).getItem());
            var tip=!RocketCore.withinBoardingRange(minecraft.player,menu.pos)
                    ?Rocket.text("boarding_range",RocketCore.BOARDING_RANGE)
                    :route.isEmpty()?Rocket.text("insert_towel"):RocketCore.safety(minecraft.player,route);
            g.renderTooltip(font,font.split(tip.copy().append("\n").append(Rocket.text("prepared")),184),x,y);
        } else if (hoveredSlot!=null && hoveredSlot.index<7 && !hoveredSlot.hasItem()) {
            var hint=ghost(hoveredSlot.index,bill());
            if (hoveredSlot.index==6 && menu.pad) g.renderTooltip(font,Rocket.text("insert_towel"),x,y);
            else if (!hint.isEmpty()) g.renderTooltip(font,hint,x,y);
        } else if (portsOpen() && isHovering(BODY+30,fixedFaceY(),22,20,x,y)) {
            g.renderTooltip(font,font.split(Rocket.text("controls_help"),180),x,y);
        } else if (overGauge(12,34,x,y)) {
            var tip=Rocket.text("energy",menu.energy(),RocketCore.ENERGY).copy().append("\n")
                    .append(Rocket.text("demand",RocketCore.draw(menu.kind),demand()));
            g.renderTooltip(font,font.split(tip,184),x,y);
        } else if (menu.pad && dy>=34 && dy<84 && dx>=179 && dx<223) {
            boolean hydrogen=dx<202;
            g.renderTooltip(font,Rocket.text(hydrogen?"hydrogen":"oxygen",menu.value(hydrogen?HYDROGEN:OXYGEN),
                    hydrogen?RocketCore.HYDROGEN:RocketCore.OXYGEN),x,y);
        } else if (dx>=28 && dx<=155 && dy>=85 && dy<=96 && menu.pad) {
            int index=Math.min(6,Math.max(0,(dx-29)/18));
            g.renderTooltip(font,new ItemStack(Rocket.get(RocketPlan.STAGES.get(index))),x,y);
        } else if (dx>=93 && dx<=130 && dy>=51 && dy<=68) {
            var rows=new ArrayList<Component>();
            rows.add(Rocket.text("progress",menu.value(PROGRESS),menu.value(TOTAL)));
            for (var stack:bill()) rows.add(Rocket.text("ingredient",stack.getHoverName(),stack.getCount()));
            g.renderComponentTooltip(font,rows,x,y);
        } else if (dx>=10 && dx<=132 && dy>=97 && dy<=115) {
            g.renderTooltip(font,Rocket.text("status."+menu.value(PHASE)),x,y);
        }
    }
}
