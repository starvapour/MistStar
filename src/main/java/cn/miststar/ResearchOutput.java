package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

// 对撞室背板只传送探测板的记录，粒子引出口不提供物品能力
final class ResearchOutput extends SimpleContainer {
    private final ResearchCore core;
    private final BlockPos plate,target;
    private Port port;
    private boolean push=true,sending;
    private long nextAttempt;

    ResearchOutput(ResearchCore core) {
        super(1);
        this.core=core;
        plate=ResearchPlan.pos(core.getBlockPos(),core.facing(),false,ResearchPlan.DATA_PORT);
        target=plate.relative(core.facing().getOpposite());
        addListener(c->core.sync());
    }

    boolean active() { return push; }

    void toggle() {
        push=!push;
        nextAttempt=0;
        core.sync();
    }

    boolean full() {
        var stack=getItem(0);
        return !stack.isEmpty() && stack.getCount()>=getMaxStackSize(stack);
    }

    void record() {
        var stack=getItem(0);
        if (stack.isEmpty()) setItem(0,new ItemStack(Wildlife.get(Research.DATA)));
        else {
            stack.grow(1);
            setChanged();
        }
        nextAttempt=0;
    }

    void reconnect() {
        port=null;
        var level=core.getLevel();
        level.invalidateCapabilities(plate);
        MachinePortState.dirty(level,target);
    }

    IItemHandler port(ResearchNode node) {
        if (!core.online()) return null;
        if (port==null || port.node()!=node) port=new Port(this,node);
        return port;
    }

    private record Port(ResearchOutput output,ResearchNode node) implements IItemHandler {
        private boolean valid(int slot) {
            return slot==0 && output.port==this && !output.sending && output.core.online() && node.owner()==output.core;
        }
        @Override public int getSlots() { return 1; }
        @Override public int getSlotLimit(int slot) { return valid(slot)?64:0; }
        @Override public boolean isItemValid(int slot,ItemStack stack) { return false; }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) { return stack; }
        @Override public ItemStack getStackInSlot(int slot) {
            return valid(slot)?output.getItem(0).copy():ItemStack.EMPTY;
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            if (!valid(slot) || amount<=0 || !(output.core.getLevel() instanceof ServerLevel world)
                    || !world.getServer().isSameThread()) return ItemStack.EMPTY;
            var current=output.getItem(0);
            if (current.isEmpty()) return ItemStack.EMPTY;
            return simulate?current.copyWithCount(Math.min(amount,current.getCount())):output.removeItem(0,amount);
        }
    }

    void send(ServerLevel level,long now) {
        if (!push || sending || isEmpty() || now<nextAttempt) return;
        nextAttempt=now+10;
        var pos=core.getBlockPos();
        if (!VaporCloud.loaded(level,target)) return;
        var sink=level.getCapability(Capabilities.ItemHandler.BLOCK,target,core.facing());
        if (sink==null || !core.online() || isEmpty()) return;
        // 先取走本批再调用外部库存，阻止回环和拆机回调重复取出
        sending=true;
        var batch=removeItemNoUpdate(0);
        var rest=batch;
        try {
            rest=ItemHandlerHelper.insertItemStacked(sink,batch.copy(),false);
        } finally {
            sending=false;
            if (rest.isEmpty()) setChanged();
            else if (core.isRemoved()) Containers.dropItemStack(level,pos.getX(),pos.getY(),pos.getZ(),rest);
            else if (rest.getCount()!=batch.getCount()) setItem(0,rest);
            else getItems().set(0,batch);
        }
    }

    void save(CompoundTag tag,HolderLookup.Provider lookup) {
        tag.putBoolean("PushData",push);
        if (!isEmpty()) tag.put("PhysicsData",getItem(0).save(lookup));
    }

    void writeVisual(CompoundTag tag) {
        tag.putInt("DataCount",getItem(0).getCount());
        tag.putBoolean("PushData",push);
    }

    void readVisual(CompoundTag tag) {
        int count=Math.clamp(tag.getInt("DataCount"),0,64);
        getItems().set(0,count==0?ItemStack.EMPTY:new ItemStack(Wildlife.get(Research.DATA),count));
        push=tag.getBoolean("PushData");
    }

    void load(CompoundTag tag,HolderLookup.Provider lookup) {
        push=!tag.contains("PushData") || tag.getBoolean("PushData");
        var stack=ItemStack.parseOptional(lookup,tag.getCompound("PhysicsData"));
        getItems().set(0,stack.is(Wildlife.get(Research.DATA))?stack:ItemStack.EMPTY);
        nextAttempt=0;
    }
}
