package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

final class GridPowerEntity extends MachineLight implements MenuProvider {
    private static final int INPUT=1,OUTPUT=2,EXHAUST=3;
    final int tier;
    final String kind;
    final boolean generator;
    final int[] sides=new int[5];
    final SimpleContainer inventory;
    final RunningParts parts;
    final GridPowerCrank crank;
    final GridPowerWater tank;
    final GeothermalTank geothermal;
    final NuclearFuel nuclear;
    private final ReactorAccident.Core fission;
    final SteamCycle steam;
    // 停机后，只有待取出的产物继续开放橙口。单独剩下的原料仍可用手持气罐取回。
    private static final int PRODUCTS=3,RESIDUE=4;
    private int reactorPorts,steamPorts;
    private boolean computePort,signalPorts;
    private final ComputeLoad compute=new ComputeLoad();
    int energy,heat,heatRemainder;
    // 点火时锁定本批余热，停机、换插件和拆装均不重估。热液补充时含上一批结转的热量。
    private long initialHeat;
    private String station="";
    boolean pull,ambient;
    final boolean push=true;
    private boolean active,busy,flow,towerRunning;
    private long fusionStart=-1;
    private int fuelLeft,fluidFuelUsed,transferred,cellFlow,cursor,output;
    private PowerStation.Condition condition=PowerStation.Condition.READY;
    private long weatherAfter,weatherPosition=Long.MIN_VALUE;
    private WeatherControl.Area weatherOverride;
    private boolean dim;
    private long lastTick=Long.MIN_VALUE;

