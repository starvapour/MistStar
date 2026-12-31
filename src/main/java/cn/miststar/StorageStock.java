package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

// 入口负责校验装配状态和当刻流量。这里仅按实际存量和当前容量记账，缩容不会重写旧库存。
final class StorageStock {
    static final String KEY="StorageStock";
    private final StorageCore core;
    private long used;
    private FluidStack medium=FluidStack.EMPTY;
    private final ArrayList<Entry> items=new ArrayList<>();
    private final HashMap<Key,Entry> index=new HashMap<>();

    StorageStock(StorageCore core) { this.core=core; }

    long localCapacity() { return StorageConfig.unit(core.kind,core.tier); }
    int localTypeLimit() { return core.kind==Storage.Kind.ITEM?StorageConfig.types(core.tier):0; }
    long amount() { return used; }
    long energy() { return core.kind==Storage.Kind.POWER?used:0; }
    int types() { return core.kind==Storage.Kind.ITEM?items.size():used>0?1:0; }
    boolean overflow() {
        return used>localCapacity() || core.kind==Storage.Kind.ITEM && items.size()>localTypeLimit();
    }

    private int room(int n) {
        return n>0?(int)Math.min(n,Math.max(0,localCapacity()-used)):0;
    }

    int receive(int n,boolean simulate) {
        if (core.kind!=Storage.Kind.POWER) return 0;
        int accepted=room(n);
        if (!simulate && accepted>0) {
            used+=accepted;
            core.changed();
        }
        return accepted;
    }

    int extract(int n,boolean simulate) {
        if (core.kind!=Storage.Kind.POWER || n<=0) return 0;
        int sent=(int)Math.min(n,used);
        if (!simulate && sent>0) {
            used-=sent;
            core.changed();
        }
        return sent;
    }

    FluidStack fluid() { return medium.copy(); }

    int fill(FluidStack value,boolean simulate) {
        if (!StorageMedia.allowed(core.kind,value) || !ProcessFluids.accepts(value.getFluid(),core.tier,core.jacket) || !medium.isEmpty()
                && !FluidStack.isSameFluidSameComponents(medium,value)) return 0;
        int accepted=room(value.getAmount());
        if (!simulate && accepted>0) {
            if (medium.isEmpty()) medium=value.copyWithAmount(1);
            used+=accepted;
            core.changed();
        }
        return accepted;
    }

    FluidStack drain(int max,boolean simulate) {
        if (max<=0 || medium.isEmpty()) return FluidStack.EMPTY;
        int n=(int)Math.min(max,used);
        var sent=medium.copyWithAmount(n);
        if (!simulate) {
            used-=n;
            if (used==0) medium=FluidStack.EMPTY;
            core.changed();
        }
        return sent;
    }

    // 计数不参与哈希。仅把私有的一件样品写入索引，查询和出库都不暴露它。
    private record Key(ItemStack item) {
        @Override public int hashCode() { return ItemStack.hashItemAndComponents(item); }
        @Override public boolean equals(Object other) {
            return other instanceof Key key && ItemStack.isSameItemSameComponents(item,key.item);
        }
    }

    private static final class Entry {
        final ItemStack sample;
        final int limit;
        int slot;
        long count;

        Entry(ItemStack stack,int slot) {
            sample=stack.copyWithCount(1);
            limit=Math.max(1,sample.getMaxStackSize());
            this.slot=slot;
        }

        long stacks(long n) { return n==0?0:1+(n-1)/limit; }
        long stacks() { return stacks(count); }
    }

    int size() { return items.size(); }

    int slot(ItemStack item) {
        var entry=item.isEmpty()?null:index.get(new Key(item));
        return entry==null?-1:entry.slot;
    }

    private Entry entry(int slot) { return slot>=0 && slot<items.size()?items.get(slot):null; }

    ItemStack sample(int slot) {
        var entry=entry(slot);
        return entry==null?ItemStack.EMPTY:entry.sample.copy();
    }

    long count(int slot) {
        var entry=entry(slot);
        return entry==null?0:entry.count;
    }

    private void add(Entry entry,long n) {
        long before=entry.stacks();
        entry.count+=n;
        used+=entry.stacks()-before;
        if (before==0) {
            items.add(entry);
            index.put(new Key(entry.sample),entry);
        }
    }

