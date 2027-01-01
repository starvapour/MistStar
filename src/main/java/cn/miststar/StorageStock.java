package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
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
    private LinkedHashMap<Medium,Volume> media;
    private final ArrayList<Entry> items=new ArrayList<>();
    private final HashMap<Key,Entry> index=new HashMap<>();

    StorageStock(StorageCore core) { this.core=core; }

    long localCapacity() { return StorageConfig.unit(core.kind,core.tier); }
    int localTypeLimit() { return core.kind==Storage.Kind.ITEM?StorageConfig.types(core.tier):0; }
    long amount() { return used; }
    long energy() { return core.kind==Storage.Kind.POWER?used:0; }
    int types() { return core.kind==Storage.Kind.ITEM?items.size():media!=null?media.size():used>0?1:0; }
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

    // 介质以流体及其全部组件分仓，键中的样品从不交给外部改写
    static final class Medium {
        private final FluidStack sample;
        private final int hash;
        Medium(FluidStack sample) {
            this.sample=sample;
            hash=FluidStack.hashFluidAndComponents(sample);
        }
        FluidStack sample() { return sample; }
        Medium snapshot() { return new Medium(sample.copyWithAmount(1)); }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object other) {
            return other instanceof Medium key && FluidStack.isSameFluidSameComponents(sample,key.sample);
        }
    }

    // 只有首次入仓的样品需要快照。数量原位更新，既不替换键，也不更改先入先出顺序。
    private static final class Volume {
        long amount;
    }

    FluidStack fluid() { return media==null || media.isEmpty()?FluidStack.EMPTY:media.firstEntry().getKey().sample.copy(); }

    void eachFluid(BiConsumer<Medium,Long> visitor) {
        if (media!=null) media.forEach((key,volume)->visitor.accept(key,volume.amount));
    }

    private void addFluid(Medium key,long count) {
        if (media==null) media=new LinkedHashMap<>();
        var volume=media.get(key);
        if (volume==null) {
            volume=new Volume();
            media.put(key,volume);
        }
        volume.amount+=count;
        used+=count;
    }

    int fill(FluidStack value,boolean simulate) {
        if (!StorageMedia.allowed(core.kind,value) || !ProcessFluids.accepts(value.getFluid(),core.tier,core.jacket)) return 0;
        int accepted=room(value.getAmount());
        if (!simulate && accepted>0) {
            addFluid(new Medium(value.copyWithAmount(1)),accepted);
            core.changed();
        }
        return accepted;
    }

    // 总仓已检查介质和总流量，传入其私有的一毫桶快照。分摊到多个单元时仍逐个检查绝热层。
    int fillFromPool(Medium key,int limit) {
        if (!ProcessFluids.accepts(key.sample.getFluid(),core.tier,core.jacket)) return 0;
        int accepted=room(limit);
        if (accepted>0) {
            addFluid(key,accepted);
            core.changed();
        }
        return accepted;
    }

    FluidStack drain(int max,boolean simulate) {
        if (max<=0 || media==null || media.isEmpty()) return FluidStack.EMPTY;
        var key=media.firstEntry().getKey();
        int n=drain(key,max,simulate);
        return key.sample.copyWithAmount(n);
    }

    int drain(Medium key,int max,boolean simulate) {
        if (max<=0 || media==null) return 0;
        var volume=media.get(key);
        if (volume==null) return 0;
        int n=(int)Math.min(max,volume.amount);
        if (!simulate) {
            used-=n;
            volume.amount-=n;
            if (volume.amount==0) media.remove(key);
            core.changed();
        }
        return n;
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
        else if (media!=null && media.size()>1) {
            var list=new ListTag();
            media.forEach((key,volume)->{
                var row=new CompoundTag();
                row.put("Fluid",key.sample.saveOptional(access));
                row.putLong("Amount",volume.amount);
                list.add(row);
            });
            stock.put("Fluids",list);
        } else {
            stock.putLong("Amount",used);
            if (media!=null) stock.put("Fluid",fluid().saveOptional(access));
        }
        tag.put(KEY,stock);
    }

    void load(CompoundTag tag,HolderLookup.Provider access) {
        used=0;
        media=null;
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
        } else if (core.kind==Storage.Kind.POWER) used=Math.max(0L,stock.getLong("Amount"));
        else if (stock.contains("Fluids",Tag.TAG_LIST)) {
            var list=stock.getList("Fluids",Tag.TAG_COMPOUND);
            for (int i=0;i<list.size();i++) loadFluid(list.getCompound(i),access);
        } else loadFluid(stock,access);
    }

    private void loadFluid(CompoundTag row,HolderLookup.Provider access) {
        long n=row.getLong("Amount");
        if (n<=0 || n>Long.MAX_VALUE-used) return;
        var sample=FluidStack.parseOptional(access,row.getCompound("Fluid"));
        if (StorageMedia.allowed(core.kind,sample)) addFluid(new Medium(sample.copyWithAmount(1)),n);
    }
}
