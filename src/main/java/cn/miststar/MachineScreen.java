package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MachineScreen extends MachinePanel<MachineMenu> {
    private static final Item[] ROCK={Items.COBBLESTONE,Items.STONE,Items.OBSIDIAN};
    private static final Item[] FILL={Items.WATER_BUCKET,Items.BUCKET};
    private static final Item[] ICE={Items.ICE,Items.SNOW_BLOCK,Items.SNOWBALL,Items.POWDER_SNOW_BUCKET,Items.PACKED_ICE};
    private Slot sampleSlot;
    private ItemStack sample=ItemStack.EMPTY;

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(MachineMenu.TYPE.get(),MachineScreen::new);
    }

    private MachineScreen(MachineMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,menu.bodyWidth,menu.height,menu.tier,menu::value);
    }
    @Override int tabX() { return menu.hasMarker()?menu.bodyWidth-48:super.tabX(); }
    @Override MachinePortState portOptions() {
        return menu.portOptions.withCompute(menu.value(MachineMenu.COMPUTE_DEMAND)>0);
    }
    @Override int demand() { return menu.value(MachineMenu.COMPUTE_DEMAND); }
    @Override int received() { return menu.value(MachineMenu.COMPUTE_RECEIVED); }

    @Override protected void init() {
        super.init();
        sampleSlot=null;
        sample=ItemStack.EMPTY;
        if (menu.hasMarker()) control(15,103,85,126);
        if (menu.freezer) {
            for (int i=0;i<ICE.length;i++) mode(i,56+25*i,85,ICE[i],Component.translatable("machine.miststar.mode."+i));
            discard(MachineMenu.DISCARD_EXTRA,()->30,()->78,()->!menu.cooling(),()->menu.value(4),
                    ()->new FluidStack(Fluids.WATER,1).getHoverName());
        }
        if (menu.rockFormer) {
            discard(MachineMenu.DISCARD,()->ROCK_X[0]+3,()->90,()->true,()->menu.value(18),()->cellMedium(0).getHoverName());
            discard(MachineMenu.DISCARD_EXTRA,()->ROCK_X[1]+3,()->90,()->true,()->menu.value(20),()->cellMedium(1).getHoverName());
        } else if (menu.fluidIn) discard(MachineMenu.DISCARD,()->menu.electrolyzer?51:30,()->menu.electrolyzer?89:78,
                ()->menu.electrolyzer || fluidVisible(true),()->menu.value(18),()->menu.fluid(true).getHoverName());
        if (menu.kind.equals("rock_former") || menu.kind.equals("filler")) {
            var icons=menu.kind.equals("filler")?FILL:ROCK;
            for (int i=0;i<icons.length;i++) mode(i,130+25*i,107,icons[i],label(menu.kind+"."+i));
        }
    }

    // JEI 与背包共用一个标记区域，标记不占用容器槽
    public Rect2i markArea() { return new Rect2i(leftPos+147,topPos+6,20,20); }
    public boolean canMark(ItemStack stack) { return menu.value(0)==0 && menu.canMark(stack); }
    public void mark(ItemStack stack) {
        if (canMark(stack)) send(MachineMenu.MARK+Item.getId(stack.getItem()));
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (menu.hasMarker() && (button==0 || button==1)) {
            if (markArea().contains((int)x,(int)y)) {
                captureControl(button);
                if (button==0) mark(menu.getCarried());
                else if (menu.value(0)==0 && menu.value(14)>=0) send(MachineMenu.CLEAR);
                return true;
            }
            if (button==0 && !hasShiftDown() && menu.getCarried().isEmpty())
                for (var slot:menu.slots) {
                    if (slot.index<4 || slot.index>=MachineMenu.SECONDARY || !isHovering(slot.x,slot.y,16,16,x,y) || !canMark(slot.getItem())) continue;
                    sampleSlot=slot;
                    sample=slot.getItem().copyWithCount(1);
                    return true;
                }
        }
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return sampleSlot!=null || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (button!=0 || sampleSlot==null) return super.mouseReleased(x,y,button);
        if (markArea().contains((int)x,(int)y) || isHovering(sampleSlot.x,sampleSlot.y,16,16,x,y)) mark(sample);
        sampleSlot=null;
        sample=ItemStack.EMPTY;
        return true;
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        if (sampleSlot!=null) {
            g.pose().pushPose();
            g.pose().translate(0,0,300);
            g.renderItem(sample,mx-8,my-8);
            g.pose().popPose();
            return;
        }
        Component tip=null;
        if (menu.hasMarker() && markArea().contains(mx,my)) {
            var recipe=menu.locked();
            if (menu.value(0)>0) tip=label("busy");
            else if (menu.value(14)<0) tip=label("mark_help");
            else tip=recipe==null?label("missing"):label("marked",recipe.output().getHoverName());
        } else if (menu.tier>=2 && overGauge(10,23,mx,my))
            tip=computeTip(label("charge",menu.energy(),menu.energyCapacity(),menu.value(16)));
        else if (menu.stoneFuel && isHovering(7,26,23,46,mx,my)) tip=label("burn",menu.value(MachineMenu.BURN_TIME));
        else if (menu.freezer && !menu.cooling() && isHovering(22,23,TANK_W,HEIGHT,mx,my))
            tip=label("water",menu.value(4),menu.fluidCapacity());
        else if (menu.paired() && pairHover(1,mx,my)) tip=fluidTip(menu.secondaryFluid(),false);
        else if (menu.paired() && pairHover(0,mx,my)) tip=fluidTip(menu.fluid(false),false);
        else if (fluidVisible(true) && fluidHover(true,mx,my)) tip=fluidTip(menu.fluid(true),true);
        else if (!menu.paired() && fluidVisible(false) && fluidHover(false,mx,my)) tip=fluidTip(menu.fluid(false),false);
        else if (isHovering(arrow(),42,31,19,mx,my)) tip=label("progress",menu.value(0),menu.value(1));
        else if (portsOpen() && isHovering(menu.bodyWidth+30,45,22,20,mx,my)) tip=label("front_help");
        else if (menu.partCount>0 && isHovering(partLabelX(),78,partLabelWidth(),16,mx,my))
            tip=partsTip();
        else if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            int slot=hoveredSlot.index;
            if (slot==3) tip=label(menu.stoneFuel?"fuel_help":"supply");
            else if (slot>=MachineMenu.PART) tip=label("part_slot",menu.parts.required(menu.line(),slot-MachineMenu.PART));
            else if (slot>=MachineMenu.SECONDARY) tip=label("extra");
            else if (slot==0 && menu.freezer && menu.value(5)<4) tip=label("bucket");
            else if (slot<3 && menu.hasMarker()) {
                var preview=preview(menu.locked(),slot);
                if (!preview.isEmpty()) tip=label("quantity",preview.getHoverName(),preview.getCount());
            }
        }
        if (tip==null && (menu.electrolyzer || menu.rockFormer)) tip=cellTip(mx,my);
        if (tip==null) renderTooltip(g,mx,my);
        else g.renderTooltip(font,font.split(tip,184),mx,my);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        fit(g,getTitle(),8,11,menu.tier>=2?headerX()-12:menu.bodyWidth-16,DARK,false);
        var recipe=menu.locked();
        if (menu.hasMarker()) {
            int color=markArea().contains(mx,my) || sampleSlot!=null?0xfffff2b9:0xffffcc57;
            well(g,149,8,color);
            if (recipe!=null) g.renderItem(recipe.output(),149,8);
            else if (menu.value(14)>=0) g.drawString(font,"?",155,12,0xffffd8a6,true);
            else {
                g.fill(156,11,158,21,color);
                g.fill(152,15,162,17,color);
            }
        }
        if (!menu.electrolyzer) {
            if (menu.inputs>0) fit(g,label("input"),wide()?67:63,29,48,0xff00567a,true);
            else if (!menu.rockFormer) fit(g,label("intake"),67,46,50,0xff00567a,true);
            fit(g,label("output"),menu.sawmill?165:wide()?161:142,29,46,0xff803600,true);
        }
        int supply=menu.stoneFuel?IN:FE;
        for (var slot:menu.slots) {
            if (!slot.isActive()) continue;
            int i=slot.index;
            if (i>=MachineMenu.PART) {
                well(g,slot.x,slot.y,PART_EDGE);
                if (!slot.hasItem()) {
                    g.fill(slot.x+7,slot.y+3,slot.x+9,slot.y+13,0xff585858);
                    g.fill(slot.x+3,slot.y+7,slot.x+13,slot.y+9,0xff585858);
                }
                continue;
            }
            well(g,slot.x,slot.y,i<2?(menu.rockFormer?OUT:IN):i==2 || i>=MachineMenu.SECONDARY?OUT:i==3?supply:0);
            if (slot.hasItem()) continue;
            if (i==3 && !menu.stoneFuel) bolt(g,slot.x,slot.y);
            if (i<3 && recipe!=null) {
                var hint=preview(recipe,i);
                if (hint.isEmpty()) continue;
                g.renderItem(hint,slot.x,slot.y);
                g.fill(slot.x,slot.y,slot.x+16,slot.y+16,170,0x958b8b8b);
                g.renderItemDecorations(font,hint,slot.x,slot.y);
            }
        }
        progress(g);
        if (menu.tier>=2) electric(g);
        else if (menu.stoneFuel) fuel(g);
        else manual(g);
        if (menu.electrolyzer || menu.rockFormer) cells(g);
        else {
            if (fluidVisible(true)) fluid(g,true);
            if (menu.paired()) {
                paired(g,0,menu.fluid(false));
                paired(g,1,menu.secondaryFluid());
            } else if (fluidVisible(false)) fluid(g,false);
        }
        g.fill(8,imageHeight-100,menu.bodyWidth-8,imageHeight-99,0xff999999);
        int inventoryX=(menu.bodyWidth-160)/2;
        g.drawString(font,playerInventoryTitle,inventoryX,imageHeight-95,DARK,false);
        if (menu.lineHead && menu.value(21)>0 && menu.value(21)<=Factories.PLANS.size()) {
            var plan=Factories.PLANS.get(menu.value(21)-1);
            var factory=Machines.item(Factories.id(plan.id(),menu.tier)).getDescription();
            fit(g,label("connected",factory),inventoryX+108,imageHeight-95,104,0xff22562c,true);
        }
        g.pose().popPose();
    }

    @Override public Component getTitle() { return lineTitle(menu.value(21)); }

    private int partLabelX() {
        return menu.getSlot(MachineMenu.PART+menu.partCount-1).x+24;
    }

    private int partLabelWidth() { return (menu.paired() || menu.rockFormer?185:menu.bodyWidth)-partLabelX()-8; }

    private Component partsTip() {
        var tip=label("part_help").copy();
        for (int i=0;i<menu.partCount;i++) {
            var stack=menu.parts.getItem(i);
            tip.append("\n").append(label("part_state",menu.parts.required(menu.line(),i),
                    stack.isEmpty()?label("part_empty"):stack.getHoverName()));
        }
        return tip;
    }

    private void parts(GuiGraphics g) {
        String line=menu.line();
        int speed=menu.parts.percent(line);
        Component status;
        if (speed>0) status=label("part_performance",speed,menu.parts.saving());
        else if (menu.partCount==2 && menu.parts.isEmpty())
            status=label("part_pair",menu.parts.required(line,0),menu.parts.required(line,1));
        else status=label("part_missing",menu.parts.required(line,
                menu.partCount==2 && menu.parts.accepts(line,0,menu.parts.getItem(0))?1:0));
        int x=partLabelX();
        fit(g,status,x,82,partLabelWidth(),speed>0?0xff3f3974:0xff812e12,false);
    }

    private ItemStack preview(MachineRecipe recipe,int slot) {
        if (recipe==null) return ItemStack.EMPTY;
        if (slot==2) return recipe.output();
        // 两种粉可换位，另一格已有原料时按实物决定空格应放什么
        var other=menu.getSlot(1-slot).getItem();
        if (!other.isEmpty() && !(slot==0?recipe.second():recipe.first()).test(other)) slot=1-slot;
        Ingredient ingredient=slot==0?recipe.first():recipe.second();
        ItemStack[] variants=ingredient.getItems();
        if (variants.length==0) return ItemStack.EMPTY;
        int frame=minecraft.player.tickCount/30%variants.length;
        return variants[frame].copyWithCount(slot==0?recipe.firstCount():recipe.secondCount());
    }

    private boolean wide() { return menu.bodyWidth>176; }
    private int arrow() { return menu.electrolyzer?85:wide()?99:91; }

    private static final int[] CELL_X={48,130,174};
    private static final int[] ROCK_X={35,71};
    private FluidStack cellMedium(int i) {
        return new FluidStack(switch (i) {
            case 0 -> Fluids.WATER;
            case 1 -> menu.rockFormer?Fluids.LAVA:ReactorGases.hydrogen();
            default -> ReactorGases.oxygen();
        },1);
    }

    private int cellAmount(int i) {
        return menu.value(i==0?18:i==1?20:MachineMenu.OXYGEN);
    }

    private Component cellTip(int mx,int my) {
        int[] positions=menu.rockFormer?ROCK_X:CELL_X;
        int width=menu.rockFormer?32:42;
        for (int i=0;i<positions.length;i++) {
            int x=positions[i];
            if (isHovering(x,23,TANK_W,HEIGHT,mx,my) || isHovering(x+(TANK_W-width)/2,78,width,10,mx,my))
                return mediumTip(i==0 || menu.rockFormer,cellMedium(i),cellAmount(i));
        }
        return null;
    }

    private void cells(GuiGraphics g) {
        int[] positions=menu.rockFormer?ROCK_X:CELL_X;
        for (int i=0;i<positions.length;i++) {
            int x=positions[i];
            var medium=cellMedium(i);
            boolean input=i==0 || menu.rockFormer;
            int color=i==0?0xff3f76e4:menu.rockFormer?0xffffffff:ReactorGases.tint(medium.getFluid());
            tank(g,x,23,medium,cellAmount(i),menu.fluidCapacity(),color,input?IN:OUT);
            fit(g,medium.getHoverName(),x+TANK_W/2,79,menu.rockFormer?32:42,input?0xff00567a:0xff803600,true);
        }
        if (menu.electrolyzer)
            fit(g,Component.translatable("machine.miststar.electrolyzer_ports"),menu.bodyWidth/2,104,menu.bodyWidth-24,DARK,true);
    }

    private boolean fluidVisible(boolean input) {
        if (menu.freezer) return input?menu.cooling():menu.recovery();
        return !menu.electrolyzer && !menu.rockFormer && (input?menu.fluidIn:menu.fluidOut);
    }

    private static int pairX(int slot) { return 185+slot*(TANK_W+2); }

    private boolean pairHover(int slot,int mx,int my) {
        int x=pairX(slot);
        return isHovering(x,23,TANK_W,HEIGHT,mx,my) || isHovering(x,77,TANK_W,12,mx,my);
    }

    private void paired(GuiGraphics g,int slot,FluidStack fluid) {
        int x=pairX(slot);
        int color=fluid.isEmpty()?OUT:0xff000000 | IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        tank(g,x,23,fluid,fluid.getAmount(),menu.fluidCapacity(),color,OUT);
        fit(g,label(slot==0?"primary_tank":"secondary_tank"),x+TANK_W/2,79,TANK_W,0xff803600,true);
    }

    private boolean fluidHover(boolean input,int mx,int my) {
        return isHovering(input?22:185,23,TANK_W,HEIGHT,mx,my) || isHovering(input?43:130,65,54,10,mx,my);
    }

    private Component fluidTip(FluidStack fluid,boolean input) {
        return mediumTip(input,fluid,fluid.getAmount());
    }

    private Component mediumTip(boolean input,FluidStack fluid,int amount) {
        var name=fluid.isEmpty()?Component.translatable("hint.miststar.tank_empty"):fluid.getHoverName();
        return label("medium",tankLabel(input,fluid),name,amount,menu.fluidCapacity());
    }

    private Component tankLabel(boolean input,FluidStack fluid) {
        if (fluid.isEmpty()) {
            if (menu.line().equals("evaporation") || IndustrialFluids.process(menu.line()) || menu.paired())
                return label(input?"medium_in":"medium_out");
            if (menu.freezer && !input) return label("gas_out");
            if (input && menu.kind.equals("squeezer")) return label("gas_in");
        } else if (fluid.getFluidType().isLighterThanAir()) return label(input?"gas_in":"gas_out");
        return label(input?"liquid_in":"liquid_out");
    }

    private void fluid(GuiGraphics g,boolean input) {
        var fluid=menu.fluid(input);
        int x=input?22:185,center=input?70:157;
        int color=input?IN:OUT;
        if (!fluid.isEmpty()) color=0xff000000 | IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        tank(g,x,23,fluid,fluid.getAmount(),menu.fluidCapacity(),color,input?IN:OUT);
        var name=fluid.isEmpty()?tankLabel(input,fluid):fluid.getHoverName();
        fit(g,name,center,66,54,input?0xff00567a:0xff803600,true);
    }

    private void electric(GuiGraphics g) {
        meter(g,10,23,menu.energy(),menu.energyCapacity(),CHARGE,FE);
        if (menu.partCount>0) parts(g);
        if (menu.freezer && !menu.cooling()) tank(g,22,23,new FluidStack(Fluids.WATER,1),menu.value(4),menu.fluidCapacity(),0xff3f76e4,IN);
        if (wide()) {
            if (menu.line().equals("drilling")) {
                var state=Component.translatable("menu.miststar.well.status."+menu.value(MachineMenu.WELL_STATUS));
                var depth=Component.translatable("menu.miststar.well.depth",menu.value(MachineMenu.WELL_DEPTH));
                fit(g,state.append("  ").append(depth),menu.bodyWidth/2,104,menu.bodyWidth-24,DARK,true);
            } else if (menu.paired()) {
                fit(g,label("split_ports"),menu.bodyWidth/2,104,menu.bodyWidth-24,DARK,true);
            } else if (!menu.kind.equals("rock_former") && !menu.kind.equals("filler") && (fluidVisible(true) || fluidVisible(false))) {
                boolean gas=menu.freezer || menu.kind.equals("melter") || menu.kind.equals("squeezer") && menu.fluidIn;
                fit(g,label(gas?"transfer_media":"transfer"),menu.bodyWidth/2,104,menu.bodyWidth-24,DARK,true);
            }
            return;
        }
        if (menu.freezer) return;
        if (menu.hasMarker()) {
            if (menu.value(14)<0) fit(g,label("mark"),103,81,128,DARK,true);
            else if (menu.value(15)==2)
                fit(g,Machines.item(Factories.id("vacuum",menu.tier)).getDescription(),103,81,128,DARK,true);
        } else if (menu.partCount==0) fit(g,label("supply_short"),101,81,132,DARK,true);
    }

    private void fuel(GuiGraphics g) {
        int left=menu.value(MachineMenu.BURN_TIME),duration=menu.value(MachineMenu.BURN_DURATION);
        fit(g,Component.translatable("menu.miststar.grid.fuel"),18,29,28,0xff8a360e,true);
        flame(g,11,56,left,duration);
        // 宽面板上方还可能有压榨机的出液量。
        int y=wide()?93:75,limit=menu.bodyWidth-42;
        fit(g,label("stone_drive"),34,y,limit,DARK,false);
    }

    private static final ResourceLocation FURNACE=ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");
    private static final ResourceLocation FLAME=ResourceLocation.withDefaultNamespace("container/furnace/lit_progress");

    static void flame(GuiGraphics g,int x,int y,int left,int duration) {
        g.blit(FURNACE,x,y,56,36,14,14);
        if (left>0 && duration>0) {
            int h=1+Mth.ceil(Math.min(1f,(float)left/duration)*13f);
            g.blitSprite(FLAME,14,14,0,14-h,x,y+14-h,14,h);
        }
    }

    private void manual(GuiGraphics g) {
        boolean mode=menu.kind.equals("rock_former") || menu.kind.equals("filler");
        if (mode) fit(g,label("crank"),59,91,104,DARK,true);
        else if (wide()) fit(g,label("crank"),143,104,118,DARK,true);
        else fit(g,label("crank"),88,78,160,DARK,true);
        if (menu.tier!=0) return;
        int left=Mth.clamp(8-menu.value(6),0,8);
        fit(g,label("wear",left),9,wide()?102:65,72,DARK,false);
        for (int i=0;i<8;i++) {
            int x=9+9*i,y=wide()?114:90;
            g.fill(x,y,x+8,y+4,i>=left?0xff797979:left>2?0xff478b37:0xffe44940);
        }
    }

    private void progress(GuiGraphics g) {
        int percent=menu.value(1)>0?Mth.clamp((int)(100L*menu.value(0)/menu.value(1)),0,100):0;
        for (int i=0;i<30;i++) {
            int x=arrow()+i,h=i<20?3:30-i;
            boolean done=i*100<percent*30;
            g.fill(x,51-h,x+1,51+h,done?0xffed9f20:0xff858585);
            g.fill(x,51-h,x+1,51-h+1,done?0xfffff2a2:DARK);
            g.fill(x,50+h,x+1,51+h,done?0xffbe690e:0xffffffff);
        }
        if (percent>0) fit(g,Component.literal(percent+"%"),arrow()+15,64,30,DARK,true);
    }
}