    GridPowerEntity(BlockPos pos,BlockState state) {
        super(GridPower.TYPE.get(),pos,state);
        var unit=(GridPower.Unit)state.getBlock();
        tier=unit.tier;
        kind=unit.kind;
        generator=unit.generator;
        parts=new RunningParts(this,kind,tier);
        crank=kind.equals(MachineGuide.HAND)?new GridPowerCrank():null;
        tank=kind.equals("solar_generator") && tier>=3?new GridPowerWater(this):null;
        ambient=kind.equals("solar_generator") || crank!=null;
        geothermal=kind.equals("geothermal_generator")?new GeothermalTank(this):null;
        nuclear=NuclearFuel.supports(kind,tier)?new NuclearFuel(this):null;
        fission=nuclear==null?null:new ReactorAccident.Core();
        steam=SteamCycle.supports(kind,tier)?new SteamCycle(this):null;
        inventory=new SimpleContainer(nuclear==null?2:tier==5?4:3);
        inventory.addListener(c->setChanged());
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public GridPowerMenu createMenu(int window,Inventory inv,Player player) {
        return new GridPowerMenu(window,inv,this,kind,tier);
    }

    // 太阳能板成塔后才有进水口，保留塔的收料开关，不在单板上开放水口
    private boolean canPull() { return generator && tier>=3 && crank==null; }

    ItemStack getItem(int slot) { return inventory.getItem(slot); }
    int capacity() { return GridPower.capacity(tier,generator); }
    int rate() { return PowerStation.rate(Factories.inspect(this),tier); }
    int production() { return production(Factories.inspect(this)); }
    int production(Factories.Line line) {
        int rated=PowerTuning.scale(PowerStation.production(line,kind,tier),parts.percent(line.id()));
        return line.id().equals("fusion")?NuclearFuel.power(rated,nuclear.cooling()):rated;
    }
    int output() { return output; }
    int reactionRate() { return fission==null?0:fission.rate; }
    int coreTemperature() { return fission==null?20:(int)fission.temperature; }
    boolean overheating() { return fission!=null && fission.rising; }
    int coolingDemand() { return fission==null?0:fission.demand; }
    int coolingFlow() { return fission==null?0:fission.flow; }
    void setReactionRate(int percent) {
        if (fission==null || level==null || level.isClientSide || !Factories.inspect(this).id().equals("fission")) return;
        fission.rate=Math.clamp(percent,1,100);
        setChanged();
    }
    long initialHeat() { return heat>0?Math.max(initialHeat,heat):0; }
    int water() { return steam==null?0:steam.water(); }
    boolean towerRunning() { return towerRunning; }
    PowerStation.Condition condition() { return condition; }
    FluidStack hotFluid() { return geothermal==null?FluidStack.EMPTY:geothermal.contents(); }
    private int coast;
    int fuelVisual;
    boolean active() { return active; }
    long fusionStart() { return fusionStart; }
    boolean turning() { return active || coast>0; }
    @Override int emission() { return turning()?working(kind,tier):0; }
    String station() { return station; }
    boolean paused(Factories.Line line) { return heat>0 && !station.isEmpty() && !station.equals(line.id()); }

    @Override public void setBlockState(BlockState state) {
        var before=getBlockState();
        super.setBlockState(state);
        if (level!=null && before.getValue(Machines.FACING)!=state.getValue(Machines.FACING)) invalidateCapabilities();
    }

    private int storedPort(int index,int mode) {
        if (mode==MachinePortState.REDSTONE && (!generator || tier<3 || crank!=null || index<2)) return 0;
        return MachinePortState.grid(generator,crank==null && (!kind.equals("solar_generator") || tank!=null),
                nuclear!=null || steam!=null).withCompute(nuclear!=null && tier==5).current(mode);
    }

    private boolean products() {
        return nuclear!=null && (nuclear.gas(2)>0 || nuclear.gas(3)>0 || !getItem(2).isEmpty());
    }

    MachinePortState portOptions(Factories.Line line) {
        return MachinePortState.grid(generator,!generator || GridPowerMenu.hasMaterialInput(kind,line),
                nuclear!=null && (NuclearFuel.type(line)!=0 || products()) || steam!=null && steam.hasOutput(line))
                .withCompute(ComputeLoad.demand(line.id(),tier)>0);
    }

    // 红石只接横向外壳，拆站时保留已选的红石面，重新组装后恢复
    boolean signalFace(int index,Factories.Line line) {
        return index>=2 && index<sides.length && tier>=3 && !line.id().isEmpty();
    }

    int portMode(int index,Factories.Line line) {
        if (sides[index]==MachinePortState.REDSTONE && !signalFace(index,line)) return 0;
        return portOptions(line).current(sides[index]);
    }

    int shownPort(int index) {
        if (index<2 && sides[index]==MachinePortState.REDSTONE) return 0;
        return shownMode(sides[index]);
    }

    // 额外外壳口也读已同步的通道位。客户端并不保存服务端的蒸汽量与制汽模式。
    int shownMode(int mode) {
        if (mode==MachinePortState.REDSTONE && !signalPorts) return 0;
        return MachinePortState.grid(generator,!ambient,reactorPorts!=0 && reactorPorts!=RESIDUE || (steamPorts&2)!=0)
                .withCompute(computePort).current(mode);
    }

    boolean reactorAccess() {
        if (nuclear==null) return false;
        if (level!=null && level.isClientSide) return reactorPorts!=0;
        return nuclear.residue() || level!=null && NuclearFuel.type(Factories.inspect(this))!=0;
    }

    boolean exhaustPort() {
        if (nuclear==null) return false;
        if (level!=null && level.isClientSide) return reactorPorts!=0 && reactorPorts!=RESIDUE;
        return products() || level!=null && NuclearFuel.type(Factories.inspect(this))!=0;
    }

    private void normalizePorts() {
        for (int i=0;i<sides.length;i++) sides[i]=storedPort(i,sides[i]);
    }

    void setPort(int index,int mode) {
        if (index<0 || index>=sides.length) return;
        // 已成型但尚未迎来首刻时也先对齐结构，避免下一刻作废刚从机头取得的接口。
        if (generator && tier>=3 && level!=null && !level.isClientSide && !isRemoved()) refreshPorts(Factories.inspect(this));
        if (mode==MachinePortState.REDSTONE && (!signalPorts || index<2)) return;
        int next=storedPort(index,mode);
        if (!FactoryPorts.allowed(this,index,next)) return;
        sides[index]=next;
        invalidateCapabilities();
        MachinePortState.changed(this,index);
        setChanged();
        updateLight(true);
    }

    boolean setting(int id) {
        if (busy) return false;
        if (id>=9 && id<=13) {
            int side=id-9;
            var line=Factories.inspect(this);
            var options=portOptions(line);
            int mode=portMode(side,line);
            do mode=options.next(mode,false,signalFace(side,line));
            while (mode!=0 && !FactoryPorts.allowed(this,side,mode));
            setPort(side,mode);
            return true;
        } else if (steam!=null && id==20 && !isRemoved() && level!=null && !level.isClientSide) {
            var line=Factories.inspect(this);
            if (!SteamCycle.produces(line.id())) return false;
            steam.toggle();
            refreshPorts(line);
        } else if (id==7 && canPull() && GridPowerMenu.hasMaterialInput(kind,Factories.inspect(this))) pull=!pull;
        else return false;
        setChanged();
        updateLight(true);
        return true;
    }

    private int sideIndex(Direction side) {
        if (level==null || side==null || isRemoved()) return -1;
        var front=getBlockState().getValue(Machines.FACING);
        // direct 会刷新机头绑定，成塔和拆塔当刻也要用刷新后的第一口朝向
        if (kind.equals("solar_generator") && (side==Direction.UP || side==front))
            return FactoryPorts.direct(this,side) && sides[0]!=0 && MachinePorts.side(this,front,0)==side?0:-1;
        for (int i=0;i<sides.length;i++) if (MachinePorts.side(front,i)==side)
            return (i<2 || sides[i]!=0) && FactoryPorts.direct(this,side) && sides[i]!=0?i:-1;
        return -1;
    }

    // 给水、蒸汽端口还要复核当前装配图。先查面设置，避免同一次查询重复扫描整座塔。
    int configured(Direction side) {
        int index=sideIndex(side);
        return index<0?0:generator?MachinePortState.gridBase(sides[index]):sides[index];
    }

    int mode(Direction side) {
        int i=sideIndex(side);
        if (i<0) return 0;
        int mode=sides[i];
        if (!generator || mode==0 || mode==OUTPUT) return mode;
        return MachinePortState.gridBase(level.isClientSide?shownPort(i):portMode(i,Factories.inspect(this)));
    }

    private int electric(Direction side) {
        int index=sideIndex(side);
        if (index<0) return 0;
        if (!generator) return sides[index];
        return MachinePortState.gridPower(sides[index])?OUTPUT:0;
    }

    // 直接接触机身的面沿用单机设定，外壳口只读自身配置，不能用逻辑方向回查或改写机身
    record Access(Direction side,FactoryPorts.Port port) {
        private static final Access[] LOCAL=java.util.Arrays.stream(Direction.values())
                .map(side->new Access(side,null)).toArray(Access[]::new);
        private static final Access NONE=new Access(null,null);

        static Access at(Direction side) { return side==null?NONE:LOCAL[side.ordinal()]; }
        Access(FactoryPorts.Port port) { this(port.side(),port); }

        private int relay(GridPowerEntity e) { return port.core()==e?port.mode():0; }
        int configured(GridPowerEntity e) { return port==null?e.configured(side):MachinePortState.gridBase(relay(e)); }
        int mode(GridPowerEntity e) { return port==null?e.mode(side):MachinePortState.gridBase(relay(e)); }
        int electric(GridPowerEntity e) {
            return port==null?e.electric(side):MachinePortState.gridPower(relay(e))?OUTPUT:0;
        }
        // 被动能力由外层复核，主动传输在邻居回调后、实际扣账前复核
        boolean live() { return port==null || port.open(); }
    }

    // 主动与被动、进出及物品充电共用整机的电量预算，换面不会补充余量
    private void refresh() {
        long now=level.getGameTime();
        if (lastTick==now) return;
        lastTick=now;
        transferred=0;
        fluidFuelUsed=0;
        cellFlow=0;
        fuelLeft=PowerTuning.ITEMS.get(tier);
    }

    private int remaining(int limit) { return Math.max(0,limit-transferred); }

    // 直连和电线共用箱间方向。只在真实转移后锁定，发电机供电和普通负载用电不占方向。
    boolean cellAllowed(boolean sending) {
        if (generator || isRemoved() || level==null || level.isClientSide) return false;
        refresh();
        return cellFlow==0 || cellFlow==(sending?OUTPUT:INPUT);
    }

    void cellMoved(boolean sending) {
        if (cellAllowed(sending)) cellFlow=sending?OUTPUT:INPUT;
    }

    private void transfer(int delta) {
        if (delta==0) return;
        transferred+=Math.abs(delta);
        energy+=delta;
        flow=true;
        setChanged();
    }

    IEnergyStorage power(Direction side) { return power(Access.at(side)); }
    IEnergyStorage factoryPower(FactoryPorts.Port port) { return port==null?null:power(new Access(port)); }

    private IEnergyStorage power(Access side) {
        int access=side.electric(this);
        return access==OUTPUT || access==INPUT && !generator?new Port(side,access):null;
    }

    private final class Port implements IEnergyStorage {
        private final Access side;
        private final int access;
        Port(Access side,int access) { this.side=side; this.access=access; }
        private boolean open() { return !busy && side.electric(GridPowerEntity.this)==access; }
        @Override public boolean canReceive() { return access==INPUT && open(); }
        @Override public boolean canExtract() { return access==OUTPUT && open(); }
        @Override public int getEnergyStored() { return open()?energy:0; }
        @Override public int getMaxEnergyStored() { return open()?Math.max(capacity(),energy):0; }

        @Override public int receiveEnergy(int amount,boolean simulate) {
            if (amount<=0 || !canReceive() || energy>=capacity() || !simulate && level.isClientSide) return 0;
            refresh();
            int n=Math.min(amount,Math.min(remaining(GridPower.rate(tier)),capacity()-energy));
            if (!simulate) transfer(n);
            return n;
        }

        @Override public int extractEnergy(int amount,boolean simulate) {
            if (amount<=0 || !canExtract() || !simulate && level.isClientSide) return 0;
            refresh();
            int n=Math.min(amount,energy);
            // 请求超出单机额度或配置了机组降额时复查结构，拆装不能刷新当刻已用额度
            int base=GridPower.rate(tier);
            if (n>remaining(base) || generator && PowerTuning.percent("transfer")<100)
                n=Math.min(n,remaining(generator?rate():base));
            if (!simulate) transfer(-n);
            return n;
        }
    }

    IItemHandler fuelPort(Direction side) { return fuelPort(Access.at(side)); }
    IItemHandler factoryFuel(FactoryPorts.Port port) { return port==null?null:fuelPort(new Access(port)); }

    private IItemHandler fuelPort(Access side) {
        if (!generator || tank!=null || crank!=null || geothermal!=null) return null;
        int access=side.mode(this);
        if (access==EXHAUST) return nuclear!=null && exhaustPort()?spentPort(side):null;
        if (access!=INPUT) return null;
        return new IItemHandler() {
            private boolean open(int slot) { return slot==0 && !busy && side.mode(GridPowerEntity.this)==INPUT; }
            @Override public int getSlots() { return 1; }
            @Override public ItemStack getStackInSlot(int slot) { return open(slot)?getItem(0).copy():ItemStack.EMPTY; }
            @Override public int getSlotLimit(int slot) { return open(slot)?inventory.getMaxStackSize():0; }
            @Override public boolean isItemValid(int slot,ItemStack stack) {
                return open(slot) && PowerStation.accepts(Factories.inspect(GridPowerEntity.this),kind,stack);
            }
            @Override public ItemStack extractItem(int slot,int amount,boolean simulate) { return ItemStack.EMPTY; }
            @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
                if (!isItemValid(slot,stack) || !simulate && level.isClientSide) return stack;
                refresh();
                return insertFuel(stack,simulate);
            }
        };
    }

