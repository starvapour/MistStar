package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class MachineMenu extends AbstractContainerMenu implements RedstoneMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<MachineMenu>> TYPE=MENUS.register("machine",
            ()->IMenuTypeExtension.create((id,inv,buf)->new MachineMenu(id,inv,
                    inv.player.level().getBlockEntity(buf.readBlockPos()) instanceof MachineEntity e?e:null)));
    static final int DISCARD=16, DISCARD_EXTRA=17;
    static final int CLEAR=31, MARK=32, SECONDARY=40, TERTIARY=41, PART=42;
    static final int WATER_HIGH=22, INPUT_HIGH=23, OUTPUT_HIGH=24, ENERGY_CAP=25, FLUID_CAP=27, RATE_HIGH=29, STEP_COST=30;
    static final int BURN_TIME=31, BURN_DURATION=33, COMPUTE_DEMAND=35, COMPUTE_RECEIVED=37, OXYGEN=39;
    static final int OXYGEN_ID=41,WELL_DEPTH=42,WELL_STATUS=43,DATA_SIZE=44;
    private final Player owner;
    private final MachineEntity machine;
    private final ContainerData data;
    private final DataSlot signal;
    final ModuleReadout modules=new ModuleReadout();
    final RunningParts parts;
    final int partCount;
    final String kind;
    final int tier,inputs,bodyWidth,height;
    final MachinePortState portOptions;
    final boolean freezer,alloy,sawmill,secondary,fluidIn,fluidOut,lineHead,stoneFuel,electrolyzer,rockFormer;

    static void register(IEventBus bus) { MENUS.register(bus); }

    static boolean stoneFuel(MachineEntity e) {
        return e!=null && e.tier==1 && Machines.operational(e.kind,1);
    }

    MachineMenu(int window,Inventory inv,MachineEntity e) {
        super(TYPE.get(),window);
        owner=inv.player;
        machine=e;
        // 打开消息和拆机可能先后到达，客户端仍需接收原菜单的槽位和数据
        Container inventory=e==null?new SimpleContainer(5):e;
        data=e==null?new SimpleContainerData(DATA_SIZE):e.data;
        tier=e==null?-1:e.tier;
        kind=e==null?"":e.kind;
        freezer=kind.equals("freezer");
        alloy=kind.equals("alloy");
        sawmill=kind.equals("sawmill");
        rockFormer=e!=null && e.fluids.rockFormer;
        electrolyzer=e!=null && e.fluids.electrolyzer;
        stoneFuel=stoneFuel(e);
        inputs=e==null?0:MachinePorts.inputs(e);
        portOptions=e==null?MachinePortState.FULL:e.portOptions;
        secondary=e!=null && e.hasSecondary();
        fluidIn=e!=null && e.fluids.inlet;
        fluidOut=e!=null && e.fluids.outlet;
        lineHead=tier>=2 && Factories.PLANS.stream().anyMatch(plan->plan.kind().equals(kind));
        boolean doublePort=e!=null && e.fluids.pairedOutlets;
        bodyWidth=doublePort?234:secondary || fluidIn || fluidOut?212:176;
        height=bodyWidth>176 || lineHead?222:198;
        int x=bodyWidth>176?47:43;
        machineSlot(inventory,0,inputs>1?x:x+12,43,inputs>0);
        machineSlot(inventory,1,x+25,43,inputs>1);
        machineSlot(inventory,2,sawmill?133:secondary?141:bodyWidth>176?153:134,43,!electrolyzer);
        machineSlot(inventory,3,10,77,tier>=2 || stoneFuel);
        int inventoryX=(bodyWidth-160)/2;
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,inventoryX+18*col,height-82+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,inventoryX+18*col,height-24));
        // 副产物追加在快捷栏后面，保留原有机器和背包的槽位编号
        machineSlot(inventory,4,sawmill?157:166,43,secondary);
        // 树皮槽和两格内置零件各保留固定编号，缺失的槽位只接收同步数据
        var spare=new SimpleContainer(3);
        machineSlot(sawmill?inventory:spare,sawmill?5:0,181,43,sawmill);
        parts=e==null?null:owner.level().isClientSide?new RunningParts(null,kind,tier):e.parts;
        partCount=parts==null?0:parts.getContainerSize();
        for (int i=0;i<2;i++) {
            boolean active=i<partCount;
            addSlot(new Slot(active?parts:spare,active?i:i+1,(rockFormer?100:fluidIn?48:39)+25*i,78) {
                @Override public boolean isActive() { return active; }
                @Override public boolean mayPickup(Player player) { return active; }
                @Override public boolean mayPlace(ItemStack stack) {
                    return active && parts.accepts(line(),getContainerSlot(),stack);
                }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        addDataSlots(data);
        signal=addDataSlot(MachineRedstone.slot(machine));
        addDataSlots(modules);
        inspectModules();
    }

    private void inspectModules() {
        if (lineHead && !owner.level().isClientSide) modules.inspect(machine,Factories.workingPlan(machine),tier);
    }

    @Override public void broadcastChanges() {
        inspectModules();
        super.broadcastChanges();
    }

    @Override public void broadcastFullState() {
        inspectModules();
        super.broadcastFullState();
    }

    @Override public int signalState() { return signal.get(); }

    private void machineSlot(Container inventory,int position,int x,int y,boolean active) {
        // 原造石机的投桶和退桶格只在有旧物品时显示，取空后关闭。
        if (rockFormer && (position<2 || position==4)) {
            addSlot(new Slot(inventory,position,188,24+24*(position==4?2:position)) {
                @Override public boolean isActive() { return hasItem(); }
                @Override public boolean mayPickup(Player player) { return hasItem(); }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
            return;
        }
        addSlot(new Slot(inventory,position,x,y) {
            @Override public boolean isActive() { return active; }
            @Override public boolean mayPickup(Player player) { return active; }
            @Override public boolean mayPlace(ItemStack stack) {
                return active && position!=2 && position<4 && machine!=null && machine.canPlaceItem(position,stack);
            }
            @Override public void onTake(Player player,ItemStack stack) {
                super.onTake(player,stack);
                if (position==2 && player instanceof ServerPlayer server) machine.award(server);
            }
        });
    }

    // 菜单同步沿用 16 位分段。容量和余量分开，降容后仍能查看和消耗原存量。
    static int join(int low,int high) { return (low&65535) | (high<<16); }
    int value(int id) {
        return switch (id) {
            case 4 -> join(data.get(id),data.get(WATER_HIGH));
            case 16 -> join(data.get(id),data.get(RATE_HIGH));
            case 18 -> join(data.get(id),data.get(INPUT_HIGH));
            case 20 -> join(data.get(id),data.get(OUTPUT_HIGH));
            case BURN_TIME,BURN_DURATION,COMPUTE_DEMAND,COMPUTE_RECEIVED,OXYGEN -> join(data.get(id),data.get(id+1));
            default -> data.get(id);
        };
    }
    int energy() { return join(value(2),value(3)); }
    String line() {
        int index=value(21);
        return index>0 && index<=Factories.PLANS.size()?Factories.PLANS.get(index-1).id():"";
    }
    boolean paired() { return !electrolyzer && (value(OXYGEN)>0 || IndustrialFluids.paired(line())); }
    boolean cooling() { return freezer && fluidIn && value(5)==4 && (line().equals("cryo") || value(18)>0); }
    boolean recovery() { return freezer && fluidOut && (cooling() || value(20)>0); }
    FluidStack secondaryFluid() {
        int id=value(OXYGEN_ID),amount=value(OXYGEN);
        if (id==0 || amount==0) return FluidStack.EMPTY;
        return new FluidStack(BuiltInRegistries.FLUID.byId(id),amount);
    }
    int energyCapacity() { return join(value(ENERGY_CAP),value(ENERGY_CAP+1)); }
    int fluidCapacity() { return join(value(FLUID_CAP),value(FLUID_CAP+1)); }
    FluidStack fluid(boolean input) {
        int id=value(input?17:19),amount=value(input?18:20);
        if (id==0 || amount==0) return FluidStack.EMPTY;
        return new FluidStack(BuiltInRegistries.FLUID.byId(id),amount);
    }
    boolean hasMarker() { return alloy && tier>=3; }
    MachineRecipe locked() { return hasMarker() && value(14)>=0?machine.locked():null; }

    boolean canMark(ItemStack sample) {
        if (!hasMarker() || sample.isEmpty()) return false;
        for (var recipe:MachineRecipe.all(owner.level())) {
            var r=recipe.value();
            if (r.kind().equals("alloy") && r.secondCount()>0 && r.output().is(sample.getItem())) return true;
        }
        return machine.canMarkIndustry(sample);
    }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && machine!=null && machine.getLevel()==player.level()
                && !machine.isRemoved() && machine.stillValid(player);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (player.containerMenu!=this || !stillValid(player) || player.isSpectator()
                || !player.mayBuild() || !player.level().mayInteract(player,machine.getBlockPos())) return false;
        if (id==DISCARD || id==DISCARD_EXTRA) {
            boolean alternate=id==DISCARD_EXTRA;
            if (alternate?(!rockFormer && (!freezer || cooling())):(!fluidIn || freezer && !cooling())) return false;
            if (!machine.discardInput(alternate)) return false;
            broadcastChanges();
            return true;
        }
        if (id==MachineRedstone.BUTTON) return MachineRedstone.cycle(machine);
        if (tier>=2 && (id>=0 && id<5 || id>=25 && id<30)) {
            var options=portOptions.withCompute(ComputeNetwork.requires(machine));
            if (id>=25 && !options.hasCompute()) return false;
            int face=id%5;
            int mode=machine.shownPort(face);
            if (mode==MachinePortState.REDSTONE) return false;
            int next=options.toggle(mode,id>=25);
            if (!FactoryPorts.allowed(machine,face,next)) return false;
            machine.setPort(face,next);
            return true;
        }
        if (id>=CLEAR) {
            if (!hasMarker()) return false;
            if (id==CLEAR) return machine.pin(ItemStack.EMPTY);
            // 标记只传物品编号，成品类型与配方由服务端重新核对
            Item item=Item.byId(id-MARK);
            if (item==null || Item.getId(item)!=id-MARK) return false;
            var sample=new ItemStack(item);
            return canMark(sample) && machine.pin(sample);
        }
        boolean allowed=switch (id) {
            case 7,8 -> tier>=3;
            case 9,10,11,12,13 -> tier>=2;
            case 15 -> hasMarker() && value(14)>=0 && value(15)!=2;
            case 20,21,22,23,24 -> value(0)==0 && switch (kind) {
                case "freezer" -> tier>=2;
                case "rock_former" -> id<=22;
                case "filler" -> id<=21;
                default -> false;
            };
            default -> false;
        };
        return allowed && machine.setting(id);
    }

    private boolean insert(ItemStack stack) {
        for (int i=PART;i<PART+partCount;i++) {
            var slot=getSlot(i);
            if (!slot.hasItem() && slot.mayPlace(stack) && moveItemStackTo(stack,i,i+1,false)) return true;
        }
        // 原木等两用材料先填可用的空原料格，再补空燃料格，避免把整批原料都烧掉。
        if (stoneFuel && !getSlot(3).hasItem() && getSlot(3).mayPlace(stack)) {
            for (int i=0;i<inputs;i++)
                if (!getSlot(i).hasItem() && getSlot(i).mayPlace(stack) && moveItemStackTo(stack,i,i+1,false)) return true;
            return moveItemStackTo(stack,3,4,false);
        }
        // 原版合并已有物品时不会检查 mayPlace，逐格验证配方限制。
        for (int i=0;i<4;i++)
            if (getSlot(i).mayPlace(stack) && moveItemStackTo(stack,i,i+1,false)) return true;
        return false;
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var before=stack.copy();
        if (index<4 || index>=SECONDARY) {
            if (!moveItemStackTo(stack,4,SECONDARY,true)) return ItemStack.EMPTY;
        } else if (!insert(stack)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }
}