abstract class MachinePanel<T extends AbstractContainerMenu & RedstoneMenu> extends AbstractContainerScreen<T> {
    static final ResourceLocation INDICATORS=Cocoon.id("textures/gui/machine_indicators.png");
    static final int DARK=0xff373737, FACE=0xffc6c6c6, IN=0xff36a8ed, OUT=0xffff9739, FE=0xff4fc66e, PART_EDGE=0xff9688d9;
    private static final int[] PORT={0xff777777,IN,OUT,FE};
    private final List<Control> controls=new ArrayList<>();
    private final List<Discard> discards=new ArrayList<>();
    private final IntUnaryOperator data;
    private final int body,tier;
    private SignalTab signal;
    private int controlButtons;
    private boolean expanded;
    private ModuleReadout modules;
    private UpgradeTab upgrade;
    private boolean showingModules;

    private int titleIndex;
    private Component lineName;

    Component formedTitle(Component name) {
        return label("formed."+MachineGuide.TIERS.get(tier),name);
    }

    Component lineTitle(int index) {
        if (index<=0 || index>Factories.PLANS.size()) return title;
        if (index!=titleIndex) {
            lineName=InspectFactory.title(Factories.PLANS.get(index-1).id(),tier);
            titleIndex=index;
        }
        return lineName;
    }

