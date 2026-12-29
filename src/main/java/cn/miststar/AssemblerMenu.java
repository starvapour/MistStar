package cn.miststar;

import java.util.function.IntSupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class AssemblerMenu extends AbstractContainerMenu implements RedstoneMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<AssemblerMenu>> TYPE=MENUS.register("assembler",
            ()->IMenuTypeExtension.create((id,inv,buf)->new AssemblerMenu(id,inv,
                    inv.player.level().getBlockEntity(buf.readBlockPos()) instanceof MachineEntity e && e.assembler!=null?e:null)));
    static final int OUTPUT=9, SIDE=10, POWER=11, SAMPLE=12, PREVIEW=21, PLAYER=22;
    static final int MARK=20, CLEAR=30, PREVIOUS=39, NEXT=40, LOCK=41, UNLOCK=42;
    static final int LABEL=PLAYER+36;
    private final Player owner;
    private final MachineEntity machine;
    private final ContainerData data;
    private final DataSlot blocked,locked,choiceLow,choiceHigh,countLow,countHigh,signal;
    final int tier;

    static void register(IEventBus bus) { MENUS.register(bus); }

    AssemblerMenu(int window,Inventory inv,MachineEntity e) {
        super(TYPE.get(),window);
        owner=inv.player;
        machine=e;
        tier=e==null?-1:e.tier;
        Container items=e==null?new SimpleContainer(14):e;
        for (int i=0;i<9;i++) real(items,MachineAssembler.FIRST+i,102+18*(i%3),37+18*(i/3));
        real(items,2,179,37);
        real(items,4,179,73);
        real(items,3,9,73);
        // 九个样本和成品预览借菜单槽位同步完整组件，任何物品操作均不能触及
        var display=e==null?new SimpleContainer(MachineAssembler.LABEL+1):e.assembler.display;
        for (int i=0;i<10;i++) preview(display,i,i==9?179:35+18*(i%3),i==9?37:37+18*(i/3));
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,23+18*col,140+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,23+18*col,198));
        preview(display,MachineAssembler.LABEL,92,116);
        data=e==null?new SimpleContainerData(MachineMenu.DATA_SIZE):e.data;
        addDataSlots(data);
        blocked=sync(()->e.assembler.blocked?1:0);
        locked=sync(()->e.assembler.locked()?1:0);
        choiceLow=sync(()->e.assembler.choice()&65535);
        choiceHigh=sync(()->e.assembler.choice()>>>16);
        countLow=sync(()->e.assembler.count()&65535);
        countHigh=sync(()->e.assembler.count()>>>16);
        signal=addDataSlot(MachineRedstone.slot(machine));
    }

    @Override public int signalState() { return signal.get(); }

    private DataSlot sync(IntSupplier read) {
        return addDataSlot(new DataSlot() {
            private int received;
            @Override public int get() {
                return machine!=null && !owner.level().isClientSide?read.getAsInt():received;
            }
            @Override public void set(int value) { received=value&65535; }
        });
    }

    private void preview(Container display,int index,int x,int y) {
        addSlot(new Slot(display,index,x,y) {
            @Override public boolean isActive() { return false; }
            @Override public boolean mayPickup(Player player) { return false; }
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
    }

    private void real(Container items,int position,int x,int y) {
        addSlot(new Slot(items,position,x,y) {
            @Override public boolean mayPlace(ItemStack stack) {
                return position!=2 && position!=4 && machine!=null && machine.canPlaceItem(position,stack);
            }
        });
    }

    int value(int key) { return data.get(key); }
    int energy() { return (value(2)&65535) | (value(3)<<16); }
    boolean blocked() { return blocked.get()!=0; }
    boolean locked() { return locked.get()!=0; }
    int choice() { return MachineMenu.join(choiceLow.get(),choiceHigh.get()); }
    int count() { return MachineMenu.join(countLow.get(),countHigh.get()); }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && machine!=null && machine.tier>=2 && !machine.isRemoved()
                && machine.getLevel()==player.level() && player.level().hasChunkAt(machine.getBlockPos()) && machine.stillValid(player);
    }

    private boolean canOperate(Player player) {
        return player.containerMenu==this && stillValid(player) && !player.isSpectator() && player.mayBuild()
                && player.level().mayInteract(player,machine.getBlockPos());
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (!canOperate(player)) return false;
        if (id==MachineRedstone.BUTTON) return MachineRedstone.cycle(machine);
        if (id>=0 && id<5) {
            machine.setPort(id,machine.portOptions.toggle(machine.sides[id],false));
            return true;
        }
        if (id>=MARK && id<MARK+9) return !getCarried().isEmpty() && machine.assembler.mark(id-MARK,getCarried());
        if (id>=CLEAR && id<CLEAR+9) return machine.assembler.mark(id-CLEAR,ItemStack.EMPTY);
        if (id==PREVIOUS || id==NEXT) return machine.assembler.cycle(id==NEXT?1:-1);
        // 显式锁定或解锁，避免两位使用者同时按下锁定键反而解开配方。
        if (id==LOCK || id==UNLOCK) return machine.assembler.lock(id==LOCK);
        return id>=7 && id<=13 && machine.setting(id);
    }

    @Override public void clicked(int index,int button,ClickType type,Player player) {
        if (!canOperate(player) || index>=SAMPLE && index<PLAYER || index>=LABEL) return;
        super.clicked(index,button,type,player);
    }

    private void insert(ItemStack stack) {
        boolean ingredient=false,moved;
        // 一次 Shift 可以装入多轮，不能合并到样本不再匹配的旧料或空桶里
        do {
            int before=stack.getCount();
            for (int i=0;i<9 && !stack.isEmpty();i++) {
                var slot=getSlot(i);
                if (!slot.mayPlace(stack)) continue;
                ingredient=true;
                int n=machine.assembler.limit(MachineAssembler.FIRST+i,stack,stack.getCount());
                if (n>0) slot.safeInsert(stack,n);
            }
            moved=stack.getCount()<before;
        } while (moved && !stack.isEmpty());
        if (!ingredient) getSlot(POWER).safeInsert(stack);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!canOperate(player) || index<0 || index>=LABEL || index>=SAMPLE && index<PLAYER) return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var before=stack.copy();
        if (index>=PLAYER) insert(stack);
        else if (!moveItemStackTo(stack,PLAYER,LABEL,true)) return ItemStack.EMPTY;
        if (stack.getCount()==before.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }
}
