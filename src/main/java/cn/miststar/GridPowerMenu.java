package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class GridPowerMenu extends AbstractContainerMenu {
    private static final int DATA_SIZE=22;
    private static final PowerStation.Condition[] CONDITIONS=PowerStation.Condition.values();
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<GridPowerMenu>> TYPE=MENUS.register("grid_power",
            ()->IMenuTypeExtension.create((id,inv,buf)->new GridPowerMenu(id,inv,
                    inv.player.level().getBlockEntity(buf.readBlockPos()) instanceof GridPowerEntity e?e:null,
                    buf.readUtf(),buf.readByte())));
    private final Player owner;
    private final GridPowerEntity machine;
    private final ContainerData data;
    private Factories.Line inspected=Factories.NONE;
    private boolean awarded;
    final boolean generator;
    final String kind;
    final boolean geothermal;
    final int tier;
    private final int machineSlots;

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
        machineSlots=geothermal?3:2;
        this.tier=tier;
        inspect();
        var inventory=owner.level().isClientSide?new SimpleContainer(machineSlots):e.inventory;
        // 客户端只保留本次菜单的副本，电量与余热分高低位同步
        data=owner.level().isClientSide?new SimpleContainerData(DATA_SIZE):new ContainerData() {
            @Override public int getCount() { return DATA_SIZE; }
            @Override public void set(int id,int value) {}
            @Override public int get(int id) {
                return switch (id) {
                    case 0 -> e.energy&65535;
                    case 1 -> e.energy>>>16;
                    case 2 -> e.heat&65535;
                    case 3 -> e.heat>>>16;
                    case 4 -> e.active()?1:0;
                    case 5 -> e.condition().ordinal();
                    case 6 -> e.output()&65535;
                    case 7 -> e.pull?1:0;
                    case 8 -> e.push?1:0;
                    case 9,10,11,12,13 -> e.sides[id-9];
                    case 14 -> inspected.speed();
                    case 15 -> inspected.saving();
                    case 16 -> inspected.recovery();
                    case 17 -> index(e.station());
                    case 18 -> e.output()>>>16;
                    case 19 -> e.water()&65535;
                    case 20 -> e.water()>>>16;
                    case 21 -> index(inspected.id());
                    default -> 0;
                };
            }
        };
        addSlot(new Slot(inventory,0,geothermal?12:21,38) {
            @Override public boolean isActive() {
                return generator && (hasItem() || tower() || !PowerStation.renewable(line(),kind));
            }
            @Override public boolean mayPickup(Player player) { return generator; }
            @Override public boolean mayPlace(ItemStack stack) {
                var current=owner.level().isClientSide?line():Factories.inspect(machine);
                if (current.id().equals("solar")) return GridPowerWater.bucket(stack);
                return generator && PowerStation.accepts(current,kind,stack);
            }
        });
        addSlot(new Slot(inventory,1,geothermal?148:139,38) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack stack) {
                var storage=stack.getCapability(Capabilities.EnergyStorage.ITEM);
                return storage!=null && storage.canReceive();
            }
        });
        if (geothermal) addSlot(new Slot(inventory,2,116,38) {
            @Override public int getMaxStackSize() { return Items.BUCKET.getDefaultMaxStackSize(); }
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,8+18*col,116+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,8+18*col,174));
        addDataSlots(data);
    }

    private static int index(String name) {
        if (!name.isEmpty()) for (int i=0;i<Factories.PLANS.size();i++)
            if (Factories.PLANS.get(i).id().equals(name)) return i+1;
        return 0;
    }

    // 一次菜单同步只巡检一遍机组，编号和插件加成取自同一时刻
    private void inspect() {
        if (owner.level().isClientSide) return;
        inspected=Factories.inspect(machine);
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
    int output() { return (value(6)&65535)|(value(18)<<16); }
    int water() { return (value(19)&65535)|(value(20)<<16); }
    boolean tower() { return line().id().equals("solar"); }
    PowerStation.Condition condition() { return CONDITIONS[value(5)]; }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && machine!=null && !machine.isRemoved()
                && machine.getLevel()==player.level() && Container.stillValidBlockEntity(machine,player);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        return player.containerMenu==this && stillValid(player) && !player.isSpectator() && player.mayBuild()
                && player.level().mayInteract(player,machine.getBlockPos()) && machine.setting(id);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var before=stack.copy();
        if (index<machineSlots) {
            if (!moveItemStackTo(stack,machineSlots,slots.size(),true)) return ItemStack.EMPTY;
        } else {
            int target=getSlot(0).mayPlace(stack)?0:1;
            if (!getSlot(target).mayPlace(stack) || !moveItemStackTo(stack,target,target+1,false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }
}