    private static Component detail(String name,Object... args) {
        return label("upgrade."+name,args);
    }

    private int firstTab() { return tier>=3 && menu.signalState()>=0?signalX():tabX(); }
    final int moduleX() { return firstTab()-21; }
    final boolean modulesOpen() { return showingModules; }

    private void show(boolean ports,boolean details) {
        expanded=ports;
        showingModules=details;
        imageWidth=body+(ports || details?84:0);
        for (var control:controls) control.update();
    }

    private final class UpgradeTab extends HeaderTab {
        UpgradeTab() {
            super(moduleX(),detail("modules"),button->show(false,!showingModules));
            setTooltip(Tooltip.create(getMessage()));
            update();
        }

        void update() {
            setX(leftPos+moduleX());
            active=visible=modules.plan()!=null;
            if (!visible && showingModules) show(false,false);
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            background(g,showingModules);
            int x=getX()+3,y=getY()+3;
            for (int i=0;i<3;i++) {
                int u=x+2+(i*5)%8,v=y+i*4;
                g.fill(x,v,x+12,v+1,0xffe8e8e8);
                g.fill(u-1,v-1,u+2,v+2,0xff8fecd8);
            }
        }
    }

    private String effect(String part) {
        return switch (part) {
            case "drive" -> "speed";
            case "enrich" -> "fortune";
            case "return" -> modules.plan().power()?"yield":"saving";
            default -> modules.plan().power()?"yield":modules.plan().supportsFortune()?"chance":"recover_heat";
        };
    }

