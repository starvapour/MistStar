package cn.miststar;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class GridPowerMenu extends AbstractContainerMenu implements RedstoneMenu {
    static final int WIDTH=230, SLOT_Y=105;
    private static final int BASE_SIZE=24;
    private static final int FLUID=0,AMOUNT=1,CAPACITY=2,TEMPERATURE=3,YIELD=4,RATE=5;
    private static final int GAS_CAPACITY=4,PENDING=5;
    private static final int STEAM=0,STEAM_CAPACITY=1,STEAM_FLAGS=2,STEAM_OUTPUT=3;
    static final int RATE_DOWN=50,RATE_UP=51,RATE_DOWN_TEN=52,RATE_UP_TEN=53;
    private static final int CORE_TEMP=0,OVERHEATING=1,REACTION=2,COOLING_DEMAND=3,COOLING_FLOW=4;
    private static final PowerStation.Condition[] CONDITIONS=PowerStation.Condition.values();
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<GridPowerMenu>> TYPE=MENUS.register("grid_power",
            ()->IMenuTypeExtension.create((id,inv,buf)->new GridPowerMenu(id,inv,
                    inv.player.level().getBlockEntity(buf.readBlockPos()) instanceof GridPowerEntity e?e:null,
                    buf.readUtf(),buf.readByte())));
    private final Player owner;
    private final GridPowerEntity machine;
    private final ContainerData data;
    private final DataSlot signal;
    final ModuleReadout modules=new ModuleReadout();
    private final int[] extra;
    private final int steamBase,computeBase,reactorBase;
    private Factories.Line inspected=Factories.NONE;
    private boolean awarded;
    final boolean generator;
    final String kind;
    final boolean geothermal;
    final boolean nuclear;
    final int tier;
    private final int machineSlots;
    final RunningParts parts;
    final int rotorSlot,magnetSlot;

    // 固定仓号与排列顺序无关，2 和 3 号产物仓没有清空操作
    enum Feed {
        DEUTERIUM(0),TRITIUM(1),STEAM(4),HOT(5),WATER(6),LIQUID_HELIUM(7);
        final int tank;
        Feed(int tank) { this.tank=tank; }
        int button() { return 40+tank; }
    }

    static void register(IEventBus bus) { MENUS.register(bus); }

    GridPowerMenu(int window,Inventory inv,GridPowerEntity e,boolean generator,int tier) {
        this(window,inv,e,e!=null?e.kind:generator?"generator":"cell",tier);
    }

    GridPowerMenu(int window,Inventory inv,GridPowerEntity e,String kind,int tier) {
        super(TYPE.get(),window);
        owner=inv.player;
        machine=e;
        this.kind=kind;
        generator=!kind.equals("cell");
        geothermal=kind.equals("geothermal_generator");
        nuclear=NuclearFuel.supports(kind,tier);
        machineSlots=geothermal?1:nuclear?3:2;
        // 机组可在开窗期间改装，附加读数的布局只按机身决定，保留既有热液和核电索引
        int fields=geothermal?RATE+1:nuclear?PENDING+1:0;
        steamBase=SteamCycle.supports(kind,tier)?fields:-1;
        computeBase=fields+(steamBase<0?0:STEAM_OUTPUT+1);
        reactorBase=computeBase+(nuclear && tier==5?4:2);
        extra=new int[reactorBase+(nuclear?COOLING_FLOW+1:0)];
        int size=BASE_SIZE+extra.length*2;
        this.tier=tier;
        inspect();
        var inventory=owner.level().isClientSide?new SimpleContainer(nuclear?tier==5?4:3:2):e.inventory;
        // 客户端只保留本次菜单的副本，电量与余热分高低位同步
        data=owner.level().isClientSide?new SimpleContainerData(size):new ContainerData() {
            @Override public int getCount() { return size; }
            @Override public void set(int id,int value) {}
            @Override public int get(int id) {
                if (id>=BASE_SIZE) {
                    int part=id-BASE_SIZE;
                    return (extra[part/2]>>>((part%2)*16))&65535;
                }
                return switch (id) {
                    case 0 -> e.energy&65535;
                    case 1 -> e.energy>>>16;
                    case 2 -> e.heat&65535;
                    case 3 -> e.heat>>>16;
                    case 4 -> e.active()?1:0;
                    case 5 -> e.condition().ordinal();
                    case 6 -> e.output()&65535;
                    case 7 -> e.pull && hasMaterialInput(kind,inspected)?1:0;
                    // 8 号原为主动送电开关，保留空位以免后面的面向和机组读数错位。
                    case 9,10,11,12,13 -> e.portMode(id-9,inspected);
                    case 14 -> inspected.speed();
                    case 15 -> inspected.saving();
                    case 16 -> inspected.recovery();
                    case 17 -> index(e.station());
                    case 18 -> e.output()>>>16;
                    case 19 -> e.water()&65535;
                    case 20 -> e.water()>>>16;
                    case 21 -> index(inspected.id());
                    case 22 -> (int)(e.initialHeat()&65535);
                    case 23 -> (int)(e.initialHeat()>>>16);
                    default -> 0;
                };
            }
        };
        if (!geothermal) addSlot(new Slot(inventory,0,11,SLOT_Y) {
            @Override public boolean isActive() {
                return generator && (hasItem() || tower() || !gasTurbine() && !PowerStation.renewable(line(),kind));
            }
            @Override public boolean mayPickup(Player player) { return generator; }
            @Override public boolean mayPlace(ItemStack stack) {
                var current=owner.level().isClientSide?line():Factories.inspect(machine);
                if (current.id().equals("solar")) return GridPowerWater.bucket(stack);
                return generator && PowerStation.accepts(current,kind,stack);
            }
        });
        addSlot(new Slot(inventory,1,203,SLOT_Y) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack stack) {
                var storage=stack.getCapability(Capabilities.EnergyStorage.ITEM);
                return storage!=null && storage.canReceive();
            }
        });
        // 是否装配会在开着菜单时改变。槽数只取决于机身，拆站后仍可取回已生成的乏料。
        if (nuclear) addSlot(new Slot(inventory,2,133,SLOT_Y) {
            @Override public boolean isActive() {
                return hasItem() || pending()==NuclearFuel.FISSION || NuclearFuel.type(line())==NuclearFuel.FISSION;
            }
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        int left=(WIDTH-160)/2;
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,left+18*col,141+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,left+18*col,199));
        // 装配变化只改变所需轮组，槽位保持在背包之后，旧件随时可以取出
        parts=owner.level().isClientSide?new RunningParts(null,kind,tier):e.parts;
        rotorSlot=parts.getContainerSize()>0?slots.size():-1;
        if (rotorSlot>=0) addSlot(new Slot(parts,0,61,SLOT_Y) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack stack) {
                var current=owner.level().isClientSide?line():Factories.inspect(machine);
                return parts.accepts(current.id(),0,stack);
            }
        });
        // 只追加能脉核心的磁体槽。乏料和磁体分开存放，改装后仍能取回原有部件。
        magnetSlot=nuclear && tier==5?slots.size():-1;
        if (magnetSlot>=0) addSlot(new Slot(inventory,3,108,SLOT_Y) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean isActive() { return hasItem() || fusion(); }
            @Override public boolean mayPlace(ItemStack stack) {
                return stack.is(Machines.item("cryogenic_magnet")) && (owner.level().isClientSide?fusion()
                        :Factories.inspect(machine).id().equals("fusion"));
            }
            @Override public boolean mayPickup(Player player) {
                return owner.level().isClientSide?pending()!=NuclearFuel.FUSION || cooling()<2
                        :machine.nuclear.pending()!=NuclearFuel.FUSION || machine.nuclear.cooling()<2;
            }
        });
        addDataSlots(data);
        signal=addDataSlot(MachineRedstone.slot(machine));
        addDataSlots(modules);
    }

    @Override public int signalState() { return signal.get(); }

    private static int index(String name) {
        if (!name.isEmpty()) for (int i=0;i<Factories.PLANS.size();i++)
            if (Factories.PLANS.get(i).id().equals(name)) return i+1;
        return 0;
    }

    // 一次菜单同步只巡检一遍机组，编号和插件加成取自同一时刻
    private void inspect() {
        if (owner.level().isClientSide) return;
        var plan=generator && tier>=2?Factories.workingPlan(machine):null;
        modules.inspect(machine,plan,tier);
        inspected=plan==null?Factories.NONE:plan.performance(machine.getLevel(),machine.getBlockPos(),
                machine.getBlockState().getValue(Machines.FACING),tier);
        extra[computeBase]=ComputeLoad.demand(inspected.id(),tier);
        extra[computeBase+1]=ComputeNetwork.received(machine);
        if (geothermal) {
            // 用同一份热液和当前机组计算读数，客户端无需自行推测温度或插件收益
            var fluid=machine.hotFluid();
            extra[FLUID]=BuiltInRegistries.FLUID.getId(fluid.getFluid());
            extra[AMOUNT]=fluid.getAmount();
            extra[CAPACITY]=PowerTuning.heatCapacity(tier);
            extra[TEMPERATURE]=fluid.isEmpty()?0:HeatFluids.temperature(fluid);
            extra[YIELD]=extra[TEMPERATURE]>0?HeatFluids.yieldFE(inspected,tier,fluid):0;
            extra[RATE]=PowerTuning.heatRate(tier);
        } else if (nuclear) {
            for (int i=0;i<4;i++) extra[i]=machine.nuclear.gas(i);
            extra[GAS_CAPACITY]=PowerTuning.gasCapacity();
            extra[PENDING]=machine.nuclear.pending();
            extra[reactorBase+CORE_TEMP]=machine.coreTemperature();
            extra[reactorBase+OVERHEATING]=machine.overheating()?1:0;
            extra[reactorBase+REACTION]=machine.reactionRate();
            extra[reactorBase+COOLING_DEMAND]=machine.coolingDemand();
            extra[reactorBase+COOLING_FLOW]=machine.coolingFlow();
            if (tier==5) {
                extra[computeBase+2]=machine.nuclear.coolant();
                extra[computeBase+3]=machine.nuclear.cooling();
            }
        }
        if (steamBase>=0) {
            extra[steamBase+STEAM]=machine.steam.amount();
            extra[steamBase+STEAM_CAPACITY]=machine.steam.capacity();
            // 进汽站有存量时仍不能开排汽口，能否排汽由服务端按实际机组判断
            extra[steamBase+STEAM_FLAGS]=machine.steam.mode()|(machine.steam.exhaust(inspected)?2:0)
                    |(machine.steam.acceptsSteam(inspected)?4:0)|(machine.steam.coolantIndex()<<3);
            extra[steamBase+STEAM_OUTPUT]=machine.steam.output();
        }
        awardTower();
    }

    void awardTower() {
        if (!awarded && inspected.id().equals("solar") && machine.towerRunning() && owner.containerMenu==this
                && !owner.isSpectator() && stillValid(owner)) {
            Wildlife.award(owner,"solar_thermal");
            awarded=true;
        }
    }

    @Override public void broadcastChanges() {
        inspect();
        super.broadcastChanges();
    }

    @Override public void broadcastFullState() {
        inspect();
        super.broadcastFullState();
    }

    Factories.Line line() {
        return value(21)==0?Factories.NONE:new Factories.Line(Factories.PLANS.get(value(21)-1).id(),
                value(14),value(15),value(16));
    }

    boolean paused() { return heat()>0 && value(17)>0 && value(17)!=value(21); }

    int value(int key) { return data.get(key); }
    int energy() { return (value(0)&65535)|(value(1)<<16); }
    int heat() { return (value(2)&65535)|(value(3)<<16); }
    // 热液按需整 mB 补充。极高发电配置下，入账后、扣除本刻产量前可能略高于有符号 int 上限。
    long initialHeat() { return (value(22)&65535L)|((value(23)&65535L)<<16); }
    int output() { return (value(6)&65535)|(value(18)<<16); }
    int water() { return (value(19)&65535)|(value(20)<<16); }
    int batterySlot() { return geothermal?0:1; }
    int production() {
        var line=line();
        int rated=PowerTuning.scale(PowerStation.production(line,kind,tier),parts.percent(line.id()));
        if (fission()) {
            int heat=ReactorAccident.rated(rated,reactionRate());
            return steamMode()==1?heat:ReactorAccident.electric(heat);
        }
        return fusion()?NuclearFuel.power(rated,cooling()):rated;
    }
    boolean fission() { return line().id().equals("fission"); }
    int coreTemperature() { return nuclear?extraValue(reactorBase+CORE_TEMP):0; }
    boolean overheating() { return nuclear && extraValue(reactorBase+OVERHEATING)!=0; }
    int reactionRate() { return nuclear?extraValue(reactorBase+REACTION):0; }
    int coolingDemand() { return nuclear?extraValue(reactorBase+COOLING_DEMAND):0; }
    int coolingFlow() { return nuclear?extraValue(reactorBase+COOLING_FLOW):0; }
    boolean fusion() { return line().id().equals("fusion"); }
    boolean gasTurbine() { return line().id().equals(GridHydrogen.STATION); }
    int liquidHelium() { return magnetSlot>=0?extraValue(computeBase+2):0; }
    int cooling() { return magnetSlot>=0?extraValue(computeBase+3):0; }

    private int extraValue(int field) {
        int offset=BASE_SIZE+field*2;
        return MachineMenu.join(value(offset),value(offset+1));
    }

    private int hotValue(int field) { return geothermal?extraValue(field):0; }
    int gas(int index) { return nuclear && index>=0 && index<4?extraValue(index):0; }
    int gasCapacity() { return nuclear?extraValue(GAS_CAPACITY):0; }
    int pending() { return nuclear?extraValue(PENDING):0; }
    boolean fissionStores() { return nuclear && (getSlot(2).isActive() || gas(3)>0); }
    boolean fusionStores() {
        return nuclear && (pending()==NuclearFuel.FUSION || gas(0)>0 || gas(1)>0 || gas(2)>0
                || NuclearFuel.type(line())==NuclearFuel.FUSION);
    }
    boolean nuclearExhaust() {
        return nuclear && (NuclearFuel.type(line())!=0 || getSlot(2).hasItem() || gas(2)>0 || gas(3)>0);
    }
    boolean exhaustPort() { return steamInput() || steamExhaust() || nuclearExhaust(); }

    private int steamValue(int field) { return steamBase<0?0:extraValue(steamBase+field); }
    int steam() { return steamValue(STEAM); }
    int steamWater() { return water(); }
    int steamCapacity() { return steamValue(STEAM_CAPACITY); }
    int steamMode() { return steamValue(STEAM_FLAGS)&1; }
    int steamOutput() { return steamValue(STEAM_OUTPUT); }
    int coolantIndex() { return steamValue(STEAM_FLAGS)>>>3; }
    boolean steamInput() { return (steamValue(STEAM_FLAGS)&4)!=0; }
    boolean steamProducer() { return steamBase>=0 && SteamCycle.produces(line().id()); }
    boolean steamExhaust() { return (steamValue(STEAM_FLAGS)&2)!=0; }

    int demand() { return extraValue(computeBase); }
    int received() { return extraValue(computeBase+1); }
    MachinePortState portOptions() {
        return MachinePortState.grid(generator,hasMaterialInput(),exhaustPort()).withCompute(demand()>0);
    }

    FluidStack hotFluid() {
        int amount=hotValue(AMOUNT);
        return amount==0?FluidStack.EMPTY:new FluidStack(BuiltInRegistries.FLUID.byId(hotValue(FLUID)),amount);
    }
    int heatCapacity() { return hotValue(CAPACITY); }
    int heatTemperature() { return hotValue(TEMPERATURE); }
    int heatYield() { return hotValue(YIELD); }
    int heatRate() { return hotValue(RATE); }

    int available(Feed feed) {
        return switch (feed) {
            case DEUTERIUM,TRITIUM -> gas(feed.tank);
            case STEAM -> steamInput()?steam():0;
            case HOT -> hotValue(AMOUNT);
            case WATER -> steamInput()?0:water();
            case LIQUID_HELIUM -> liquidHelium();
        };
    }

    static Component reservoir(FluidStack fluid,int capacity) {
        var name=fluid.isEmpty()?Component.translatable("hint.miststar.tank_empty"):fluid.getHoverName();
        return Component.translatable("machine.miststar.reservoir_in",name,fluid.getAmount(),capacity);
    }

    boolean tower() { return line().id().equals("solar"); }
    static boolean hasMaterialInput(String kind,Factories.Line line) {
        return !kind.equals("cell") && (line.id().equals("solar") || !PowerStation.renewable(line,kind));
    }
    boolean hasMaterialInput() { return hasMaterialInput(kind,line()); }
    PowerStation.Condition condition() { return CONDITIONS[value(5)]; }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && machine!=null && !machine.isRemoved()
                && machine.getLevel()==player.level() && Container.stillValidBlockEntity(machine,player);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (player.containerMenu!=this || !stillValid(player) || player.isSpectator() || !player.mayBuild()
                || !player.level().mayInteract(player,machine.getBlockPos())) return false;
        for (var feed:Feed.values()) if (id==feed.button()) {
            if (player.level().isClientSide || available(feed)<=0 || !machine.discardFeed(feed,hotFluid())) return false;
            broadcastChanges();
            return true;
        }
        if (id==MachineRedstone.BUTTON) return MachineRedstone.cycle(machine);
        if (id>=RATE_DOWN && id<=RATE_UP_TEN) {
            if (player.level().isClientSide || !nuclear || !Factories.inspect(machine).id().equals("fission")) return false;
            int delta=switch (id) {
                case RATE_DOWN -> -1;
                case RATE_UP -> 1;
                case RATE_DOWN_TEN -> -10;
                default -> 10;
            };
            int next=Math.clamp(machine.reactionRate()+delta,1,100);
            if (next==machine.reactionRate()) return false;
            machine.setReactionRate(next);
            broadcastChanges();
            return true;
        }
        // 面板打开后机组仍可能解体，提交时由机器按当前结构复核
        if (generator && tier>=2 && (id>=0 && id<5 || id>=25 && id<30)) {
            var line=Factories.inspect(machine);
            var options=machine.portOptions(line);
            if (id>=25 && !options.hasCompute()) return false;
            int face=id%5;
            int mode=machine.portMode(face,line);
            if (mode==MachinePortState.REDSTONE) return false;
            int next=options.toggle(mode,id>=25);
            if (!FactoryPorts.allowed(machine,face,next)) return false;
            machine.setPort(face,next);
            return true;
        }
        if (id==20) return steamProducer() && machine.setting(id);
        return (id==7 || id>=9 && id<=13) && machine.setting(id);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var before=stack.copy();
        if (index<machineSlots || index==rotorSlot || index==magnetSlot) {
            if (!moveItemStackTo(stack,machineSlots,machineSlots+36,true)) return ItemStack.EMPTY;
        } else {
            int target=rotorSlot>=0 && getSlot(rotorSlot).mayPlace(stack)?rotorSlot:
                    magnetSlot>=0 && getSlot(magnetSlot).mayPlace(stack)?magnetSlot:
                    !geothermal && getSlot(0).mayPlace(stack)?0:batterySlot();
            if (!getSlot(target).mayPlace(stack) || !moveItemStackTo(stack,target,target+1,false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }
}
