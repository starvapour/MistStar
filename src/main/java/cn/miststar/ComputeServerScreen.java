package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class ComputeServerScreen extends MachinePanel<ComputeServerMenu> {
    private static final int PURPLE=0xffc08fff;
    private static final int WATER_X=21,STEAM_X=135,TOP=25;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(ComputeServerMenu.TYPE.get(),ComputeServerScreen::new);
    }

    ComputeServerScreen(ComputeServerMenu menu,Inventory inv,Component title) {
        super(menu,inv,title,176,209,menu.tier,menu::panelValue);
    }

    @Override MachinePortState portOptions() {
        return menu.cooling()?MachinePortState.FULL_COMPUTE:MachinePortState.SERVER;
    }
    @Override boolean transferAvailable(int id) { return menu.cooling(); }
    @Override Component transferLabel(int id) {
        return id==7?Component.translatable("menu.miststar.grid.pull_water"):ComputeServer.label("push_steam");
    }
    @Override Component portLabel(int state) {
        return switch (state) {
            case 1 -> Component.translatable("menu.miststar.grid.water");
            case 2 -> Component.translatable("menu.miststar.grid.steam_out");
            default -> super.portLabel(state);
        };
    }
    @Override boolean portAvailable(int index) { return menu.value(9+index)>=0; }
    @Override Component portHint() { return menu.cooling()?null:ComputeServer.label("outward"); }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        Component tip=null;
        if (overGauge(8,TOP,mx,my))
            tip=Component.translatable("menu.miststar.grid.stored",menu.energy(),menu.capacity()).append("\n")
                    .append(Component.translatable("stats.miststar.transfer",menu.value(16)));
        else if (menu.cooling() && (isHovering(WATER_X,TOP,TANK_W,HEIGHT,mx,my)
                || isHovering(STEAM_X,TOP,TANK_W,HEIGHT,mx,my))) {
            boolean inlet=isHovering(WATER_X,TOP,TANK_W,HEIGHT,mx,my);
            var sample=new FluidStack(inlet?Fluids.WATER:ReactorGases.steam(),1);
            tip=Component.translatable(inlet?"machine.miststar.reservoir_in":"machine.miststar.reservoir_out",
                    sample.getHoverName(),inlet?menu.water():menu.steam(),menu.coolantCapacity())
                    .append("\n").append(Component.translatable("stats.miststar.fluid",menu.coolantRate()))
                    .append("\n").append(ComputeServer.label("cooling_hint"));
        } else if (hoveredSlot!=null && hoveredSlot.index>=ComputeServerMenu.FIRST_CHIP) {
            if (!hoveredSlot.hasItem()) tip=ComputeServer.label("chip_hint",ComputeServer.chipName(menu.tier));
        } else if (overGauge(160,TOP,mx,my) || isHovering(displayX(),TOP,176-2*displayX(),HEIGHT,mx,my)) {
            tip=ComputeServer.label("load",menu.flow(),menu.limit()).append("\n")
                    .append(ComputeServer.label("maximum",menu.cost())).append("\n")
                    .append(ComputeServer.label(menu.chipSlots==0?"cabinet_help":"local_chips"));
        } else if (isHovering(8,81,160,22,mx,my))
            tip=ComputeServer.label("instant");
        else if (portsOpen() && isHovering(206,45,22,20,mx,my)) tip=label("front_help");
        if (tip!=null) g.renderTooltip(font,font.split(tip,180),mx,my);
        else renderTooltip(g,mx,my);
    }

    private int displayX() { return menu.cooling()?46:21; }

    private void channel(GuiGraphics g,int x,String key,int color) {
        g.fill(x,83,x+7,90,DARK);
        g.fill(x+1,84,x+6,89,color);
        fit(g,ComputeServer.label(key),x+9,82,29,DARK,false);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        fit(g,title,headerX()/2,8,headerX()-16,DARK,true);
        for (var slot:menu.slots) if (slot.index<ComputeServerMenu.FIRST_CHIP) well(g,slot.x,slot.y,0);
        meter(g,8,TOP,menu.energy(),menu.capacity(),CHARGE,FE);
        meter(g,160,TOP,menu.flow(),menu.limit(),0xff865ac0,PURPLE);
        if (menu.cooling()) {
            tank(g,WATER_X,TOP,new FluidStack(Fluids.WATER,1),menu.water(),menu.coolantCapacity(),0xff3f76e4,IN);
            var steam=ReactorGases.steam();
            tank(g,STEAM_X,TOP,new FluidStack(steam,1),menu.steam(),menu.coolantCapacity(),ReactorGases.tint(steam),OUT);
            channel(g,8,"power",FE);
            channel(g,48,"water",IN);
            channel(g,88,"steam",OUT);
            channel(g,128,"network",PURPLE);
        } else fit(g,ComputeServer.label("ports"),88,82,160,0xff483277,true);
        int left=displayX(),width=176-2*left;
        g.fill(left,TOP,left+width,TOP+HEIGHT,0xffededed);
        g.fill(left,TOP,left+width-1,TOP+HEIGHT-1,0xff202533);
        var shape=menu.shape();
        fit(g,shape.title(),88,28,width-8,0xffc4d9e9,true);
        boolean empty=menu.chipSlots>0;
        if (menu.chipSlots==0)
            g.renderFakeItem(MachineGuide.item(ComputeServer.ids().get(menu.tier)).getDefaultInstance(),80,42);
        for (int i=0;i<menu.chipSlots;i++) {
            var slot=menu.getSlot(ComputeServerMenu.FIRST_CHIP+i);
            g.fill(slot.x-2,slot.y-2,slot.x+18,slot.y+18,PURPLE);
            well(g,slot.x,slot.y,0);
            if (slot.hasItem()) empty=false;
        }
        boolean active=menu.flow()>0;
        var blocker=menu.limit()==0?ComputeServer.label("no_chip"):empty?ComputeServer.label("empty_rack")
                :active?null:Inspect.serverBlocker(menu.energy(),menu.water(),menu.steam(),menu.cooling()?menu.coolantCapacity():0);
        fit(g,blocker!=null?blocker:ComputeServer.label(active?"running":"idle"),
                88,62,width-8,blocker!=null?0xffff957a:active?0xff92f6d2:0xffc6cccb,true);
        g.fill(8,102,168,103,0xff999999);
        g.drawString(font,playerInventoryTitle,8,113,DARK,false);
        g.pose().popPose();
    }
}
