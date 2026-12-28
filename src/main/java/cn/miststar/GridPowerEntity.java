package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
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

final class GridPowerEntity extends MachineLight implements MenuProvider {
    private static final int INPUT=1,OUTPUT=2;
    final int tier;
    final boolean generator;
    final int[] sides={INPUT,0,0,0,OUTPUT};
    final SimpleContainer inventory=new SimpleContainer(2);
    int energy,heat;
    private String station="";
    boolean pull,push=true;
    private boolean active,busy,flow;
    private int fuelLeft,transferred,cursor;
    private long lastTick=Long.MIN_VALUE;

    GridPowerEntity(BlockPos pos,BlockState state) {
        super(GridPower.TYPE.get(),pos,state);
        var unit=(GridPower.Unit)state.getBlock();
        tier=unit.tier;
        generator=unit.generator;
        inventory.addListener(c->setChanged());
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public GridPowerMenu createMenu(int window,Inventory inv,Player player) {
        return new GridPowerMenu(window,inv,this,generator,tier);
    }

    ItemStack getItem(int slot) { return inventory.getItem(slot); }
    int capacity() { return GridPower.capacity(tier,generator); }
    int rate() { return PowerStation.rate(Factories.inspect(this),tier); }
    int production() { return generator?PowerStation.production(Factories.inspect(this),tier):0; }
    boolean active() { return active; }
    @Override int emission() { return active?working(generator?"generator":"cell",tier):0; }
    String station() { return station; }
    boolean paused(Factories.Line line) { return heat>0 && !station.isEmpty() && !station.equals(line.id()); }

    @Override public void setBlockState(BlockState state) {
        var before=getBlockState();
        super.setBlockState(state);
        if (level!=null && before.getValue(Machines.FACING)!=state.getValue(Machines.FACING)) invalidateCapabilities();
    }

    boolean setting(int id) {
        if (id>=9 && id<=13) {
            int side=id-9;
            sides[side]=(sides[side]+1)%3;
            invalidateCapabilities();
        } else if (tier>=3 && id==7) pull=!pull;
        else if (tier>=3 && id==8) push=!push;
        else return false;
        setChanged();
        return true;
    }

    private int mode(Direction side) {
        if (level==null || side==null || isRemoved()) return 0;
        var front=getBlockState().getValue(Machines.FACING);
        for (int i=0;i<sides.length;i++) if (MachinePorts.side(front,i)==side) return sides[i];
        return 0;
    }

    // 主动与被动、进出及物品充电共用整机的电量预算，换面不会补充余量
    private void refresh() {
        long now=level.getGameTime();
        if (lastTick==now) return;
        lastTick=now;
        transferred=0;
        fuelLeft=GridPower.rate(tier)/1000;
    }

    private int remaining(int limit) { return Math.max(0,limit-transferred); }

    private void transfer(int delta) {
        if (delta==0) return;
        transferred+=Math.abs(delta);
        energy+=delta;
        flow=true;
        setChanged();
    }

    IEnergyStorage power(Direction side) {
        int access=mode(side);
        if (access==OUTPUT || access==INPUT && !generator) return new Port(side,access);
        return null;
    }

    private final class Port implements IEnergyStorage {
        private final Direction side;
        private final int access;
        Port(Direction side,int access) { this.side=side; this.access=access; }
        private boolean open() { return mode(side)==access && !busy; }
        @Override public boolean canReceive() { return access==INPUT && open(); }
        @Override public boolean canExtract() { return access==OUTPUT && open(); }
        @Override public int getEnergyStored() { return open()?energy:0; }
        @Override public int getMaxEnergyStored() { return open()?capacity():0; }

        @Override public int receiveEnergy(int amount,boolean simulate) {
            if (amount<=0 || !canReceive() || !simulate && level.isClientSide) return 0;
            refresh();
            int n=Math.min(amount,Math.min(remaining(GridPower.rate(tier)),capacity()-energy));
            if (!simulate) transfer(n);
            return n;
        }

        @Override public int extractEnergy(int amount,boolean simulate) {
            if (amount<=0 || !canExtract() || !simulate && level.isClientSide) return 0;
            refresh();
            int n=Math.min(amount,energy);
            // 请求超过单机额度时才复查扩建结构，拆装不能刷新当刻已用额度
            int base=GridPower.rate(tier);
            if (n>remaining(base)) n=Math.min(n,remaining(rate()));
            if (!simulate) transfer(-n);
            return n;
        }
    }

    IItemHandler fuelPort(Direction side) {
        if (!generator || mode(side)!=INPUT) return null;
        return new IItemHandler() {
            private boolean open(int slot) { return slot==0 && mode(side)==INPUT && !busy; }
            @Override public int getSlots() { return 1; }
            @Override public ItemStack getStackInSlot(int slot) { return open(slot)?getItem(0).copy():ItemStack.EMPTY; }
            @Override public int getSlotLimit(int slot) { return open(slot)?inventory.getMaxStackSize():0; }
            @Override public boolean isItemValid(int slot,ItemStack stack) {
                return open(slot) && PowerStation.accepts(Factories.inspect(GridPowerEntity.this),stack);
            }
            @Override public ItemStack extractItem(int slot,int amount,boolean simulate) { return ItemStack.EMPTY; }
            @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
                if (!isItemValid(slot,stack) || !simulate && level.isClientSide) return stack;
                refresh();
                return insertFuel(stack,simulate);
            }
        };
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

    private void pullFuel(IItemHandler from,Factories.Line line) {
        for (int slot=0;slot<from.getSlots() && fuelLeft>0;slot++) {
            var offered=from.extractItem(slot,fuelLeft,true);
            if (!PowerStation.accepts(line,offered)) continue;
            int count=offered.getCount()-insertFuel(offered,true).getCount();
            if (count<=0) continue;
            var actual=from.extractItem(slot,count,false);
            if (actual.isEmpty()) continue;
            // 发生变化的槽位按实际物品重新判断，无法原路放回时在本机掉落
            var remainder=PowerStation.accepts(line,actual)?insertFuel(actual,false):actual;
            if (!remainder.isEmpty()) Block.popResource(level,worldPosition,from.insertItem(slot,remainder,false));
        }
    }

    private int generate(Factories.Line line) {
        if (energy==capacity() || paused(line)) return 0;
        // 新建机组先按原单机功率释放上次的零散余热，不能用普通燃料点燃聚变
        if (heat>0 && station.isEmpty()) line=Factories.NONE;
        int limit=Math.min(PowerStation.production(line,tier),capacity()-energy);
        int produced=0;
        do {
            if (heat==0) {
                int batch=PowerStation.yieldFE(line,tier,getItem(0));
                if (batch==0) break;
                inventory.removeItem(0,1);
                heat=batch;
                station=line.id();
            }
            int n=Math.min(limit-produced,heat);
            heat-=n;
            produced+=n;
            if (heat==0) station="";
        } while (produced<limit && !line.id().isEmpty());
        if (produced>0) {
            energy+=produced;
            setChanged();
        }
        return produced;
    }

    private void charge(int limit) {
        var stack=getItem(1);
        int transferLeft=remaining(limit);
        if (transferLeft==0 || energy==0 || stack.isEmpty()) return;
        var battery=stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (battery!=null && battery.canReceive())
            transfer(-battery.receiveEnergy(Math.min(energy,transferLeft),false));
    }

    // 依次轮换已加载邻居，只按对端实际接收或交付的数量扣账
    private void neighbors(Factories.Line line,int limit) {
        var front=getBlockState().getValue(Machines.FACING);
        int first=cursor;
        for (int i=0;i<sides.length;i++) {
            int index=(first+i)%sides.length;
            boolean input=sides[index]==INPUT && pull;
            if (!input && (sides[index]!=OUTPUT || !push || energy==0)) continue;
            boolean fuel=input && generator;
            int transferLeft=remaining(limit);
            if (fuel) {
                var stack=getItem(0);
                if (fuelLeft==0 || !stack.isEmpty() && stack.getCount()>=stack.getMaxStackSize()) continue;
            } else if (transferLeft==0 || input && energy>=capacity()) continue;
            var face=MachinePorts.side(front,index);
            var pos=worldPosition.relative(face);
            if (!level.hasChunkAt(pos)) continue;
            int before=fuel?fuelLeft:transferred;
            if (fuel) {
                var inventory=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,face.getOpposite());
                if (inventory!=null) pullFuel(inventory,line);
            } else {
                var other=level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,face.getOpposite());
                if (other==null) continue;
                if (input && other.canExtract()) transfer(other.extractEnergy(Math.min(transferLeft,capacity()-energy),false));
                else if (!input && other.canReceive()) transfer(-other.receiveEnergy(Math.min(transferLeft,energy),false));
            }
            if (before!=(fuel?fuelLeft:transferred) && cursor==first) cursor=(index+1)%sides.length;
        }
    }

    void tick() {
        refresh();
        var line=Factories.inspect(this);
        int limit=PowerStation.rate(line,tier);
        boolean generating=generator && generate(line)>0;
        // 对端回调期间关闭本机外部接口，防止环路重复读取尚未扣除的电量
        busy=true;
        try {
            charge(limit);
            if (pull || push && energy>0) neighbors(line,limit);
        } finally {
            busy=false;
        }
        boolean running=generator?generating:flow;
        flow=false;
        if (active!=running) {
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
        tag.putInt("Energy",energy);
        tag.putInt("Heat",heat);
        if (!station.isEmpty()) tag.putString("Station",station);
        tag.putBoolean("Pull",pull);
        tag.putBoolean("Push",push);
        tag.putIntArray("Sides",sides);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if (tag.contains("Active")) {
            active=tag.getBoolean("Active");
            return;
        }
        inventory.getItems().clear();
        ContainerHelper.loadAllItems(tag,inventory.getItems(),lookup);
        energy=Math.clamp(tag.getInt("Energy"),0,capacity());
        heat=generator?Math.max(0,tag.getInt("Heat")):0;
        station=heat==0?"":tag.getString("Station");
        pull=tier>=3 && tag.getBoolean("Pull");
        push=tier<3 || tag.getBoolean("Push");
        var saved=tag.getIntArray("Sides");
        if (saved.length==sides.length) System.arraycopy(saved,0,sides,0,sides.length);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=new CompoundTag();
        tag.putBoolean("Active",active);
        return withLight(tag);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