    static boolean allowed(ItemStack stack) {
        if (stack.isEmpty() || StorageCore.hasContents(stack)) return false;
        // 也检查其他容器包裹的单元，普通原料无需扫描任何库存。
        var box=stack.get(DataComponents.CONTAINER);
        if (box!=null) for (var nested:box.nonEmptyItems()) if (!allowed(nested)) return false;
        var bundle=stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle!=null) for (var nested:bundle.items()) if (!allowed(nested)) return false;
        return true;
    }

    ItemStack insert(ItemStack stack,boolean simulate) {
        int n=insertCount(stack,stack.getCount(),simulate);
        if (n==0) return stack;
        return n==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-n);
    }

    int insertCount(ItemStack stack,int requested,boolean simulate) {
        if (requested<=0 || core.kind!=Storage.Kind.ITEM || !allowed(stack)) return 0;
        int types=localTypeLimit();
        long free=localCapacity()-used;
        if (free<0 || items.size()>types) return 0;
        var entry=index.get(new Key(stack));
        if (entry==null) {
            if (free==0 || items.size()==types) return 0;
            entry=new Entry(stack,items.size());
        }
        // 即便没有空组，末组仍可补齐。先限到本次最多可传入的组数，避免大容量乘法溢出。
        long remainder=entry.count%entry.limit;
        long space=Math.min(free,Integer.MAX_VALUE)*entry.limit+(remainder==0?0:entry.limit-remainder);
        int n=(int)Math.min(Math.min(requested,stack.getCount()),Math.min(Long.MAX_VALUE-entry.count,space));
        if (n>0 && !simulate) {
            add(entry,n);
            core.changed();
        }
        return n;
    }

    ItemStack take(int slot,int n,boolean simulate) {
        var entry=entry(slot);
        if (entry==null || n<=0) return ItemStack.EMPTY;
        return entry.sample.copyWithCount(takeCount(slot,n,simulate));
    }

    // 整仓在合并多个单元的出库数量后才复制一次样品
    int takeCount(int slot,int n,boolean simulate) {
        var entry=entry(slot);
        if (entry==null || n<=0) return 0;
        int sent=(int)Math.min(entry.count,Math.min(n,entry.limit));
        if (!simulate) {
            long before=entry.stacks();
            entry.count-=sent;
            used-=before-entry.stacks();
            if (entry.count==0) {
                index.remove(new Key(entry.sample));
                var last=items.removeLast();
                if (last!=entry) {
                    last.slot=slot;
                    items.set(slot,last);
                }
            }
            core.changed();
        }
        return sent;
    }

    private ListTag saveItems(HolderLookup.Provider access) {
        var list=new ListTag();
        for (var entry:items) {
            var row=new CompoundTag();
            row.put("Sample",entry.sample.save(access));
            row.putLong("Count",entry.count);
            list.add(row);
        }
        return list;
    }

    void save(CompoundTag tag,HolderLookup.Provider access) {
        if (used==0) {
            tag.remove(KEY);
            return;
        }
        var stock=new CompoundTag();
        stock.putString("Kind",core.kind.name());
        if (core.kind==Storage.Kind.ITEM) stock.put("Items",saveItems(access));
        else {
            stock.putLong("Amount",used);
            if (!medium.isEmpty()) stock.put("Fluid",medium.saveOptional(access));
        }
        tag.put(KEY,stock);
    }

    void load(CompoundTag tag,HolderLookup.Provider access) {
        used=0;
        medium=FluidStack.EMPTY;
        items.clear();
        index.clear();
        var stock=tag.getCompound(KEY);
        if (!core.kind.name().equals(stock.getString("Kind"))) return;
        if (core.kind==Storage.Kind.ITEM) {
            var list=stock.getList("Items",Tag.TAG_COMPOUND);
            for (int i=0;i<list.size();i++) {
                var row=list.getCompound(i);
                long count=row.getLong("Count");
                if (count<=0) continue;
                var item=ItemStack.parseOptional(access,row.getCompound("Sample"));
                if (item.isEmpty()) continue;
                var entry=index.get(new Key(item));
                if (entry==null) entry=new Entry(item,items.size());
                if (count<=Long.MAX_VALUE-entry.count
                        && entry.stacks(entry.count+count)-entry.stacks()<=Long.MAX_VALUE-used) add(entry,count);
            }
        } else {
            long n=stock.getLong("Amount");
            if (n<=0) return;
            if (core.kind!=Storage.Kind.POWER) {
                var sample=FluidStack.parseOptional(access,stock.getCompound("Fluid"));
                if (!StorageMedia.allowed(core.kind,sample)) return;
                medium=sample.copyWithAmount(1);
            }
            used=n;
        }
    }
}
