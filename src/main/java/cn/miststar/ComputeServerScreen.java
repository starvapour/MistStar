package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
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

    @Override protected void init() {
        super.init();
        discard(ComputeServerMenu.DISCARD,()->WATER_X+(TANK_W-14)/2,()->TOP+HEIGHT+3,menu::cooling,menu::water,
                ()->new FluidStack(menu.medium(true).fluid(true),1).getHoverName());
    }

    @Override void send(int id) {
        super.send(id==ComputeServerMenu.DISCARD?id+menu.medium(true).ordinal():id);
    }

    @Override MachinePortState portOptions() {
        return menu.cooling()?MachinePortState.FULL_COMPUTE:MachinePortState.SERVER;
    }
    @Override boolean transferAvailable(int id) { return menu.cooling(); }
    @Override Component transferLabel(int id) {
        if (menu.tier>=4) return ComputeServer.label(id==7?"pull_coolant":"push_gas");
        return id==7?Component.translatable("menu.miststar.grid.pull_water"):ComputeServer.label("push_steam");
    }
    @Override Component portLabel(int state) {
        if (menu.tier>=4 && (state==1 || state==2)) return ComputeServer.label(state==1?"coolant_in":"gas_out");
        return switch (state) {
            case 1 -> Component.translatable("menu.miststar.grid.water");
            case 2 -> Component.translatable("menu.miststar.grid.steam_out");
            default -> super.portLabel(state);
        };
    }
    @Override boolean portAvailable(int index) { return menu.value(9+index)>=0; }
    @Override Component portHint() { return menu.cooling()?null:ComputeServer.label("outward"); }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (menu.cooling() && (button==0 || button==1) && PhaseTank.valid(menu.getCarried())) {
            boolean inlet=isHovering(WATER_X,TOP,TANK_W,HEIGHT,x,y);
            if (inlet || isHovering(STEAM_X,TOP,TANK_W,HEIGHT,x,y)) {
                captureControl(button);
                send(!inlet?ComputeServerMenu.GAS:button==0?ComputeServerMenu.FILL:ComputeServerMenu.RECOVER);
                return true;
            }
        }
        return super.mouseClicked(x,y,button);
    }

    private Component cryogenicHint() {
        return ComputeServer.label(menu.tier==5?"cryogenic_vein":"cryogenic_super")
                .append("\n").append(ComputeServer.label("flush"));
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        Component tip=null;
        if (overGauge(8,TOP,mx,my))
            tip=Component.translatable("menu.miststar.grid.stored",menu.energy(),menu.capacity()).append("\n")
                    .append(Component.translatable("stats.miststar.transfer",menu.value(16)));
        else if (menu.cooling() && (isHovering(WATER_X,TOP,TANK_W,HEIGHT,mx,my)
                || isHovering(STEAM_X,TOP,TANK_W,HEIGHT,mx,my))) {
            boolean inlet=isHovering(WATER_X,TOP,TANK_W,HEIGHT,mx,my);
            var medium=menu.medium(inlet);
            var sample=new FluidStack(medium.fluid(inlet),1);
            tip=Component.translatable(inlet?"machine.miststar.reservoir_in":"machine.miststar.reservoir_out",
                    sample.getHoverName(),inlet?menu.water():menu.steam(),menu.coolantCapacity())
                    .append("\n").append(Component.translatable("stats.miststar.fluid",menu.coolantRate()))
                    .append("\n").append(ComputeServer.label(inlet?"decant":"recover"))
                    .append("\n").append(medium==ComputeServer.Coolant.WATER?ComputeServer.label("cooling_hint")
                            :ComputeServer.label("exchange",medium.heat,new FluidStack(medium.fluid(false),1).getHoverName()))
                    .append(menu.tier>=4?Component.literal("\n").append(cryogenicHint()):Component.empty());
        } else if (hoveredSlot!=null && hoveredSlot.index==menu.magnetSlot) {
            if (!hoveredSlot.hasItem()) tip=ComputeServer.label("magnet_hint");
        } else if (hoveredSlot!=null && hoveredSlot.index>=ComputeServerMenu.FIRST_CHIP) {
            if (!hoveredSlot.hasItem()) tip=ComputeServer.label("chip_hint",ComputeServer.chipName(menu.tier));
        } else if (overGauge(160,TOP,mx,my) || isHovering(displayX(),TOP,176-2*displayX(),HEIGHT,mx,my)) {
            tip=ComputeServer.label("load",menu.flow(),menu.limit()).append("\n")
                    .append(ComputeServer.label("maximum",menu.cost())).append("\n")
                    .append(ComputeServer.label(menu.chipSlots==0?"cabinet_help":"local_chips"));
        } else if (menu.magnetVisible() && isHovering(8,94,105,18,mx,my))
            tip=ComputeServer.label("magnet_hint");
        else if (menu.cooling() && menu.tier>=4 && isHovering(8,94,160,18,mx,my))
            tip=cryogenicHint();
        else if (menu.cooling()?isHovering(42,81,126,12,mx,my):isHovering(8,81,160,12,mx,my))
            tip=ComputeServer.label("instant");
        else if (portsOpen() && isHovering(206,45,22,20,mx,my)) tip=label("front_help");
        if (tip!=null) g.renderTooltip(font,font.split(tip,180),mx,my);
        else renderTooltip(g,mx,my);
    }

    private int displayX() { return menu.cooling()?46:21; }

    private void channel(GuiGraphics g,int x,int width,String key,int color) {
        g.fill(x,83,x+7,90,DARK);
        g.fill(x+1,84,x+6,89,color);
        fit(g,ComputeServer.label(key),x+9,82,width-11,DARK,false);
    }

    @Override public Component getTitle() {
        return menu.cooling()?formedTitle(menu.shape().title()):title;
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        fit(g,getTitle(),headerX()/2,8,headerX()-16,DARK,true);
        for (var slot:menu.slots) if (slot.index<ComputeServerMenu.FIRST_CHIP) well(g,slot.x,slot.y,0);
        meter(g,8,TOP,menu.energy(),menu.capacity(),CHARGE,FE);
        meter(g,160,TOP,menu.flow(),menu.limit(),0xff865ac0,PURPLE);
        if (menu.cooling()) {
            var fluid=menu.medium(true).fluid(true);
            int tint=fluid instanceof ProcessFluids.Cryogen cold?cold.tint:0xff3f76e4;
            tank(g,WATER_X,TOP,new FluidStack(fluid,1),menu.water(),menu.coolantCapacity(),tint,IN);
            var steam=menu.medium(false).fluid(false);
            tank(g,STEAM_X,TOP,new FluidStack(steam,1),menu.steam(),menu.coolantCapacity(),ReactorGases.tint(steam),OUT);
            channel(g,42,30,"power",FE);
            channel(g,72,30,menu.tier>=4?"liquid":"water",IN);
            channel(g,102,30,menu.tier>=4?"gas":"steam",OUT);
            channel(g,132,38,"network",PURPLE);
        } else fit(g,ComputeServer.label("ports"),88,82,160,0xff483277,true);
        int left=displayX(),width=176-2*left;
        g.fill(left,TOP,left+width,TOP+HEIGHT,0xffededed);
        g.fill(left,TOP,left+width-1,TOP+HEIGHT-1,0xff202533);
        fit(g,menu.cooling()?Component.translatable("part.miststar.compute_chip"):menu.shape().title(),88,28,width-8,0xffc4d9e9,true);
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
        var blocker=menu.mixed()?ComputeServer.label("mixed"):menu.limit()==0?ComputeServer.label("no_chip")
                :empty?ComputeServer.label("empty_rack"):active?null:Inspect.serverBlocker(menu.energy(),menu.water(),
                        menu.steam(),menu.cooling()?menu.coolantCapacity():0,menu.tier>=4,false);
        fit(g,blocker!=null?blocker:ComputeServer.label(active?"running":"idle"),
                88,62,width-8,blocker!=null?0xffff957a:active?0xff92f6d2:0xffc6cccb,true);
        if (menu.magnetVisible()) {
            well(g,9,95,PURPLE);
            fit(g,ComputeServer.label(menu.value(31)!=0?"magnet":"unplug"),30,99,77,DARK,false);
        }
        if (menu.cooling() && menu.tier>=4) {
            if (!menu.magnetVisible()) fit(g,ComputeServer.label(menu.mixed()?"flush_short":
                    menu.shape()==ComputeServer.Shape.CENTER && menu.tier==5
                    ?menu.enhanced()?"magnet_on":"magnet_at":"coolant_in"),8,99,102,DARK,false);
            if (!menu.mixed()) fit(g,ComputeServer.label("boost",menu.bonus()),140,99,55,0xff214d89,true);
        }
        g.drawString(font,playerInventoryTitle,8,115,DARK,false);
        g.pose().popPose();
    }
}