    private Component status(int i) {
        var state=modules.state(i);
        return switch (state) {
            case EMPTY -> detail(i>=modules.plan().unlocked(tier)?"locked":"empty");
            case UNSUPPORTED -> detail("unsupported");
            case LOCKED -> detail("locked");
            case LOW_TIER -> detail("low_tier");
            case LOCKED_LOW_TIER -> detail("locked_low_tier");
            case OVERRIDDEN -> detail("overridden");
            case EXCESS -> detail("excess");
            case DISPLAY -> detail("display");
            case ACTIVE -> {
                String part=modules.module(i).part;
                String sign=part.equals("catch") && !modules.plan().power()?" ":" +";
                yield detail(effect(part)).copy().append(sign+modules.bonus(i)+(part.equals("enrich")?"":"%"));
            }
        };
    }

    // 英文全名较长时按词分成两行，保留时代和部件名
    private void moduleName(GuiGraphics g,Component name,int y) {
        int width=font.width(name);
        if (width<=72) {
            fit(g,name,33,y+3,44,DARK,false);
            return;
        }
        int limit=Math.max(60,(width+1)/2);
        var lines=font.split(name,limit);
        while (lines.size()>2) lines=font.split(name,limit+=6);
        float scale=Math.min(.8f,44f/lines.stream().mapToInt(font::width).max().orElse(limit));
        g.pose().pushPose();
        g.pose().translate(33,y+1,0);
        g.pose().scale(scale,scale,1);
        for (int i=0;i<lines.size();i++) g.drawString(font,lines.get(i),0,Math.round(i*8/scale),DARK,false);
        g.pose().popPose();
    }

