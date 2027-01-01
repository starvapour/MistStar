package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class GridPowerScreen extends MachinePanel<GridPowerMenu> {
    private static final int BODY=GridPowerMenu.WIDTH, TOP=36, HEAT_X=202, ENERGY_X=214;
    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(GridPowerMenu.TYPE.get(),GridPowerScreen::new);
    }

    GridPowerScreen(GridPowerMenu menu,Inventory inv,Component title) {
        super(menu,inv,title,BODY,222,menu.tier,key->key==16?PowerStation.rate(menu.line(),menu.tier):menu.value(key));
    }

    private static Component grid(String key,Object... args) {
        return Component.translatable("menu.miststar.grid."+key,args);
    }

    private static final int MINUS_X=92,PLUS_X=207,RATE_Y=127;
    private Button cycle,decrease,increase;

    @Override protected void init() {
        super.init();
        cycle=addRenderableWidget(Button.builder(grid("electric_mode"),btn->send(20))
                .bounds(leftPos+headerX()-50,topPos+5,47,15).build());
        cycle.visible=menu.steamProducer();
        if (menu.nuclear) {
            decrease=rateButton(MINUS_X,"-",GridPowerMenu.RATE_DOWN,GridPowerMenu.RATE_DOWN_TEN);
            increase=rateButton(PLUS_X,"+",GridPowerMenu.RATE_UP,GridPowerMenu.RATE_UP_TEN);
        }
        for (var feed:GridPowerMenu.Feed.values()) {
            discard(feed.button(),()->banks().x(feed.tank)+(TANK_W-14)/2,()->TOP+HEIGHT+2,
                    ()->banks().input(feed.tank),()->menu.available(feed),()->feedName(feed));
        }
    }

    private Button rateButton(int x,String label,int step,int large) {
        var button=addRenderableWidget(Button.builder(Component.literal(label),btn->{
            captureControl(0);
            send(hasShiftDown()?large:step);
        }).bounds(leftPos+x,topPos+RATE_Y,15,13).build());
        button.visible=menu.fission();
        return button;
    }

    private Component feedName(GridPowerMenu.Feed feed) {
        return switch (feed) {
            case DEUTERIUM,TRITIUM -> new FluidStack(NuclearFuel.fluid(feed.tank),1).getHoverName();
            case STEAM -> SteamCycle.gasStack(menu.coolantIndex(),1).getHoverName();
            case WATER -> SteamCycle.liquidStack(menu.coolantIndex(),1).getHoverName();
            case LIQUID_HELIUM -> new FluidStack(NuclearFuel.liquid(),1).getHoverName();
            case HOT -> menu.hotFluid().isEmpty()?grid("hot_fluid"):menu.hotFluid().getHoverName();
        };
    }

    private boolean boiling() { return menu.steamProducer() && menu.steamMode()==1; }

    @Override public Component getTitle() { return lineTitle(menu.value(21)); }

    private Component station(int key) {
        return Component.translatable("factory.miststar.plan."+Factories.PLANS.get(menu.value(key)-1).id());
    }

    private Component fuelHint(Factories.Line line) {
        if (menu.kind.equals(MachineGuide.HAND)) return grid("hand_hint");
        if (line.id().equals("solar") && !boiling())
            return grid("water_hint",menu.water(),PowerTuning.waterCapacity(),PowerTuning.waterUse());
        if (PowerStation.renewable(line,menu.kind)) return grid("ambient");
        if (line.id().equals("fusion")) return grid("fusion_fuel").copy().append("\n").append(coolingHint());
        if (line.id().equals("fission")) return grid("fission_fuel");
        if (line.id().isEmpty() && menu.kind.equals("generator")) return grid("fuel_help").copy().append("\n").append(grid("burner_hint"));
        return grid(menu.kind.equals("generator")?"fuel_help":menu.kind+"_fuel");
    }

    private Component hotHint() {
        var fluid=menu.hotFluid();
        var tip=GridPowerMenu.reservoir(fluid,menu.heatCapacity()).copy();
        if (menu.heatTemperature()>0) tip.append("\n").append(grid("hot_value",menu.heatTemperature(),menu.heatYield()));
        return tip.append("\n").append(Component.translatable("stats.miststar.fluid",menu.heatRate()))
                .append("\n").append(grid("geothermal_generator_fuel"));
    }

    @Override int demand() { return menu.demand(); }
    @Override int received() { return menu.received(); }
    @Override MachinePortState portOptions() { return menu.portOptions(); }
    @Override boolean solarPanel() { return menu.kind.equals("solar_generator") && !menu.tower(); }
    @Override int portColor(int state) {
        if (state==3) return OUT;
        if (menu.generator && state==2) return FE;
        return super.portColor(state);
    }

    @Override boolean transferAvailable(int id) { return id==7 && menu.hasMaterialInput(); }
    @Override Component transferLabel(int id) {
        if (menu.fission()) return grid("coolant_pull");
        if (menu.gasTurbine()) return grid("burner_in");
        if (menu.steamInput()) return Component.translatable("inspect.miststar.steam_pull");
        if (boiling() && !menu.tower())
            return grid(menu.geothermal?"pull_hot":"pull_material").copy().append(" / ").append(grid("water"));
        return grid(menu.geothermal?"pull_hot":menu.tower()?"pull_water":"pull_material");
    }
    @Override Component portLabel(int state) {
        if (state==0 || state==MachinePortState.COMPUTE || state==MachinePortState.REDSTONE) return super.portLabel(state);
        if (state==3) return grid(menu.fission() || menu.coolantIndex()!=0?"coolant_out":
                !menu.steamExhaust()?"exhaust":menu.nuclearExhaust()?"steam_products":"steam_out");
        if (state==2) return grid("output");
        if (!menu.generator) return grid("input");
        if (menu.gasTurbine()) return grid("burner_in");
        if (menu.fusion()) return grid("fusion_in");
        if (menu.fission()) return grid("coolant_in");
        if (menu.steamInput()) return Component.translatable("inspect.miststar.steam_fuel");
        if (boiling() && !menu.tower())
            return grid(menu.geothermal?"hot_fluid":"fuel").copy().append(" / ").append(grid("water"));
        if (menu.geothermal) return grid("hot_fluid");
        if (menu.tower()) return grid("water");
        return grid("fuel");
    }
    @Override Component portHint() { return menu.generator?grid("direct"):null; }

    private boolean spentSlot() { return menu.nuclear && menu.getSlot(2).isActive(); }
    private boolean magnetSlot() { return menu.magnetSlot>=0 && menu.getSlot(menu.magnetSlot).isActive(); }

    private static final int STEAM=GridPowerMenu.Feed.STEAM.tank, HOT=GridPowerMenu.Feed.HOT.tank,
            COOLANT=GridPowerMenu.Feed.WATER.tank, HELIUM=GridPowerMenu.Feed.LIQUID_HELIUM.tank;
    private boolean heatBar() {
        return menu.generator && (menu.heat()>0 || !PowerStation.renewable(menu.line(),menu.kind));
    }
    private boolean waterBar() { return menu.fission() || menu.tower() || boiling() || menu.gasTurbine() || menu.water()>0; }

    // 换站时最多有四路进料、两路产物或三进三出。氚的两种用途始终分槽。
    private record Banks(int inputs,int outputs) {
        int pitch() { return Integer.bitCount(inputs|outputs)>4?22:27; }
        int left() { return Math.max(36,34+(Integer.bitCount(inputs)-1)*pitch()); }
        int right() { return Math.min(168,170-(Integer.bitCount(outputs)-1)*pitch()); }
        boolean input(int index) { return (inputs&1<<index)!=0; }
        int x(int index) {
            boolean in=input(index);
            int rank=Integer.bitCount((in?inputs:outputs)&((1<<index)-1));
            return in?8+rank*pitch():176-rank*pitch();
        }
        boolean visible(int index) { return ((inputs|outputs)&1<<index)!=0; }
    }

    private Banks banks() {
        int in=0,out=0;
        if (menu.fusionStores()) {
            in|=1<<0|1<<1;
            out|=1<<2;
        }
        if (menu.fissionStores()) out|=1<<3;
        if (menu.steamInput()) in|=1<<STEAM;
        else if (menu.steamExhaust()) out|=1<<STEAM;
        if (menu.geothermal) in|=1<<HOT;
        if (menu.steamInput()) out|=1<<COOLANT;
        else if (waterBar()) in|=1<<COOLANT;
        if (menu.fusion() || menu.liquidHelium()>0) in|=1<<HELIUM;
        return new Banks(in,out);
    }

    private Component waterHint() {
        if (menu.steamInput()) return Component.translatable("machine.miststar.reservoir_out",
                SteamCycle.liquidStack(0,1).getHoverName(),menu.water(),PowerTuning.waterCapacity());
        if (menu.fission() || menu.coolantIndex()!=0) {
            var tip=Component.translatable("machine.miststar.reservoir_in",
                    SteamCycle.liquidStack(menu.coolantIndex(),1).getHoverName(),menu.water(),PowerTuning.waterCapacity());
            if (menu.fission()) tip.append("\n").append(coolingFlow()).append("\n")
                    .append(grid("reactor_exchange",ReactorAccident.heatPerUnit(menu.coolantIndex())))
                    .append("\n").append(grid("reactor_media"));
            return tip;
        }
        if (menu.tower() && !boiling()) return fuelHint(menu.line());
        if (menu.gasTurbine()) return grid("steam_water",menu.water(),PowerTuning.waterCapacity()).copy()
                .append("\n").append(grid("recovery",SteamCycle.RECOVERY));
        return grid(boiling()?"steam_water":"water_left",menu.water(),PowerTuning.waterCapacity());
    }

    private Component coolingHint() {
        int mode=menu.cooling();
        return grid("cooling_rate",100+50*mode,100+20*mode).copy().append("\n")
                .append(grid("cooling_hint")).append("\n").append(grid("magnet_hint"));
    }

    private Component fluidHint(int index) {
        if (index==HOT) return hotHint();
        if (index==COOLANT) return waterHint();
        if (index==HELIUM) return Component.translatable("machine.miststar.reservoir_in",
                new FluidStack(NuclearFuel.liquid(),1).getHoverName(),menu.liquidHelium(),menu.gasCapacity())
                .append("\n").append(coolingHint());
        boolean steam=index==STEAM;
        var sample=steam?SteamCycle.gasStack(menu.coolantIndex(),1):new FluidStack(NuclearFuel.fluid(index),1);
        var tip=Component.translatable((steam?menu.steamInput():index<2)?"machine.miststar.reservoir_in":"machine.miststar.reservoir_out",
                sample.getHoverName(),steam?menu.steam():menu.gas(index),
                steam?menu.steamCapacity():menu.gasCapacity());
        if (!steam) return tip.append("\n").append(grid("reactor_hint"));
        if (menu.fission()) return tip.append("\n").append(coolingFlow()).append("\n").append(grid("reactor_media"));
        if (menu.coolantIndex()!=0) return tip;
        if (menu.steamInput()) return tip.append("\n").append(grid("steam_first"));
        if (menu.gasTurbine()) return tip.append("\n").append(grid("recovery",SteamCycle.RECOVERY))
                .append("\n").append(Component.translatable("inspect.miststar.steam_rate",
                        menu.steamOutput(),menu.production()/SteamCycle.RECOVERY));
        if (boiling()) tip.append("\n").append(Component.translatable("inspect.miststar.steam_rate",
                menu.steamOutput(),menu.production()/SteamCycle.HEAT));
        return tip;
    }

    private Component gaugeHint(Banks layout,int x,int y) {
        if (y<TOP || y>=TOP+HEIGHT) return null;
        if (x>=ENERGY_X && x<ENERGY_X+METER_W)
            return computeTip(grid("stored",menu.energy(),GridPower.capacity(menu.tier,menu.generator)));
        if (x>=HEAT_X && x<HEAT_X+METER_W && heatBar())
            return menu.initialHeat()>0?grid("heat_batch",menu.heat(),menu.initialHeat()):grid("heat",menu.heat());
        for (int index=0;index<=HELIUM;index++) if (layout.visible(index)) {
            int offset=x-layout.x(index);
            if (offset>=0 && offset<TANK_W) return fluidHint(index);
        }
        return null;
    }

    Component gaugeHint(int x,int y) { return gaugeHint(banks(),x,y); }

    private Component coolingFlow() { return grid("coolant_flow",menu.coolingFlow(),menu.coolingDemand()); }

    private Component reactionHint() {
        return grid("reaction",menu.reactionRate()).copy().append("\n").append(grid("reaction_hint"));
    }

    private Component reactorHint() {
        var tip=grid("core_temp",menu.coreTemperature(),ReactorAccident.MELTDOWN).copy()
                .append("\n").append(grid("reactor_limit",ReactorAccident.MELTDOWN))
                .append("\n").append(coolingFlow()).append("\n").append(grid("reactor_media"))
                .append("\n").append(grid(boiling()?"reactor_steam":"reactor_direct"));
        if (!boiling()) tip.append("\n").append(grid("station_help",station(21),menu.production(),
                PowerStation.rate(menu.line(),menu.tier),menu.line().saving()+menu.line().recovery()));
        return tip;
    }

    private Component rotorHint() {
        var line=menu.line().id();
        int percent=menu.parts.percent(line);
        var required=menu.parts.required(line,0);
        return percent==0?grid("rotor_needed",required):grid("rotor_power",required,percent,menu.production());
    }

    private Component statusHint(Factories.Line line) {
        if (menu.fission()) return reactorHint();
        if (menu.paused()) return grid("rebuild",station(17));
        if (menu.rotorSlot>=0 && menu.parts.percent(line.id())==0) return rotorHint();
        if (boiling()) return Component.translatable("inspect.miststar.steam_rate",menu.steamOutput(),
                menu.production()/SteamCycle.HEAT);
        if (!line.id().isEmpty()) {
            var tip=grid("actual",menu.output()).copy().append("\n").append(grid("station_help",station(21),
                    menu.production(),PowerStation.rate(line,menu.tier),line.saving()+line.recovery()));
            if (menu.gasTurbine()) tip.append("\n").append(grid("burner_hint")).append("\n").append(grid("recovery",SteamCycle.RECOVERY));
            if (menu.fusion()) tip.append("\n").append(coolingHint());
            return tip;
        }
        if (menu.kind.equals(MachineGuide.HAND)) return grid("hand_hint");
        if (menu.rotorSlot>=0) return grid("actual",menu.output()).copy().append("\n").append(rotorHint());
        return menu.generator?grid("actual",menu.output()):grid("portable");
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        cycle.visible=menu.steamProducer();
        cycle.setMessage(grid(boiling()?"steam_mode":"electric_mode"));
        if (menu.nuclear) {
            increase.visible=decrease.visible=menu.fission();
            decrease.active=menu.reactionRate()>1;
            increase.active=menu.reactionRate()<100;
        }
        super.render(g,mx,my,partial);
        var layout=banks();
        int x=mx-leftPos,y=my-topPos;
        boolean inputLabel=y>=21 && y<TOP && x<layout.left();
        boolean outputLabel=y>=TOP+HEIGHT && y<TOP+HEIGHT+12 && x>=layout.right();
        Component tip=gaugeHint(layout,x,inputLabel || outputLabel?TOP:y);
        if (menu.fission() && y>=RATE_Y && y<RATE_Y+13 && x>=MINUS_X && x<PLUS_X+15) tip=reactionHint();
        else if (cycle.visible && cycle.isHovered()) tip=menu.fission()
                ?grid(boiling()?"reactor_direct":"reactor_steam").copy().append("\n").append(grid("reactor_media"))
                :grid(boiling()?"switch_power":"switch_steam");
        else if (portsOpen() && isHovering(BODY+30,fixedFaceY(),22,20,mx,my))
            tip=label(solarPanel()?"solar_top_help":"front_help");
        else if (menu.fission() && menu.overheating() && x>=layout.left() && x<layout.right()
                && y>=TOP+HEIGHT && y<102) tip=reactorHint();
        else if (tip==null) {
            if (y>=21 && y<TOP && x>=8 && x<BODY-8 ||
                    y>=TOP && y<TOP+HEIGHT && x>=layout.left() && x<layout.right()) tip=statusHint(menu.line());
            else if (hoveredSlot!=null) {
                if (!hoveredSlot.hasItem()) {
                    if (hoveredSlot.index==menu.batterySlot()) tip=grid("charge_help");
                    else if (hoveredSlot.index==0) tip=fuelHint(menu.line());
                    else if (hoveredSlot.index==menu.rotorSlot) tip=rotorHint();
                    else if (hoveredSlot.index==menu.magnetSlot) tip=coolingHint();
                    else if (spentSlot() && hoveredSlot.index==2) tip=Machines.item("spent_fuel_rod").getDescription();
                }
            } else if (y>=102 && y<124) {
                if (x>=156 && x<200) tip=grid("charge_help");
                else if (magnetSlot() && x>=103 && x<154) tip=coolingHint();
                else if (spentSlot() && x>=105 && x<130) tip=Machines.item("spent_fuel_rod").getDescription();
                else if (menu.rotorSlot>=0 && x>=58 && x<154) tip=rotorHint();
                else if (menu.gasTurbine() && x>=8 && x<58) tip=grid("burner_hint");
                else if (x>=8 && x<90 && menu.geothermal) tip=hotHint();
                else if (x>=8 && x<90 && menu.getSlot(0).isActive()) tip=fuelHint(menu.line());
            }
        }
        if (tip!=null) g.renderTooltip(font,font.split(tip,179),mx,my);
        else renderTooltip(g,mx,my);
    }

    private void center(GuiGraphics g,Component text,int x,int y,int width,int color) {
        fit(g,text,x,y,width,color,true);
    }

    private void reservoirs(GuiGraphics g,Banks layout) {
        for (int index=0;index<=HELIUM;index++) if (layout.visible(index)) {
            int x=layout.x(index);
            boolean in=layout.input(index);
            FluidStack sample;
            int amount,capacity,color;
            Component label;
            if (index==HOT) {
                sample=menu.hotFluid();
                amount=sample.getAmount();
                capacity=menu.heatCapacity();
                color=sample.isEmpty()?IN:IClientFluidTypeExtensions.of(sample.getFluid()).getTintColor(sample)|0xff000000;
                label=Component.literal("°C");
            } else if (index==HELIUM) {
                sample=new FluidStack(NuclearFuel.liquid(),1);
                amount=menu.liquidHelium();
                capacity=menu.gasCapacity();
                color=ReactorGases.tint(sample.getFluid());
                label=grid("liquid_helium");
            } else if (index==COOLANT) {
                sample=SteamCycle.liquidStack(menu.coolantIndex(),1);
                amount=menu.water();
                capacity=PowerTuning.waterCapacity();
                color=menu.coolantIndex()==0?0xff3f76e4:ReactorGases.tint(sample.getFluid());
                label=menu.coolantIndex()==0?grid("water_label"):sample.getHoverName();
                if (menu.fission() && menu.water()==0 && menu.steam()==0) label=grid("coolant");
                else if (menu.coolantIndex()!=0 && font.width(label)>layout.pitch()-1)
                    label=Component.literal(menu.coolantIndex()==1?"LN2":"LHe");
            } else {
                boolean steam=index==STEAM;
                sample=steam?SteamCycle.gasStack(menu.coolantIndex(),1):new FluidStack(NuclearFuel.fluid(index),1);
                amount=steam?menu.steam():menu.gas(index);
                capacity=steam?menu.steamCapacity():menu.gasCapacity();
                color=ReactorGases.tint(sample.getFluid());
                label=steam && menu.coolantIndex()==0?grid("steam_tag"):sample.getHoverName();
                if (steam && menu.fission() && menu.water()==0 && menu.steam()==0) label=grid("vapor");
                else if (steam && menu.coolantIndex()!=0 && font.width(label)>layout.pitch()-1)
                    label=Component.literal(menu.coolantIndex()==1?"N2":"He");
                if (!steam && font.width(label)>layout.pitch()-1)
                    label=Component.literal(index==0?"D":index==2?"He":"T");
            }
            tank(g,x,TOP,sample,amount,capacity,color,in?IN:OUT);
            center(g,label,x+10,in?23:89,layout.pitch()-1,in?0xff00567a:0xff8a3d00);
        }
        if (heatBar()) {
            meter(g,HEAT_X,TOP,menu.heat(),menu.initialHeat(),0xffe78328,OUT);
            // 余热小火苗。两根表比流体仓窄，名称与数值保留在悬浮提示里。
            meterIcon(g,HEAT_X,89,true);
        }
        meter(g,ENERGY_X,TOP,menu.energy(),GridPower.capacity(menu.tier,menu.generator),CHARGE,FE);
        meterIcon(g,ENERGY_X,89,false);
    }

    private void reactorReadout(GuiGraphics g,Banks layout,Component heading,boolean alert) {
        int temp=menu.coreTemperature(),limit=ReactorAccident.MELTDOWN;
        boolean hot=menu.overheating();
        int x=layout.left(),right=layout.right(),width=right-x-6,middle=(right+x)/2;
        int split=x+(BODY-8-x)*3/5;
        center(g,grid("core_temp",temp,limit),(x+split)/2,23,split-x-3,hot?0xffaa2115:0xff134151);
        Component state=hot?grid("reactor_hot"):temp>ReactorAccident.NORMAL?grid("reactor_recover"):heading;
        if (state==null) state=grid(menu.value(4)==0?"idle":boiling()?"steaming":"generating");
        center(g,state,(split+BODY-8)/2,23,BODY-8-split,hot || alert?0xff9e2911:0xff00594e);
        g.fill(x+3,TOP+3,right-3,TOP+6,0xff455461);
        int mark=Math.clamp((long)width*temp/limit,0,width);
        g.fill(x+3,TOP+3,x+3+mark,TOP+6,hot?0xffff7144:0xff8df8df);
        center(g,coolingFlow(),middle,TOP+9,width,hot?0xffff9576:0xffaee4ff);
        g.fill(x+4,TOP+21,right-4,TOP+22,0xff455461);
        if (!boiling()) center(g,Component.literal(menu.output()+" FE/t"),middle,TOP+25,width,0xffffdc7d);
        var vapor=grid(menu.coolantIndex()==0?"steam_tag":"vapor").copy().append(" "+menu.steamOutput()+" mB/t");
        center(g,vapor,middle,TOP+(boiling()?30:37),width,0xff8df8df);
        if (hot) center(g,grid("reactor_limit",limit),middle,89,width,0xffaa2115);
    }

    private void readout(GuiGraphics g,Banks layout) {
        boolean run=menu.value(4)!=0;
        boolean steam=boiling();
        boolean alert=menu.paused() || menu.condition()!=PowerStation.Condition.READY;
        int value=steam?menu.steamOutput():menu.output();
        Component heading=null;
        if (menu.paused()) heading=grid("rebuild",station(17));
        else if (menu.condition()==PowerStation.Condition.ROTOR)
            heading=grid("rotor_needed",menu.parts.required(menu.line().id(),0));
        else if (alert) heading=menu.condition().label();
        else if (menu.kind.equals(MachineGuide.HAND)) heading=grid("hand");
        else if (!menu.generator) heading=grid("portable");
        if (heading!=null && !menu.fission()) {
            int start=layout.inputs()==0?8:layout.left();
            center(g,heading,(BODY-8+start)/2,23,BODY-8-start,alert?0xff9e381a:0xff00594e);
        }

        int left=layout.left(),right=layout.right(),middle=(left+right)/2;
        int width=right-left-6;
        g.fill(left,TOP,right,TOP+50,0xffeeeeee);
        g.fill(left,TOP,right-1,TOP+49,DARK);
        g.fill(left+1,TOP+1,right-1,TOP+49,0xff222d36);
        if (menu.fission()) {
            reactorReadout(g,layout,heading,alert);
            return;
        }
        Component status=grid(menu.paused()?"paused":!run?"idle":!menu.generator?"flow":steam?"steaming":"generating");
        int ink=run?0xff8df8df:0xffc6cccb;
        if (!menu.generator || value<=0 || !run || menu.paused()) {
            center(g,status,middle,TOP+20,width,ink);
            return;
        }
        if (font.width(status)>width) {
            var rows=font.split(status,width);
            if (rows.size()==2) {
                for (int i=0;i<2;i++) g.drawString(font,rows.get(i),middle-font.width(rows.get(i))/2,TOP+2+i*10,ink,false);
            } else center(g,status,middle,TOP+8,width,ink);
        } else center(g,status,middle,TOP+8,width,ink);
        g.fill(left+5,TOP+22,right-5,TOP+23,0xff455461);
        String unit=steam?"mB/t":"FE/t";
        Component total=Component.literal(value+" "+unit);
        int color=0xffffdc7d;
        if (font.width(total)<=width) center(g,total,middle,TOP+30,width,color);
        else {
            center(g,Component.literal(Integer.toString(value)),middle,TOP+25,width,color);
            center(g,Component.literal(unit),middle,TOP+36,width,color);
        }
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        cycle.setX(leftPos+headerX()-50);
        int end=headerX()-(cycle.visible?54:4);
        center(g,getTitle(),(8+end)/2,9,end-8,DARK);
        var layout=banks();
        reservoirs(g,layout);
        readout(g,layout);
        if (menu.geothermal) {
            var fluid=menu.hotFluid();
            Component name=fluid.isEmpty()?grid("hot_fluid"):fluid.getHoverName().copy().append(" · "+menu.heatTemperature()+" °C");
            fit(g,name,8,109,144,0xff00567a,false);
        } else if (menu.getSlot(0).isActive()) {
            fit(g,grid(menu.tower()?"water":"fuel"),33,109,menu.rotorSlot>=0?23:55,0xff00567a,false);
        } else if (menu.gasTurbine()) fit(g,grid("burner_in"),8,109,46,0xff00567a,false);
        if (menu.rotorSlot>=0) {
            int percent=menu.parts.percent(menu.line().id());
            var value=percent>0?Component.literal(percent+"%"):grid("rotor_slot");
            fit(g,value,82,109,spentSlot() || magnetSlot()?22:66,percent>0?0xff3f3974:0xff9e381a,false);
        }
        if (!spentSlot() && magnetSlot()) fit(g,grid("magnet"),130,109,26,0xff3f3974,false);
        else if (spentSlot() && !magnetSlot()) center(g,grid("spent"),117,109,22,0xff8a3d00);
        center(g,grid("charge"),178,109,41,0xff155929);
        for (var slot:menu.slots) if (slot.isActive()) {
            boolean battery=slot.index==menu.batterySlot();
            well(g,slot.x,slot.y,battery?FE:slot.index==menu.rotorSlot || slot.index==menu.magnetSlot?PART_EDGE:
                    slot.index==0?IN:menu.nuclear && slot.index==2?OUT:0);
            if (battery && !slot.hasItem()) bolt(g,slot.x,slot.y);
        }
        g.fill(8,126,BODY-8,127,0xff999999);
        if (menu.fission()) {
            fit(g,playerInventoryTitle,(BODY-160)/2,129,MINUS_X-(BODY-160)/2-3,DARK,false);
            center(g,grid("reaction",menu.reactionRate()),(MINUS_X+15+PLUS_X)/2,129,PLUS_X-MINUS_X-19,DARK);
        } else g.drawString(font,playerInventoryTitle,(BODY-160)/2,129,DARK,false);
        g.pose().popPose();
    }
}