    private IItemHandler spentPort(Access side) {
        return new IItemHandler() {
            private boolean open(int slot) {
                return slot==0 && !busy && side.mode(GridPowerEntity.this)==EXHAUST && exhaustPort();
            }
            @Override public int getSlots() { return 1; }
            @Override public ItemStack getStackInSlot(int slot) { return open(slot)?getItem(2).copy():ItemStack.EMPTY; }
            @Override public int getSlotLimit(int slot) { return open(slot)?inventory.getMaxStackSize():0; }
            @Override public boolean isItemValid(int slot,ItemStack stack) { return false; }
            @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) { return stack; }
            @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
                if (amount<=0 || !open(slot) || !simulate && level.isClientSide) return ItemStack.EMPTY;
                refresh();
                int n=Math.min(amount,Math.min(fuelLeft,getItem(2).getCount()));
                if (n<=0) return ItemStack.EMPTY;
                if (simulate) return getItem(2).copyWithCount(n);
                fuelLeft-=n;
                return inventory.removeItem(2,n);
            }
        };
    }

    private boolean sendSpent(IItemHandler target) {
        int n=Math.min(fuelLeft,getItem(2).getCount());
        if (n<=0) return false;
        var remaining=ItemHandlerHelper.insertItemStacked(target,getItem(2).copyWithCount(n),false);
        int sent=n-Math.clamp(remaining.getCount(),0,n);
        if (sent==0) return false;
        inventory.removeItem(2,sent);
        fuelLeft-=sent;
        return true;
    }

    boolean waterOpen(Direction side,boolean internal) {
        return waterOpen(Access.at(side),internal);
    }

    boolean waterOpen(Access side,boolean internal) {
        return steam!=null && (internal?side.live():!busy) && side.configured(this)==INPUT
                && steam.canFillWater(Factories.inspect(this));
    }

    boolean condensateOpen(Access side,boolean internal) {
        return steam!=null && !isRemoved() && (internal?side.live():!busy) && side.configured(this)==EXHAUST
                && steam.acceptsSteam(Factories.inspect(this));
    }

    IFluidHandler gasPort(Direction face) { return gasPort(Access.at(face)); }
    IFluidHandler factoryGas(FactoryPorts.Port port) { return port==null?null:gasPort(new Access(port)); }

    private IFluidHandler gasPort(Access face) {
        if (kind.equals("generator") && face.configured(this)==INPUT) {
            var line=Factories.inspect(this);
            if (GridHydrogen.accepts(this,line)) return new GridHydrogen(this,face,true,line.id().equals(GridHydrogen.STATION));
        }
        return SteamCycle.join(nuclear==null?null:nuclear.port(face),steam==null?null:steam.port(face));
    }

    // 预热和工作不能混用站型收益，燃气与燃油共用整机本刻输送预算。
    int burnFluid(Factories.Line line,GridHydrogen.Fuel fuel,int amount,boolean execute) {
        if (amount<=0 || heat!=0 || !getItem(0).isEmpty() || energy>=capacity() || !redstoneAllowed(line,sides)
                || parts.percent(line.id())==0) return 0;
        refresh();
        int perUnit=fuel.energy(line);
        int n=Math.min(amount,TankTuning.rate(fuel.gas(),tier)-fluidFuelUsed);
        n=Math.min(n,Math.min(Integer.MAX_VALUE/perUnit,Math.ceilDiv(capacity()-energy,perUnit)));
        if (n<=0) return 0;
        if (execute) {
            fluidFuelUsed+=n;
            heat=n*perUnit;
            initialHeat=heat;
            fuelVisual=-net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(fuel.fluid());
            station=line.id();
            setChanged();
        }
        return n;
    }

    IFluidHandler fluidPort(Direction face) { return fluidPort(Access.at(face)); }
    IFluidHandler factoryFluid(FactoryPorts.Port port) { return port==null?null:fluidPort(new Access(port)); }

    private IFluidHandler fluidPort(Access face) {
        int access=face.configured(this);
        if (access!=INPUT && access!=EXHAUST) return null;
        if (access==INPUT) {
            if (tank!=null) return tank.port(face);
            if (kind.equals("generator")) {
                var line=Factories.inspect(this);
                if (GridHydrogen.accepts(this,line)) {
                    boolean turbine=line.id().equals(GridHydrogen.STATION);
                    var burners=SteamCycle.join(new GridHydrogen(this,face,true,turbine),new GridHydrogen(this,face,false,turbine));
                    return turbine?SteamCycle.join(burners,steam.feed.port(face)):burners;
                }
                if (line.id().equals("fusion")) return SteamCycle.join(gasPort(face),nuclear.coolantPort(face));
            }
            var water=steam==null?null:steam.feed.port(face);
            if (geothermal!=null) return SteamCycle.join(geothermal.port(face),water);
            if (water!=null) return water;
        }
        var gas=gasPort(face);
        return access==EXHAUST && steam!=null?SteamCycle.join(steam.feed.outlet(face),gas):gas;
    }

    boolean hotOpen(Direction side,boolean internal) {
        return hotOpen(Access.at(side),internal);
    }

    boolean hotOpen(Access side,boolean internal) {
        return (internal?side.live():!busy) && side.mode(this)==INPUT;
    }

    boolean canHandleFluid() { return !busy && !isRemoved(); }

    // 只清未用的进料，保留已经计入的热量和本批核反应已投入的燃料
    boolean discardFeed(GridPowerMenu.Feed feed,FluidStack displayedHot) {
        if (!generator || level==null || level.isClientSide || !canHandleFluid()) return false;
        var line=Factories.inspect(this);
        boolean discarded=switch (feed) {
            case DEUTERIUM,TRITIUM,LIQUID_HELIUM -> nuclear!=null && nuclear.discardFeed(feed);
            case STEAM -> steam!=null && steam.discardSteam(line);
            case WATER -> steam!=null && !steam.acceptsSteam(line) && steam.discardWater();
            case HOT -> geothermal!=null && geothermal.discard(displayedHot);
        };
        if (!discarded) return false;
        if (refreshPorts(line)) updateLight(true);
        setChanged();
        return true;
    }

    private ItemStack insertFuel(ItemStack stack,boolean simulate) {
        var current=getItem(0);
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(stack,current)) return stack;
        int n=Math.min(fuelLeft,Math.min(stack.getCount(),inventory.getMaxStackSize(stack)-current.getCount()));
        if (n<=0) return stack;
        if (!simulate) {
            fuelLeft-=n;
            inventory.setItem(0,stack.copyWithCount(n+current.getCount()));
        }
        return stack.copyWithCount(stack.getCount()-n);
    }

    private void pullFuel(Access side,IItemHandler from,Factories.Line line) {
        for (int slot=0;slot<from.getSlots() && fuelLeft>0;slot++) {
            var offered=from.extractItem(slot,fuelLeft,true);
            if (!PowerStation.accepts(line,kind,offered)) continue;
            int count=offered.getCount()-insertFuel(offered,true).getCount();
            if (count<=0) continue;
            if (!side.live() || side.mode(this)!=INPUT) return;
            var actual=from.extractItem(slot,count,false);
            if (actual.isEmpty()) continue;
            // 发生变化的槽位按实际物品重新判断，无法原路放回时在本机掉落
            var remainder=PowerStation.accepts(line,kind,actual)?insertFuel(actual,false):actual;
            if (!remainder.isEmpty()) Block.popResource(level,worldPosition,from.insertItem(slot,remainder,false));
        }
    }

    private PowerStation.Condition environment(Factories.Line line) {
        if (kind.equals("solar_generator") && level instanceof ServerLevel world) {
            long day=world.dimensionType().fixedTime().orElse(world.getDayTime());
            if (!world.dimensionType().hasSkyLight() || Math.floorMod(day,24000)>=12000)
                return PowerStation.Condition.NIGHT;
            var top=worldPosition.above();
            if (line.id().equals("solar")) {
                var face=getBlockState().getValue(Machines.FACING);
                var light=PowerStation.mirrors(world,worldPosition,face);
                if (!light.available()) return light;
                top=PowerStation.towerTop(worldPosition,face);
            } else {
                var light=PowerStation.sunlight(world,top);
                if (!light.available()) return light;
            }
            // 天光和全局降水立即生效，局地云层错开采样，调试天气覆盖切换时立即刷新。
            long now=level.getGameTime();
            var area=WeatherControl.area(world,top);
            if (now>=weatherAfter || weatherOverride!=area || weatherPosition!=top.asLong()) {
                weatherOverride=area;
                weatherPosition=top.asLong();
                dim=PowerStation.overcast(world,top);
                weatherAfter=now+20-Math.floorMod(now+worldPosition.hashCode(),20);
            }
            return dim || area==null && world.isRaining()?PowerStation.Condition.DIM:PowerStation.Condition.READY;
        }
        return switch (line.id()) {
            case "wind","hydro" -> PowerStation.rotor(level,worldPosition,getBlockState().getValue(Machines.FACING),line.id(),true);
            default -> PowerStation.Condition.READY;
        };
    }

    private int releaseHeat(Factories.Line line,int limit,boolean oldSingle) {
        long credit=1000L*heat+heatRemainder;
        long missing=1000L*limit-credit;
        long added=0;
        if (!oldSingle && missing>0) {
            int perBucket=geothermal.yieldFE(line);
            if (perBucket<=0 && heat==0) condition=PowerStation.Condition.HOT_FLUID;
            if (perBucket>0) fuelVisual=-net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(geothermal.fluidType());
            added=geothermal.consume(missing,perBucket);
            credit+=added;
            if (added>0) {
                station=line.id();
                initialHeat=credit/1000;
            }
        }
        int produced=(int)Math.min(limit,credit/1000);
        heat=(int)(credit/1000-produced);
        heatRemainder=(int)(credit%1000);
        // 小于 1 FE 的零头只参与下一次相加，不再享受机组或插件加成。
        if (heat==0) station="";
        if (produced>0 || added>0) setChanged();
        return produced;
    }

    private int generate(Factories.Line line) {
        if (crank!=null) return crank.generate(this);
        // 装饰成型时不能自动回退到单机发电，已存电量仍可输出。
        if (line.id().isEmpty() && Factories.displayOnly(this)) {
            condition=PowerStation.Condition.DISPLAY_ONLY;
            return 0;
        }
        // 按成型后的机组校验轮组，换件只改变释放速率，已点燃的燃料总热量保持不变
        int percent=parts.percent(line.id());
        if (percent==0) {
            condition=PowerStation.Condition.ROTOR;
            return 0;
        }
        boolean tower=tank!=null && line.id().equals("solar");
        if (tower) tank.emptyBucket();
        boolean boiler=steam!=null && steam.boiling(line);
        boolean useSteam=steam!=null && steam.amount()>0 && steam.acceptsSteam(line);
        // 单机余热仍按原有额度结算。汽轮优先用汽，锅炉则只把旧热转为蒸汽，不能借此点燃新燃料。
        boolean oldSingle=heat>0 && station.isEmpty() && !line.id().isEmpty();
        if (oldSingle && boiler && steam.coolantIndex()!=0) boiler=false;
        if (oldSingle && !boiler && !useSteam) line=Factories.NONE;
        condition=environment(line);
        if (!condition.available() || paused(line)) return 0;
        int rated=PowerTuning.scale(PowerStation.production(line,kind,tier),percent);
        if (line.id().equals("fusion")) rated=NuclearFuel.power(rated,nuclear.cooling());
        if (condition==PowerStation.Condition.DIM) rated/=2;
        if (line.id().equals("fission") && !oldSingle) return react(line,rated,boiler);
        // 热量只能走一条路径。外送时不要求电池有空位，也不额外收取直接发电的塔用水。
        if (boiler) {
            if (steam.amount()>=steam.capacity()) condition=PowerStation.Condition.STEAM_FULL;
            else if (water()==0) condition=PowerStation.Condition.WATER;
            else {
                int budget=steam.budget(rated);
                if (oldSingle) {
                    int n=Math.min(budget,Math.min(heat,GridPower.production(kind,tier)));
                    heat-=n;
                    steam.boil(n);
                } else if (budget>0) {
                    int released=tower?budget:geothermal!=null?releaseHeat(line,budget,false):burn(line,budget);
                    steam.boil(released);
                }
            }
            return 0;
        }
        if (tower && water()<PowerTuning.waterUse()) {
            condition=PowerStation.Condition.WATER;
            return 0;
        }
        int limit=Math.min(rated,capacity()-energy);
        if (limit<=0) return 0;
        if (line.id().equals("fusion")) {
            if (nuclear==null || !nuclear.ready(NuclearFuel.FUSION)) {
                condition=PowerStation.Condition.REACTOR_FULL;
                return 0;
            }
            if (heat==0 && (nuclear.gas(0)<NuclearFuel.BATCH || nuclear.gas(1)<NuclearFuel.BATCH)
                    && !PowerStation.accepts(line,kind,getItem(0))) return 0;
            // 只缩减本刻可释放的热量，保留本批燃料和待结算的氦气
            int allowance=compute.advance(this,ComputeLoad.demand(line.id(),tier),rated);
            if (allowance<0) {
                condition=PowerStation.Condition.COMPUTE;
                return 0;
            }
            if (allowance==0) {
                setChanged();
                return 0;
            }
            limit=Math.min(limit,allowance);
        }
        int produced;
        if (useSteam) produced=steam.consume(limit);
        else if (geothermal!=null) produced=releaseHeat(line,limit,oldSingle);
        else if (PowerStation.renewable(line,kind)) {
            if (tower) tank.amount-=PowerTuning.waterUse();
            produced=limit;
        } else {
            // 刚成型的机组只能在本刻结清旧单机余热。下一批必须重查机组条件、热值和功率。
            produced=burn(line,oldSingle?Math.min(limit,heat):limit);
        }
        if (produced>0) {
            energy+=produced;
            if (line.id().equals(GridHydrogen.STATION)) steam.recover(produced);
            setChanged();
        }
        return produced;
    }

    private int react(Factories.Line line,int rated,boolean boiler) {
        int limit=ReactorAccident.rated(rated,fission.rate);
        if (water()<=0 || steam.amount()>=steam.capacity()) {
            fission.blocked(steam,limit,boiler);
            condition=water()<=0?PowerStation.Condition.COOLING:PowerStation.Condition.STEAM_FULL;
            return 0;
        }
        if (!boiler) limit=(int)Math.min(limit,Math.max(0L,(long)capacity()-energy)*8/7);
        if (limit<=0) return 0;
        int released=burn(line,limit);
        if (released==0) return 0;
        int generated=fission.exchange(steam,released,boiler);
        energy+=generated;
        setChanged();
        return generated;
    }

    private int burn(Factories.Line line,int limit) {
        int reactor=NuclearFuel.type(line);
        int produced=0;
        do {
            if (reactor!=0 && (nuclear==null || !nuclear.ready(reactor))) {
                if (produced==0) condition=PowerStation.Condition.REACTOR_FULL;
                break;
            }
            if (heat==0) {
                int batch=reactor==0?PowerStation.yieldFE(line,kind,tier,getItem(0)):nuclear.start(line);
                if (batch==0) break;
                if (reactor==0) {
                    fuelVisual=net.minecraft.world.item.Item.getId(getItem(0).getItem());
                    inventory.removeItem(0,1);
                }
                heat=batch;
                initialHeat=batch;
                station=line.id();
            }
            int n=Math.min(limit-produced,heat);
            heat-=n;
            produced+=n;
            if (heat==0) {
                station="";
                if (reactor!=0) {
                    int previous=reactor==NuclearFuel.FUSION?nuclear.cooling():0;
                    nuclear.complete();
                    if (reactor==NuclearFuel.FUSION && previous!=nuclear.cooling()) break;
                }
            }
        // 火力和生物质单机也可用槽中下一件燃料补足本刻缺口。恰好满额时不提前点火。
        } while (produced<limit && (!line.id().isEmpty() || kind.equals("generator") || kind.equals("biomass_generator")));
        return produced;
    }

    private void charge(int limit) {
        var stack=getItem(1);
        int transferLeft=remaining(limit);
        if (transferLeft==0 || energy==0 || stack.isEmpty()) return;
        var battery=stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (battery!=null && battery.canReceive()) send(battery,transferLeft);
    }

    private void send(IEnergyStorage target,int allowance) {
        int offer=Math.min(energy,allowance);
        if (offer>0) transfer(-Math.clamp(target.receiveEnergy(offer,false),0,offer));
    }

    private void connect(Access side,FactoryPorts.Neighbor neighbor,int allowance,boolean sending) {
        var pos=neighbor.pos();
        var endpoint=level.getBlockEntity(pos);
        var targetFace=neighbor.face().getOpposite();
        // 岚星电线统一按网络调度。两台岚星设备直连时由输出端送电，蓝口另可从外部被动电源抽取。
        if (endpoint instanceof ConduitEntity || !sending && (endpoint instanceof GridPowerEntity
                || endpoint instanceof Factories.Anchor || endpoint instanceof StoragePort
                || FactoryPorts.port(level,pos,targetFace)!=null)) return;
        var target=level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,targetFace);
        if (target==null) return;
        boolean accepts=target.canReceive(),supplies=target.canExtract();
        if (sending && !accepts || !sending && !supplies) return;
        var cell=StorageTransfer.cell(endpoint);
        boolean between=!generator && (cell!=null || accepts && supplies);
        if (between && (!cellAllowed(sending) || !StorageTransfer.cellAllowed(cell,!sending))) return;
        if (!side.live() || side.electric(this)!=(sending?OUTPUT:INPUT)) return;
        int before=transferred;
        if (sending) send(target,allowance);
        else {
            int request=Math.min(allowance,capacity()-energy);
            if (request>0) transfer(Math.clamp(target.extractEnergy(request,false),0,request));
        }
        if (between && transferred!=before) {
            cellMoved(sending);
            StorageTransfer.cellMoved(cell,!sending);
        }
    }

    // 依次轮换已加载邻居，只按对端实际接收或交付的数量扣账
    private void neighbors(Factories.Line line,int limit) {
        var front=getBlockState().getValue(Machines.FACING);
        var routes=line.id().isEmpty()?null:FactoryPorts.routes(this,front);
        int count=routes==null?sides.length:routes.count();
        if (count==0) return;
        boolean waterIn=steam!=null && steam.canFillWater(line);
        boolean steamIn=steam!=null && steam.acceptsSteam(line);
        cursor%=count;
        int first=cursor;
        for (int i=0;i<count;i++) {
            int index=(first+i)%count;
            int raw=routes==null?portMode(index,line):routes.mode(index);
            int mode=generator?MachinePortState.gridBase(raw):raw;
            if (mode==0) continue;
            boolean sending=generator?MachinePortState.gridPower(raw):mode==OUTPUT;
            boolean power=remaining(limit)>0 && (sending?energy>0:!generator && mode==INPUT && energy<capacity());
            boolean material=mode==INPUT && generator && pull;
            boolean exhaust=mode==EXHAUST;
            boolean gasOut=exhaust && nuclear!=null && nuclear.hasGas();
            boolean steamOut=exhaust && steam!=null && steam.exhaust(line) && steam.canSend();
            boolean waterOut=exhaust && steamIn && steam.feed.canSend();
            boolean rod=exhaust && nuclear!=null && fuelLeft>0 && !getItem(2).isEmpty();
            if (!power && !material && !gasOut && !steamOut && !waterOut && !rod) continue;
            var neighbor=routes==null?FactoryPorts.neighbor(this,front,index):routes.neighbor(index);
            if (neighbor==null || !level.hasChunkAt(neighbor.pos())) continue;
            var port=routes==null?null:routes.port(index);
            if (routes!=null && index>=2 && port==null) continue;
            var face=port==null?Access.at(neighbor.face()):new Access(port);
            var target=neighbor.face().getOpposite();
            // 同面送电独立于物料收发，关闭主动抽料或没有待排产物时也能送电
            if (power) {
                int before=transferred;
                connect(face,neighbor,remaining(limit),sending);
                if (transferred!=before && cursor==first) cursor=(index+1)%count;
            }
            if (exhaust) {
                boolean changed=false;
                if (waterOut) {
                    var to=level.getCapability(Capabilities.FluidHandler.BLOCK,neighbor.pos(),target);
                    if (to!=null) changed=steam.feed.send(face,to);
                }
                if (gasOut || steamOut) {
                    var to=ReactorGases.neighbor(level,neighbor.pos(),target);
                    if (to!=null) {
                        if (gasOut) changed=nuclear.send(face,to);
                        if (steamOut) changed|=steam.send(face,to);
                    }
                }
                if (rod) {
                    var to=level.getCapability(Capabilities.ItemHandler.BLOCK,neighbor.pos(),target);
                    if (to!=null && face.live() && face.mode(this)==EXHAUST) changed|=sendSpent(to);
                }
                if (changed && cursor==first) cursor=(index+1)%count;
                continue;
            }
            if (!material) continue;
            boolean water=waterIn && steam.feed.needsWater();
            boolean hot=geothermal!=null && geothermal.needsFluid();
            boolean vapor=steamIn && steam.needsSteam();
            boolean gas=nuclear!=null && NuclearFuel.type(line)==NuclearFuel.FUSION && nuclear.needsGas();
            boolean combustion=heat==0 && getItem(0).isEmpty() && energy<capacity() && parts.percent(line.id())>0
                    && GridHydrogen.accepts(this,line);
            boolean coolant=nuclear!=null && line.id().equals("fusion") && nuclear.coolant()<PowerTuning.gasCapacity();
            boolean turbine=line.id().equals(GridHydrogen.STATION);
            var stack=getItem(0);
            boolean items=fuelLeft>0 && geothermal==null && !turbine && !PowerStation.renewable(line,kind)
                    && (stack.isEmpty() || stack.getCount()<stack.getMaxStackSize());
            if (water || hot || coolant || combustion) {
                var from=level.getCapability(Capabilities.FluidHandler.BLOCK,neighbor.pos(),target);
                if (from!=null) {
                    int oldWater=water(),oldHot=hot?geothermal.amount():0;
                    if (water) steam.feed.pull(face,from);
                    if (hot) geothermal.pull(face,from);
                    if (coolant && nuclear.pullCoolant(face,from) && cursor==first) cursor=(index+1)%count;
                    if (combustion && new GridHydrogen(this,face,false,turbine).pull(from,line) && cursor==first)
                        cursor=(index+1)%count;
                    if ((oldWater!=water() || hot && oldHot!=geothermal.amount()) && cursor==first)
                        cursor=(index+1)%count;
                }
            }
            if (gas || vapor || combustion && heat==0) {
                var from=ReactorGases.neighbor(level,neighbor.pos(),target);
                if (from!=null && (combustion?new GridHydrogen(this,face,true,turbine).pull(from,line)
                        :gas?nuclear.pull(face,from):steam.pull(face,from)) && cursor==first)
                    cursor=(index+1)%count;
            }
            if (items) {
                int before=fuelLeft;
                var inventory=level.getCapability(Capabilities.ItemHandler.BLOCK,neighbor.pos(),target);
                if (inventory!=null) pullFuel(face,inventory,line);
                if (before!=fuelLeft && cursor==first) cursor=(index+1)%count;
            }
        }
    }

    private boolean refreshPorts(Factories.Line line) {
        boolean noInput=generator && !GridPowerMenu.hasMaterialInput(kind,line);
        int reactor=nuclear==null?0:NuclearFuel.type(line);
        if (reactor==0 && nuclear!=null && nuclear.residue()) reactor=products()?PRODUCTS:RESIDUE;
        int cycle=steam==null?0:steam.ports(line);
        boolean requires=ComputeLoad.demand(line.id(),tier)>0;
        boolean signal=tier>=3 && !line.id().isEmpty();
        boolean switched=ambient!=noInput || reactorPorts!=reactor || steamPorts!=cycle || computePort!=requires || signalPorts!=signal;
        if (switched) {
            ambient=noInput;
            reactorPorts=reactor;
            steamPorts=cycle;
            computePort=requires;
            signalPorts=signal;
            invalidateCapabilities();
            for (int i=0;i<sides.length;i++)
                if (sides[i]!=0 && sides[i]!=OUTPUT) MachinePortState.changed(this,i);
            FactoryPorts.refreshModes(this);
        }
        return switched;
    }

    void tick() {
        if (busy || isRemoved() || level==null || level.isClientSide) return;
        if (!generator && Factories.auxiliary(this)) {
            if (active) {
                active=flow=false;
                updateLight(true);
            }
            return;
        }
        refresh();
        int visual=fuelVisual;
        var line=crank!=null?Factories.NONE:Factories.inspect(this);
        boolean reactor=line.id().equals("fission") && fission!=null;
        if (fission!=null) fission.begin();
        boolean switched=refreshPorts(line);
        if (steam!=null) steam.begin();
        // 红石停机保留当前燃料、余热及算力余数，暂停发电、制汽、充电与主动收发
        if (generator && !redstoneAllowed(line,sides)) {
            condition=PowerStation.Condition.REDSTONE;
            if (crank!=null) crank.stop();
            boolean changed=turning() || switched;
            active=flow=towerRunning=false;
            output=coast=0;
            if (reactor && fission.update(this,(ServerLevel)level)) return;
            fusionStart=-1;
            updateLight(changed);
            return;
        }
        if (crank!=null) condition=PowerStation.Condition.READY;
        int limit=PowerStation.rate(line,tier);
        // 组件刚装齐时，核心可能仍在释放单机余热。仅在聚变燃料实际供电后同步一次点火时刻。
        boolean fusing=line.id().equals("fusion") && (heat==0 || !station.isEmpty());
        output=generator?generate(line):0;
        if (reactor && fission.update(this,(ServerLevel)level)) return;
        fusing&=output>0;
        boolean ignitionChanged=fusing!=(fusionStart>=0);
        if (ignitionChanged) fusionStart=fusing?level.getGameTime():-1;
        boolean boiling=steam!=null && steam.output()>0;
        towerRunning=(output>0 || boiling) && line.id().equals("solar");
        // 对端回调期间关闭本机外部接口，防止环路重复读取尚未扣除的电量
        busy=true;
        try {
            charge(limit);
            boolean intake=pull && !ambient && (!line.id().isEmpty() || MachinePortState.transfers(sides,true,false));
            if (intake || !generator || energy>0 || nuclear!=null && (nuclear.hasGas() || !getItem(2).isEmpty())
                    || steam!=null && (steam.exhaust(line) && steam.canSend()
                    || steam.acceptsSteam(line) && steam.feed.canSend())) neighbors(line,limit);
        } finally {
            busy=false;
        }
        boolean running=generator?output>0 || boiling:flow;
        flow=false;
        // 手摇包晚到时仅维持曲柄和照明。发电、缓存与界面读数仍以实际输出为准。
        boolean previous=turning();
        coast=crank==null || running?0:active?3:Math.max(0,coast-1);
        if (active!=running || ignitionChanged || switched || previous!=(running || coast>0) || visual!=fuelVisual) {
            active=running;
            updateLight(true);
        }
    }

    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        components.get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE);
        // 放置回调单独恢复物品上的磨损或电量，方块不能再持有另一份过期读数。
        components.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        ContainerHelper.saveAllItems(tag,inventory.getItems(),lookup);
        parts.save(tag,lookup);
        tag.putInt("Energy",energy);
        if (steam!=null) steam.save(tag);
        if (fission!=null) fission.save(tag);
        if (geothermal!=null) {
            geothermal.save(tag,lookup);
            tag.putInt("HeatRemainder",heatRemainder);
        }
        tag.putInt("Heat",heat);
        if (heat>0) tag.putLong("InitialHeat",initialHeat());
        if (heat>0 && fuelVisual!=0) {
            var registry=fuelVisual>0?net.minecraft.core.registries.BuiltInRegistries.ITEM:net.minecraft.core.registries.BuiltInRegistries.FLUID;
            var key=registry.getHolder(Math.abs(fuelVisual));
            key.ifPresent(value->tag.putString(fuelVisual>0?"FuelItem":"FuelFluid",value.key().location().toString()));
        }
        if (!station.isEmpty()) tag.putString("Station",station);
        if (nuclear!=null) nuclear.save(tag);
        compute.save(tag);
        tag.putBoolean("Pull",pull);
        tag.putBoolean("Push",push);
        tag.putIntArray("Sides",(standaloneSides==null?sides:standaloneSides).clone());
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if (tag.contains("Active")) {
            active=tag.getBoolean("Active");
            parts.receive(tag);
            fusionStart=tag.contains("FusionStart")?tag.getLong("FusionStart"):-1;
            coast=tag.getBoolean("Turning")?1:0;
            fuelVisual=tag.getInt("FuelVisual");
            if (tag.contains("Ports")) {
                int bits=tag.getInt("Ports");
                MachinePortState.decode(bits,sides);
                normalizePorts();
                pull=canPull() && (bits&1024)!=0;
                ambient=(bits&4096)!=0;
                signalPorts=(bits&32768)!=0;
                reactorPorts=(bits&16384)!=0?RESIDUE:(bits&8192)!=0?1:0;
                steamPorts=tag.getByte("SteamPorts");
                computePort=tag.getBoolean("ComputePort");
            }
            return;
        }
        inventory.getItems().clear();
        ContainerHelper.loadAllItems(tag,inventory.getItems(),lookup);
        parts.load(tag,lookup);
        energy=Math.max(0,tag.getInt("Energy"));
        if (steam!=null) steam.load(tag);
        if (fission!=null) fission.load(tag);
        if (geothermal!=null) {
            inventory.getItems().set(0,ItemStack.EMPTY);
            geothermal.load(tag,lookup);
            heatRemainder=Math.clamp(tag.getInt("HeatRemainder"),0,999);
        }
        heat=generator && crank==null && !kind.equals("solar_generator")?Math.max(0,tag.getInt("Heat")):0;
        initialHeat=heat==0?0:Math.clamp(tag.getLong("InitialHeat"),(long)heat,0xffffffffL);
        var fuelKey=net.minecraft.resources.ResourceLocation.tryParse(tag.getString(tag.contains("FuelItem")?"FuelItem":"FuelFluid"));
        fuelVisual=0;
        if (heat>0 && fuelKey!=null) {
            var ids=net.minecraft.core.registries.BuiltInRegistries.ITEM;
            var liquids=net.minecraft.core.registries.BuiltInRegistries.FLUID;
            fuelVisual=tag.contains("FuelItem")?ids.getId(ids.get(fuelKey)):-liquids.getId(liquids.get(fuelKey));
        }
        station=heat==0?"":tag.getString("Station");
        if (nuclear!=null) nuclear.load(tag);
        compute.load(tag);
        pull=canPull() && MachinePortState.automatic(tag,"Pull");
        var saved=tag.getIntArray("Sides");
        if (saved.length==sides.length) {
            System.arraycopy(saved,0,sides,0,sides.length);
            normalizePorts();
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=new CompoundTag();
        tag.putBoolean("Active",active);
        parts.send(tag);
        if (fusionStart>=0) tag.putLong("FusionStart",fusionStart);
        if (coast>0) tag.putBoolean("Turning",true);
        if (fuelVisual!=0) tag.putInt("FuelVisual",fuelVisual);
        tag.putInt("Ports",MachinePortState.encode(sides,pull,push)|(ambient?4096:0)
                |(reactorPorts!=0?8192:0)|(reactorPorts==RESIDUE?16384:0)|(signalPorts?32768:0));
        if (computePort) tag.putBoolean("ComputePort",true);
        if (steamPorts!=0) tag.putByte("SteamPorts",(byte)steamPorts);
        return withLight(tag);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