    private void stat(GuiGraphics g,int y,String key,String value) {
        fit(g,detail(key),8,y,41,0xffdae4eb,false);
        fit(g,Component.literal(value),63,y,25,0xffa1f6d9,true);
    }

    // 每格只读服务端送达的贡献，非选矿机组的回收率仍按原工序计入总值
    private void upgrades(GuiGraphics g) {
        var plan=modules.plan();
        g.pose().pushPose();
        g.pose().translate(body,0,0);
        fit(g,detail("modules"),42,8,70,DARK,true);
        for (int i=0;i<plan.sockets().size();i++) {
            int y=21+i*30;
            var module=modules.module(i);
            boolean works=modules.state(i)==Factories.ModuleState.ACTIVE;
            int color=module==null?0xff595959:works?0xff075840:0xff922e0d;
            g.fill(5,y,79,y+28,0xffb1b1b1);
            g.fill(5,y,7,y+28,color);
            fit(g,Component.literal(Integer.toString(i+1)),12,y+3,8,DARK,true);
            if (module!=null) {
                g.renderItem(module.asItem().getDefaultInstance(),16,y);
                moduleName(g,module.getName(),y);
            } else fit(g,detail("empty"),19,y+3,57,DARK,false);
            var state=module==null && i<plan.unlocked(tier)
                    ?detail(plan.sockets().get(i).part().equals("+")?"drive_side":"return_side"):status(i);
            fit(g,state,42,y+17,67,color,true);
        }
        g.fill(5,142,79,217,0xff283745);
        fit(g,detail("summary"),42,146,68,0xffffdc7d,true);
        stat(g,158,"speed","+"+modules.total("drive")+"%");
        int saving=modules.total("return"),recovery=modules.total("catch");
        if (plan.power()) {
            var line=new Factories.Line(plan.id(),modules.total("drive"),saving,recovery);
            stat(g,171,PowerStation.renewable(line,plan.kind())?"output":"fuel","+"+(saving+recovery)+"%");
            fit(g,Component.translatable("factory.miststar.plan.power"),42,187,66,0xffdae4eb,true);
            fit(g,Component.literal(PowerStation.production(line,plan.kind(),tier)+" FE/t"),42,201,66,0xffa1f6d9,true);
        } else {
            stat(g,169,"saving","+"+saving+"%");
            if (plan.supportsFortune()) {
                stat(g,180,"fortune","+"+modules.total("enrich"));
                fit(g,detail("chance"),42,192,68,0xffdae4eb,true);
                fit(g,Component.literal(modules.rates()),42,204,68,0xffa1f6d9,true);
            } else stat(g,182,"recover_heat",recovery+"%");
        }
        g.pose().popPose();
    }

    private void upgradeTip(GuiGraphics g,int mx,int my) {
        int y=my-topPos-21,slot=y/30;
        var plan=modules.plan();
        if (y>=0 && slot<plan.sockets().size()) {
            var module=modules.module(slot);
            var side=detail(plan.sockets().get(slot).part().equals("+")?"drive_side":"return_side");
            var tip=detail("row",slot+1,side).copy();
            if (module!=null) tip.append("\n").append(module.getName());
            if (modules.state(slot)==Factories.ModuleState.ACTIVE) tip.append("\n").append(detail("active"));
            tip.append(" ").append(status(slot));
            if (module!=null) {
                var warning=modules.state(slot).warning(module,slot);
                if (warning!=null) tip.append("\n").append(warning);
            }
            if (module!=null && module.part.equals("enrich")) tip.append("\n").append(Component.translatable("factory.miststar.enrich"));
            if (module!=null && module.part.equals("catch") && plan.supportsFortune()) tip.append("\n").append(detail("collector_tip"));
            g.renderTooltip(font,font.split(tip,164),mx,my);
        } else if (plan.supportsFortune() && y>=168)
            g.renderTooltip(font,font.split(detail("collector_tip"),164),mx,my);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        if (showingModules && isHovering(body,0,84,imageHeight,mx,my)) upgradeTip(g,mx,my);
    }


    private List<Rect2i> portBounds=List.of();

    MachinePanel(T menu,Inventory inventory,Component title,int body,int height,int tier,IntUnaryOperator data) {
        super(menu,inventory,title);
        this.body=body;
        this.tier=tier;
        this.data=data;
        imageWidth=body;
        imageHeight=height;
    }

    static Component label(String key,Object... args) {
        return Component.translatable("menu.miststar.machine."+key,args);
    }

    MachinePortState portOptions() { return MachinePortState.FULL; }
    int portCount() { return portOptions().count(); }
    int portColor(int state) {
        return switch (state) {
            case MachinePortState.COMPUTE -> 0xffbf80ed;
            case MachinePortState.REDSTONE -> 0xffff5149;
            default -> PORT[state];
        };
    }
    boolean portAvailable(int index) { return true; }
    boolean solarPanel() { return false; }
    int fixedFaceY() { return solarPanel()?22:45; }
    Component fixedFaceLabel() { return label(solarPanel()?"side.9":"front"); }
    Component faceLabel(int id) { return label(id==9 && solarPanel()?"front":"side."+id); }
    int demand() { return 0; }
    int received() { return 0; }
    Component computeTip(Component text) {
        return demand()>0?text.copy().append("\n").append(label("compute_rate",received(),demand())):text;
    }
    boolean transferAvailable(int id) { return id==8 || portOptions().current(1)!=0; }
    int transferButtons() { return tier<3?0:(transferAvailable(7)?1:0)+(transferAvailable(8)?1:0); }
    Component transferLabel(int id) { return label(id==7?"pull":"push"); }
    int tabX() { return body-23; }
    final int signalX() { return tabX()-21; }
    final int headerX() { return upgrade!=null && upgrade.visible?moduleX():firstTab(); }
    private int legendRows() { return portCount()+(menu.signalState()>=3?1:0); }
    final boolean portsOpen() { return expanded; }
    public final List<Rect2i> portAreas() { return expanded || showingModules?portBounds:List.of(); }
    Component portLabel(int state) { return label("port."+state); }
    Component portHint() { return tier==2?label("passive"):null; }

