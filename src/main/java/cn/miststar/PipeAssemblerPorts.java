package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

final class PipeAssemblerPorts {
    private final PipeAssembler.Entity machine;
    private long tick=Long.MIN_VALUE;
    private int remaining,cursor;

    PipeAssemblerPorts(PipeAssembler.Entity machine) { this.machine=machine; }

    static IItemHandler port(PipeAssembler.Entity machine,Direction face) {
        int role=MachinePortState.material(machine.mode(face));
        return machine.tier<2 || role==0?null:machine.ports.new Cargo(face,role,false);
    }

    private int budget() {
        long now=machine.getLevel().getGameTime();
        if (now!=tick) {
            tick=now;
            remaining=PipeAssemblerTuning.items(machine.tier);
        }
        return remaining;
    }

    private final class Cargo implements IItemHandler {
        private final Direction face;
        private final int role;
        private final boolean local;
        Cargo(Direction face,int role,boolean local) {
            this.face=face;
            this.role=role;
            this.local=local;
        }

        private boolean open(int slot) {
            return slot>=0 && slot<getSlots() && (local || !machine.busy())
                    && MachinePortState.material(machine.mode(face))==role;
        }

        @Override public int getSlots() { return 5; }
        @Override public int getSlotLimit(int slot) { return open(slot)?64:0; }
        @Override public ItemStack getStackInSlot(int slot) {
            return open(slot)?machine.inventory.getItem(role==1?slot:slot+5).copy():ItemStack.EMPTY;
        }
        @Override public boolean isItemValid(int slot,ItemStack stack) {
            return role==1 && open(slot) && (machine.split || machine.armed) && PipeAssembler.Entity.accepts(machine.tier,machine.mask,machine.split,
                    machine.inventory,slot,stack);
        }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (!isItemValid(slot,stack) || !simulate && machine.getLevel().isClientSide) return stack;
            var old=machine.inventory.getItem(slot);
            if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(stack,old)) return stack;
            int n=Math.min(budget(),Math.min(stack.getCount(),stack.getMaxStackSize()-old.getCount()));
            if (n<=0) return stack;
            if (!simulate) {
                remaining-=n;
                machine.inventory.setItem(slot,stack.copyWithCount(old.getCount()+n));
            }
            return stack.copyWithCount(stack.getCount()-n);
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            if (role!=2 || !open(slot) || !simulate && machine.getLevel().isClientSide) return ItemStack.EMPTY;
            var old=machine.inventory.getItem(slot+5);
            int n=Math.min(budget(),Math.min(amount,old.getCount()));
            if (n<=0) return ItemStack.EMPTY;
            if (simulate) return old.copyWithCount(n);
            remaining-=n;
            return machine.inventory.removeItem(slot+5,n);
        }
    }

    // 主动收发和外部物流共用整机限额，轮换起始面以免同一端口长期占满
    void transfer() {
        var level=machine.getLevel();
        var front=machine.getBlockState().getValue(Machines.FACING);
        int start=cursor;
        for (int i=0;i<5 && budget()>0 && !machine.isRemoved();i++) {
            int index=(start+i)%5;
            int role=MachinePortState.material(machine.sides[index]);
            if (role==1?!machine.pull || !machine.split && !machine.armed:role!=2 || !machine.push)
                continue;
            Direction face=MachinePorts.side(front,index);
            var pos=machine.getBlockPos().relative(face);
            if (!level.hasChunkAt(pos)) continue;
            var neighbor=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,face.getOpposite());
            if (neighbor==null) continue;
            var local=new Cargo(face,role,true);
            int old=remaining;
            if (role==1) move(neighbor,local,false);
            else move(local,neighbor,true);
            if (remaining<old) cursor=(index+1)%5;
        }
    }

    private void move(IItemHandler from,IItemHandler to,boolean pushing) {
        for (int slot=0;slot<from.getSlots() && remaining>0 && !machine.isRemoved();slot++) {
            var sample=from.extractItem(slot,remaining,true);
            if (sample.isEmpty()) continue;
            int accepted=sample.getCount()-ItemHandlerHelper.insertItem(to,sample,true).getCount();
            if (accepted<=0) continue;
            var actual=from.extractItem(slot,accepted,false);
            if (actual.isEmpty()) continue;
            var rest=ItemHandlerHelper.insertItem(to,actual,false);
            if (rest.isEmpty()) continue;
            // 邻机实际收量小于模拟时退回原槽，若原槽不可访问则原地返还
            if (pushing && !machine.isRemoved()) {
                remaining+=rest.getCount();
                machine.inventory.setItem(slot+5,rest.copyWithCount(machine.inventory.getItem(slot+5).getCount()+rest.getCount()));
                continue;
            }
            if (!pushing) rest=from.insertItem(slot,rest,false);
            var pos=machine.getBlockPos();
            if (!rest.isEmpty()) Containers.dropItemStack(machine.getLevel(),pos.getX(),pos.getY(),pos.getZ(),rest);
        }
    }
}
