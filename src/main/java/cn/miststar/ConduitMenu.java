package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static cn.miststar.PhaseTank.Mode;

final class ConduitMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<ConduitMenu>> TYPE=MENUS.register("conduit",
            ()->new MenuType<>((id,inv)->new ConduitMenu(id,inv,null),FeatureFlags.VANILLA_SET));
    private final Player owner;
    private final ConduitEntity line;
    private final SimpleContainerData data=new SimpleContainerData(9);

    static void register(IEventBus bus) { MENUS.register(bus); }

    private ConduitMenu(int id,Inventory inv,ConduitEntity line) {
        super(TYPE.get(),id);
        this.line=line;
        owner=inv.player;
        sync();
        addDataSlots(data);
    }

    static void open(Player player,ConduitEntity e) {
        if (player instanceof ServerPlayer sp && sp.containerMenu==sp.inventoryMenu && sp.inventoryMenu.getCarried().isEmpty()
                && allowed(sp,e)) sp.openMenu(new SimpleMenuProvider((id,inv,p)->new ConduitMenu(id,inv,e),e.pipe().getName()));
    }

    private static boolean allowed(Player player,ConduitEntity e) {
        var level=player.level();
        var pos=e.getBlockPos();
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && player.mayBuild()
                && e.getLevel()==level && !e.isRemoved() && e.pipe().tier>=2 && player.canInteractWithBlock(pos,0)
                && level.hasChunkAt(pos) && level.getBlockEntity(pos)==e && level.mayInteract(player,pos);
    }

    private void sync() {
        if (line==null || line.isRemoved()) return;
        data.set(0,line.pipe().tier);
        data.set(1,line.pipe().kind.ordinal());
        data.set(2,line.speed());
        for (var side:Conduits.SIDES) data.set(3+side.ordinal(),line.mode(side).ordinal());
    }

    int tier() { return data.get(0); }
    Conduits.Kind kind() { return Conduits.Kind.values()[data.get(1)]; }
    int speed() { return data.get(2); }
    Mode mode(Direction side) { return Mode.ALL[data.get(3+side.ordinal())]; }

    @Override public boolean stillValid(Player player) {
        return player==owner && (line==null?player.level().isClientSide:allowed(player,line));
    }

    @Override public boolean clickMenuButton(Player player,int button) {
        if (line==null || button<0 || button>=41 || player.containerMenu!=this || !stillValid(player)) return false;
        var side=button<36?Conduits.SIDES[button/6]:Direction.UP;
        if (!player.mayUseItemAt(line.getBlockPos(),side,ItemStack.EMPTY)) return false;
        if (button<36) {
            var mode=Mode.ALL[button%6];
            if (!mode.available(tier())) return false;
            line.configure(side,mode);
        } else {
            if (tier()<3 || button-36>kind().lastStep(tier())) return false;
            line.speed(button-36);
        }
        player.level().gameEvent(player,GameEvent.BLOCK_CHANGE,line.getBlockPos());
        broadcastChanges();
        return true;
    }

    @Override public void broadcastChanges() {
        sync();
        super.broadcastChanges();
    }

    @Override public ItemStack quickMoveStack(Player player,int slot) { return ItemStack.EMPTY; }
}