    @Override protected void init() {
        super.init();
        controls.clear();
        discards.clear();
        controlButtons=0;
        if (tier<2) return;
        // 保持按钮、机身与槽位在同一位置，小窗口预留展开所需的右侧空间。
        leftPos=Math.max(0,Math.min((width-body)/2,width-body-84));
        portBounds=List.of(new Rect2i(leftPos+body,topPos,84,imageHeight));
        addRenderableWidget(new PortTab());
        if (tier>=3) signal=addRenderableWidget(new SignalTab());
        modules=menu instanceof MachineMenu processor?processor.modules:menu instanceof GridPowerMenu grid?grid.modules:null;
        if (modules!=null) upgrade=addRenderableWidget(new UpgradeTab());
        faceControls(body);
        if (tier>=3) {
            control(7,body+41,161,72);
            control(8,body+41,183,72);
        }
    }

    void faceControls(int x) {
        // 从操作面正视机器，左下角折出背面
        control(9,x+41,32,22);
        control(10,x+41,78,22);
        control(11,x+17,55,22);
        control(12,x+65,55,22);
        control(13,x+17,78,22);
    }

    private void togglePorts() {
        show(!expanded,false);
    }

    private abstract class HeaderTab extends Button {
        HeaderTab(int x,Component label,OnPress action) {
            super(leftPos+x,topPos+5,18,15,label,action,DEFAULT_NARRATION);
        }
        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }
        void background(GuiGraphics g,boolean selected) {
            int x=getX(),y=getY();
            g.fill(x,y,x+18,y+15,isHoveredOrFocused()?0xffffffff:DARK);
            g.fill(x+1,y+1,x+17,y+14,selected?0xff414141:0xff626262);
        }
    }

    private final class PortTab extends HeaderTab {
        PortTab() {
            super(tabX(),label("ports"),button->togglePorts());
            setTooltip(Tooltip.create(getMessage()));
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            background(g,expanded);
            int x=getX(),y=getY();
            var ports=portOptions();
            int step=12/(ports.count()-1);
            for (int i=1;i<ports.count();i++) {
                int top=y+3+(i-1)*step;
                g.fill(x+3,top,x+9,top+step-2,portColor(ports.at(i)));
            }
            for (int i=0;i<4;i++) {
                int px=x+(expanded?11+i:14-i);
                g.fill(px,y+7-i,px+1,y+8+i,0xffffffff);
            }
        }
    }

    private final class SignalTab extends HeaderTab {
        private final ItemStack dust=new ItemStack(Items.REDSTONE);
        private int state=-1;

        SignalTab() {
            super(signalX(),Component.empty(),button->send(MachineRedstone.BUTTON));
            update();
        }

        void update() {
            int next=menu.signalState();
            active=visible=next>=0;
            if (state==next) return;
            state=next;
            if (!visible) return;
            var message=label("redstone."+state%3);
            setMessage(message);
            setTooltip(Tooltip.create(state>=3?message.copy().append("\n").append(label("redstone.face")):message));
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY(),mode=state%3;
            background(g,mode!=0);
            g.pose().pushPose();
            g.pose().translate(x+1,y+2,0);
            g.pose().scale(.6875f,.6875f,1);
            g.renderItem(dust,0,0);
            g.pose().popPose();
            // 横线表示常开，箭头分别指向高、低电平
            if (mode==0) g.fill(x+11,y+7,x+16,y+9,0xffffffff);
            else {
                int ink=mode==1?0xffff8982:0xffefefef;
                g.fill(x+13,y+4,x+14,y+11,ink);
                for (int i=1;i<=2;i++) {
                    int row=y+(mode==1?4+i:10-i);
                    g.fill(x+13-i,row,x+14+i,row+1,ink);
                }
            }
        }
    }

    void discard(int id,IntSupplier x,IntSupplier y,BooleanSupplier visible,IntSupplier amount,Supplier<Component> name) {
        discards.add(addRenderableWidget(new Discard(id,x,y,visible,amount,name)));
    }

    private final class Discard extends Button {
        private final IntSupplier xPos,yPos,amount;
        private final BooleanSupplier shown;
        private final Supplier<Component> name;
        private int last=-1;
        private Component lastName;

        Discard(int id,IntSupplier x,IntSupplier y,BooleanSupplier visible,IntSupplier amount,Supplier<Component> name) {
            super(0,0,14,14,Component.empty(),b->send(id),DEFAULT_NARRATION);
            xPos=x;
            yPos=y;
            shown=visible;
            this.amount=amount;
            this.name=name;
            update();
        }

        void update() {
            visible=shown.getAsBoolean();
            if (!visible) {
                active=false;
                return;
            }
            setPosition(leftPos+xPos.getAsInt(),topPos+yPos.getAsInt());
            int n=amount.getAsInt();
            active=n>0;
            if (n==last && !isHoveredOrFocused()) return;
            var medium=active?name.get():Component.empty();
            if (n==last && medium.equals(lastName)) return;
            last=n;
            lastName=medium;
            var text=active?label("discard",medium,n):label("discard_empty");
            setMessage(text);
            setTooltip(Tooltip.create(text));
        }

        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY();
            boolean hot=active && isHoveredOrFocused();
            int face=!active?0xff949494:hot?0xffbf4942:0xffadadad;
            int ink=!active?0xff686868:hot?0xffffffff:0xff393939;
            g.fill(x,y,x+14,y+14,hot?0xffffffff:DARK);
            g.fill(x+1,y+1,x+13,y+13,hot?0xffffaca2:active?0xffeeeeee:0xffb8b8b8);
            g.fill(x+2,y+2,x+13,y+13,hot?0xff782b27:0xff626262);
            g.fill(x+2,y+2,x+12,y+12,face);
            g.fill(x+5,y+3,x+9,y+4,ink);
            g.fill(x+3,y+4,x+11,y+5,ink);
            g.fill(x+4,y+6,x+10,y+11,ink);
            g.fill(x+5,y+6,x+6,y+10,face);
            g.fill(x+8,y+6,x+9,y+10,face);
        }
    }

    void control(int id,int x,int y,int width) {
        controls.add(addRenderableWidget(new Control(id,leftPos+x-width/2,topPos+y-10,width,ItemStack.EMPTY)));
    }

    void mode(int index,int x,int y,Item icon,Component name) {
        var control=new Control(index+20,leftPos+x-11,topPos+y-10,22,new ItemStack(icon));
        control.setMessage(name);
        control.setTooltip(Tooltip.create(name));
        controls.add(addRenderableWidget(control));
    }

    void send(int id) {
        if (minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }

    // 控件接管按下后也要接管同一鼠标键的松开，否则原版容器会在落点放下或丢出手持物
    final void captureControl(int button) { controlButtons|=1<<button; }

    @Override public boolean mouseClicked(double x,double y,int button) {
        controlButtons&=~(1<<button);
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return (controlButtons&(1<<button))!=0 || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if ((controlButtons&(1<<button))==0) return super.mouseReleased(x,y,button);
        controlButtons&=~(1<<button);
        setDragging(false);
        return true;
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    void panels(GuiGraphics g) {
        if (signal!=null) signal.update();
        if (upgrade!=null) upgrade.update();
        for (var control:controls) control.update();
        for (var button:discards) button.update();
        panel(g,0,body);
        if (!expanded && !showingModules) return;
        panel(g,body,84);
        if (showingModules) {
            upgrades(g);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(body,0,0);
        fit(g,label("ports"),41,9,70,DARK,true);
        int fixed=fixedFaceY();
        g.fill(30,fixed,52,fixed+20,0xffa8a8a8);
        fit(g,fixedFaceLabel(),41,fixed+6,20,DARK,true);
        var ports=portOptions();
        int rows=legendRows(),rateY=rows==6?146:139;
        for (int row=0;row<rows;row++) {
            int mode=row<ports.count()?ports.at(row):MachinePortState.REDSTONE;
            int y=(rows==6?91:93)+(rows>=5?9:11)*row;
            g.fill(9,y,18,y+8,DARK);
            g.fill(10,y+1,17,y+7,portColor(mode));
            fit(g,portLabel(mode),22,y,56,DARK,false);
        }
        if (demand()>0) fit(g,Component.literal(received()+" / "+demand()+" GFLOP/t"),41,rateY,72,0xff592276,true);
        else fit(g,Component.literal(data.applyAsInt(16)+" FE/t"),41,rateY,70,0xff18582e,true);
        var hint=portHint();
        if (hint!=null) fit(g,hint,41,transferButtons()==1?179:165,70,DARK,true);
        g.pose().popPose();
    }

    // 物料仓留出整块贴图宽度，电力、余热和耐久只占一条窄表。
    static final int TANK_W=20, METER_W=8, HEIGHT=50;
    static final int TRACK=0xff263139, CHARGE=0xff249c67;

    boolean overGauge(int x,int y,int mx,int my) {
        return isHovering(x,y,METER_W,HEIGHT,mx,my);
    }

    static int length(long value,long max,int span) {
        return value<=0 || max<=0?0:value>=max?span:Math.max(1,(int)((double)value/max*span));
    }

    static void frame(GuiGraphics g,int x,int y,int width,int height,int role) {
        g.fill(x,y,x+width,y+height,role);
        g.fill(x+1,y+1,x+width-1,y+height-1,DARK);
        g.fill(x+2,y+2,x+width-2,y+height-2,TRACK);
    }

    private static void ticks(GuiGraphics g,int x,int y,int width) {
        for (int dy=6;dy<HEIGHT-3;dy+=6) {
            int size=width==TANK_W?(dy%12==0?6:3):2;
            g.fill(x+width-2-size,y+dy,x+width-2,y+dy+1,0x97061019);
            g.fill(x+width-2-size,y+dy+1,x+width-2,y+dy+2,0x58ffffff);
        }
    }

    static void meter(GuiGraphics g,int x,int y,long value,long max,int color,int role) {
        frame(g,x,y,METER_W,HEIGHT,role);
        int end=y+HEIGHT-2,fill=length(value,max,HEIGHT-4);
        if (fill>0) {
            g.fill(x+2,end-fill,x+METER_W-2,end,color);
            g.fill(x+2,end-fill,x+3,end,0x4affffff);
        }
        ticks(g,x,y,METER_W);
    }

    static void tank(GuiGraphics g,int x,int y,FluidStack fluid,long value,long max,int tint,int role) {
        frame(g,x,y,TANK_W,HEIGHT,role);
        int end=y+HEIGHT-2,fill=length(value,max,HEIGHT-4);
        if (fill>0) {
            ResourceLocation texture=null;
            if (!fluid.isEmpty()) {
                var style=IClientFluidTypeExtensions.of(fluid.getFluid());
                texture=style.getStillTexture(fluid);
                if (texture==null) texture=style.getFlowingTexture(fluid);
            }
            if (texture!=null) {
                var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
                // 裁切最后一段，液面升降时刻度和底部纹理保持原位。
                var transform=g.pose().last().pose();
                int sx=Math.round(transform.m30())+x,sy=Math.round(transform.m31())+end;
                g.enableScissor(sx+2,sy-fill,sx+TANK_W-2,sy);
                for (int dy=16;dy<fill+16;dy+=16)
                    g.blit(x+2,end-dy,0,16,16,sprite,(tint>>16&255)/255f,(tint>>8&255)/255f,(tint&255)/255f,1);
                g.disableScissor();
            } else g.fill(x+2,end-fill,x+TANK_W-2,end,0xff000000|tint);
            g.fill(x+2,end-fill,x+TANK_W-2,end-fill+1,0x70ffffff);
            g.fill(x+2,end-fill,x+4,end,0x26ffffff);
        }
        ticks(g,x,y,TANK_W);
    }

    static void bolt(GuiGraphics g,int x,int y) {
        g.blit(INDICATORS,x,y,16,16,0,0,32,32,64,72);
    }

    static void meterIcon(GuiGraphics g,int x,int y,boolean heat) {
        if (Minecraft.getInstance().getWindow().getGuiScale()==1)
            g.blit(INDICATORS,x,y,heat?8:0,64,8,8,64,72);
        else g.blit(INDICATORS,x,y,8,8,32,heat?32:0,32,32,64,72);
    }

    private void panel(GuiGraphics g,int x,int width) {
        g.fill(x+2,0,x+width-2,imageHeight,0xff101010);
        g.fill(x,2,x+width,imageHeight-2,0xff101010);
        g.fill(x+1,1,x+width-1,imageHeight-1,0xff565656);
        g.fill(x+1,1,x+width-3,imageHeight-3,0xffffffff);
        g.fill(x+3,3,x+width-3,imageHeight-3,FACE);
    }

    static void well(GuiGraphics g,int x,int y,int edge) {
        if (edge!=0) g.fill(x-3,y-3,x+19,y+19,edge);
        g.fill(x-1,y-1,x+17,y+17,0xffffffff);
        g.fill(x-1,y-1,x+16,y+16,DARK);
        g.fill(x,y,x+16,y+16,0xff8b8b8b);
    }

    void fit(GuiGraphics g,Component line,int x,int y,int limit,int color,boolean centered) {
        int width=font.width(line);
        float scale=Math.min(1f,(float)limit/Math.max(1,width));
        g.pose().pushPose();
        g.pose().translate(x-(centered?Math.round(width*scale/2):0),y+Math.round(4*(1-scale)),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,line,0,0,color,false);
        g.pose().popPose();
    }

    private final class Control extends Button {
        private final int id;
        private final ItemStack icon;
        private int state=-1,station;

        Control(int id,int x,int y,int width,ItemStack icon) {
            super(x,y,width,20,Component.empty(),b->send(id),DEFAULT_NARRATION);
            this.id=id;
            this.icon=icon;
            update();
        }

        @Override public boolean mouseClicked(double x,double y,int button) {
            if (button==1 && id>=9 && id<=13 && active && visible && isMouseOver(x,y)) {
                var options=portOptions();
                if (options.overlays()) {
                    boolean computing=hasShiftDown() && options.hasCompute();
                    if (state!=MachinePortState.REDSTONE) {
                        send(id-9+(computing?25:0));
                        playDownSound(minecraft.getSoundManager());
                    }
                    captureControl(button);
                    return true;
                }
            }
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }

        void update() {
            int value=data.applyAsInt(id>=20?5:id);
            visible=(id<7 || id>13 || expanded) && (id!=15 || data.applyAsInt(14)>=0 && value!=2)
                    && (id!=7 && id!=8 || transferAvailable(id));
            boolean available=id<9 || id>13 || portAvailable(id-9);
            active=visible && available && (id<15 || data.applyAsInt(0)==0);
            if (visible && (id==7 || id==8))
                setY(topPos+(id==8 && transferAvailable(7)?173:151)+(legendRows()==6?5:0));
            if (id>=9 && id<=13) value=available?portOptions().current(value):0;
            if (id>=9 && id<=13 && value==MachinePortState.REDSTONE
                    && (menu.signalState()<3 || id<11 && (menu instanceof MachineMenu || menu instanceof GridPowerMenu))) value=0;
            // 改装机组后进料按钮、端口用途和悬停提示都随之刷新。
            int line=id>=7 && id<=13 && menu instanceof GridPowerMenu grid
                    ?grid.value(21)*8+grid.steamMode()*4+(grid.steamExhaust()?2:0)+(grid.nuclearExhaust()?1:0):0;
            if (id>=9 && id<=13) line=line*4+(available?1:0)+(portOptions().hasCompute()?2:0);
            if (state==value && station==line) return;
            station=line;
            state=value;
            Component message;
            Component tip;
            if (id>=20) return;
            if (id==15) {
                message=label(state==0?"ratio":"premix");
                tip=label("switch");
            } else if (id<9) {
                message=transferLabel(id);
                tip=label(state==0?"off":"on",message);
            } else {
                if (id==9 && solarPanel()) setY(topPos+45);
                message=faceLabel(id);
                var options=portOptions();
                tip=label("change",message,options.labels(state,MachinePanel.this::portLabel));
                if (!available) tip=label("internal");
                else if (state!=MachinePortState.REDSTONE && options.overlays()) {
                    tip=tip.copy().append("\n").append(label("power_toggle"));
                    if (options.hasCompute()) tip=tip.copy().append("\n").append(label("compute_toggle"));
                }
            }
            setMessage(message);
            setTooltip(Tooltip.create(tip));
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY(),w=getWidth();
            boolean selected=id>=20?state==id-20:id<9 && state!=0;
            boolean face=id>=9 && id<=13;
            int color=face?PORT[0]:selected && id<9?portColor(id==8?2:1):selected?IN:0xffacacac;
            g.fill(x,y,x+w,y+20,isHoveredOrFocused()?0xffffffff:DARK);
            g.fill(x+1,y+1,x+w-1,y+19,selected?DARK:0xffeeeeee);
            g.fill(x+2,y+2,x+w-1,y+19,0xff676767);
            if (face && state==MachinePortState.REDSTONE) {
                color=portColor(state);
                g.fill(x+2,y+2,x+w-2,y+18,color);
            } else if (face && state!=0) {
                var options=portOptions();
                int count=0,part=0;
                for (int i=1;i<options.count();i++) if (options.includes(state,options.at(i))) count++;
                for (int i=1;i<options.count();i++) if (options.includes(state,options.at(i))) {
                    color=portColor(options.at(i));
                    g.fill(x+2+(w-4)*part/count,y+2,x+2+(w-4)*(part+1)/count,y+18,color);
                    part++;
                }
            } else g.fill(x+2,y+2,x+w-2,y+18,active?color:0xffa8a8a8);
            if (id>=20) g.renderItem(icon,x+3,y+2);
            else {
                if (id<9) {
                    g.fill(x+5,y+6,x+13,y+14,DARK);
                    g.fill(x+6,y+7,x+12,y+13,0xffededed);
                    if (selected) g.fill(x+7,y+8,x+11,y+12,DARK);
                }
                int ink=!active?0xff636363:color==PORT[0]?0xffffffff:0xff161616;
                fit(g,getMessage(),x+w/2+(id<9?5:0),y+6,id<9?52:w-5,ink,true);
            }
        }
    }
}
