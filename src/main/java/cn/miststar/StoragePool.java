package cn.miststar;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

// 单元持有实物，主机只维护可重建的汇总和位置索引。位号对应本次装配的单元顺序。
final class StoragePool {
    private final StorageCore owner;
    private List<StorageStock> units=List.of();
    private final BitSet free=new BitSet(), occupied=new BitSet(), over=new BitSet();
    private final BitSet newType=new BitSet(), partial=new BitSet();
    private long capacity;
    private int typeLimit;
    private Total used=new Total();
    private FluidStack medium=FluidStack.EMPTY;
    private ArrayList<Row> rows=new ArrayList<>();
    private HashMap<Key,Row> index=new HashMap<>();
    private final HashSet<Reader> readers=new HashSet<>();
    private int nextId;

    StoragePool(StorageCore owner) { this.owner=owner; }
    int jackets;

    // 正常容量的总和可用 long 表示。异常超大存量只钳制显示，不截断后续出库的余额。
    private static final class Total {
        long value;
        private BigInteger excess;

        void add(long delta) {
            if (excess==null && delta<=Long.MAX_VALUE-value) {
                value+=delta;
                return;
            }
            var sum=(excess==null?BigInteger.valueOf(value):excess).add(BigInteger.valueOf(delta));
            excess=sum.bitLength()>63?sum:null;
            value=excess==null?sum.longValueExact():Long.MAX_VALUE;
        }
    }

    private record Key(ItemStack sample) {
        @Override public int hashCode() { return ItemStack.hashItemAndComponents(sample); }
        @Override public boolean equals(Object other) {
            return other instanceof Key key && ItemStack.isSameItemSameComponents(sample,key.sample);
        }
    }

    static final class Row {
        private final Key key;
        private final int limit;
        private final Total count=new Total();
        private final BitSet sources=new BitSet(), tails=new BitSet();
        private int slot,id;

        Row(ItemStack item,int slot,int id) {
            key=new Key(item.copyWithCount(1));
            limit=Math.max(1,key.sample.getMaxStackSize());
            this.slot=slot;
            this.id=id;
        }

        int id() { return id; }
        ItemStack sample() { return key.sample.copy(); }
        long count() { return count.value; }
    }

    // 每位查看者只顺序读取一次，已读条目的变化去重排队，未读条目直接取最新数量
    final class Reader {
        private final LinkedHashSet<Row> edits=new LinkedHashSet<>();
        private int cursor;

        boolean active() { return readers.contains(this); }
        boolean pending() { return cursor<rows.size() || !edits.isEmpty(); }
        void close() { readers.remove(this); edits.clear(); }
        void retry(Row row) { edits.addFirst(row); }

        Row next(boolean preferEdits) {
            if (!edits.isEmpty() && (preferEdits || cursor>=rows.size())) return edits.removeFirst();
            return rows.get(cursor++);
        }

        private void changed(Row row,Row moved) {
            if (row.slot<cursor) {
                edits.add(row);
                // 末行补位时，尚未发出的样品可能越过游标
                if (moved!=null && cursor<=rows.size()) edits.add(moved);
            }
            cursor=Math.min(cursor,rows.size());
        }
    }

    Reader watch() {
        var reader=new Reader();
        readers.add(reader);
        return reader;
    }

    int find(int id,ItemStack sample) {
        var row=index.get(new Key(sample));
        return row!=null && row.id==id && row.count.value>0 && row(row.slot)==row?row.slot:-1;
    }

    void bind(List<StorageCore> members) {
        jackets=0;
        readers.clear();
        nextId=0;
        units=List.of();
        rows=new ArrayList<>();
        index=new HashMap<>();
        used=new Total();
        medium=FluidStack.EMPTY;
        free.clear();
        occupied.clear();
        over.clear();
        newType.clear();
        partial.clear();
        if (members.isEmpty()) return;
        var unique=new HashSet<StorageStock>();
        var next=new ArrayList<StorageStock>(members.size());
        var fluid=FluidStack.EMPTY;
        for (var member:members) {
            var stock=member.local;
            if (member.jacket) jackets++;
            if (member.kind!=owner.kind || member.tier!=owner.tier || !unique.add(stock)) return;
            if (owner.kind==Storage.Kind.LIQUID || owner.kind==Storage.Kind.GAS) {
                var sample=stock.fluid();
                if (!sample.isEmpty()) {
                    if (!fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(sample,fluid)) return;
                    fluid=sample;
                }
            }
            next.add(stock);
        }
        units=next;
        medium=fluid;
        capacity=units.getFirst().localCapacity();
        typeLimit=units.getFirst().localTypeLimit();
        for (int i=0;i<units.size();i++) {
            var stock=units.get(i);
            update(i,0);
            for (int j=0;j<stock.size();j++) {
                var row=findOrAdd(stock.sample(j));
                long count=stock.count(j);
                row.count.add(count);
                mark(row,i,count);
            }
        }
    }

    private void update(int i,long before) {
        var local=units.get(i);
        long n=local.amount();
        used.add(n-before);
        free.set(i,n<capacity);
        occupied.set(i,n>0);
        over.set(i,n>capacity || local.size()>typeLimit);
        newType.set(i,n<capacity && local.size()<typeLimit);
        partial.set(i,n>0 && n<capacity);
    }

    // 热重载容量后只重查单元占用，不遍历所有物品。超额单元仍能出库。
    private void limits() {
        if (units.isEmpty()) return;
        long cap=units.getFirst().localCapacity();
        int types=units.getFirst().localTypeLimit();
        if (cap==capacity && types==typeLimit) return;
        capacity=cap;
        typeLimit=types;
        for (int i=0;i<units.size();i++) update(i,units.get(i).amount());
    }

    long amount() { return used.value; }
    long energy() { return owner.kind==Storage.Kind.POWER?amount():0; }
    int types() { return owner.kind==Storage.Kind.ITEM?rows.size():amount()>0?1:0; }
    boolean overflow() { limits(); return !over.isEmpty(); }
    FluidStack fluid() { return medium.copy(); }

    int receive(int n,boolean simulate) {
        return owner.kind==Storage.Kind.POWER?store(n,FluidStack.EMPTY,simulate):0;
    }

    int extract(int n,boolean simulate) {
        return owner.kind==Storage.Kind.POWER?remove(n,simulate):0;
    }

    boolean accepts(FluidStack value) {
        // 仓储容量来自全部单元，未全部绝热时只允许取出已有的深冷工质
        return StorageMedia.allowed(owner.kind,value)
                && ProcessFluids.accepts(value.getFluid(),owner.tier,!units.isEmpty() && jackets==units.size());
    }

    int fill(FluidStack value,boolean simulate) {
        if (!accepts(value) || !medium.isEmpty()
                && !FluidStack.isSameFluidSameComponents(medium,value)) return 0;
        return store(value.getAmount(),value,simulate);
    }

    FluidStack drain(int max,boolean simulate) {
        if (max<=0 || medium.isEmpty()) return FluidStack.EMPTY;
        var sample=medium;
        int sent=remove(max,simulate);
        return sent==0?FluidStack.EMPTY:sample.copyWithAmount(sent);
    }

    private int store(int n,FluidStack fluid,boolean simulate) {
        if (n<=0 || overflow()) return 0;
        int accepted=(int)Math.min(n,capacity*units.size()-amount());
        if (simulate) return accepted;
        int left=accepted;
        while (left>0) {
            int i=(partial.isEmpty()?free:partial).nextSetBit(0);
            if (i<0) break;
            var local=units.get(i);
            long before=local.amount();
            int got=owner.kind==Storage.Kind.POWER?local.receive(left,false)
                    :local.fill(fluid.copyWithAmount(left),false);
            if (got<=0) break;
            if (medium.isEmpty() && !fluid.isEmpty()) medium=fluid.copyWithAmount(1);
            update(i,before);
            left-=got;
        }
        return accepted-left;
    }

    private int remove(int n,boolean simulate) {
        if (n<=0) return 0;
        int sent=(int)Math.min(n,amount());
        if (simulate) return sent;
        limits();
        int left=sent;
        while (left>0) {
            int i=(over.isEmpty()?occupied:over).nextSetBit(0);
            if (i<0) break;
            var local=units.get(i);
            long before=local.amount();
            int got=owner.kind==Storage.Kind.POWER?local.extract(left,false):local.drain(left,false).getAmount();
            if (got<=0) break;
            update(i,before);
            left-=got;
        }
        if (amount()==0) medium=FluidStack.EMPTY;
        return sent-left;
    }

    int size() { return rows.size(); }
    int slot(ItemStack item) {
        var row=item.isEmpty()?null:index.get(new Key(item));
        return row==null?-1:row.slot;
    }

    private Row row(int slot) { return slot>=0 && slot<rows.size()?rows.get(slot):null; }
    ItemStack sample(int slot) {
        var row=row(slot);
        return row==null?ItemStack.EMPTY:row.key.sample.copy();
    }
    long count(int slot) {
        var row=row(slot);
        return row==null?0:row.count.value;
    }

    private Row findOrAdd(ItemStack stack) {
        var row=index.get(new Key(stack));
        if (row!=null) return row;
        if (nextId==Integer.MAX_VALUE) {
            readers.clear();
            nextId=0;
            for (var entry:rows) entry.id=nextId++;
        }
        row=new Row(stack,rows.size(),nextId++);
        rows.add(row);
        index.put(row.key,row);
        return row;
    }

    private static void mark(Row row,int i,long count) {
        row.sources.set(i,count>0);
        row.tails.set(i,count%row.limit!=0);
    }

    private void adjust(Row row,int i,long before,int delta) {
        update(i,before);
        row.count.add(delta);
        Row moved=null;
        if (row.count.value==0) {
            index.remove(row.key);
            var last=rows.removeLast();
            if (last!=row) {
                moved=last;
                last.slot=row.slot;
                rows.set(row.slot,last);
            }
        } else {
            var local=units.get(i);
            mark(row,i,local.count(local.slot(row.key.sample)));
        }
        if (!readers.isEmpty()) for (var reader:readers) reader.changed(row,moved);
    }

    ItemStack insert(ItemStack stack,boolean simulate) {
        int n=insertCount(stack,stack.getCount(),simulate);
        if (n==0) return stack;
        return n==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-n);
    }

    int insertCount(ItemStack stack,int requested,boolean simulate) {
        if (requested<=0 || owner.kind!=Storage.Kind.ITEM || !StorageStock.allowed(stack) || overflow()) return 0;
        int offered=Math.min(requested,stack.getCount());
        var row=index.get(new Key(stack));
        if (row==null && newType.isEmpty()) return 0;
        // 与货架和索引一致，以单件样品的上限计算散组和空组，避免限流时受原堆数量影响
        int left=offered;
        int limit=row!=null?row.limit:Math.max(1,stack.getCount()==1
                ?stack.getMaxStackSize():stack.copyWithCount(1).getMaxStackSize());
        // 先补齐散组，再在同类货架上开整组。模拟时第二步只计算空组，不能重复计算散组。
        if (row!=null) {
            for (int i=row.tails.nextSetBit(0);i>=0 && left>0;i=row.tails.nextSetBit(i+1)) {
                var local=units.get(i);
                int space=limit-(int)(local.count(local.slot(stack))%limit);
                left-=put(i,row,stack,Math.min(left,space),simulate);
            }
            if (left>0) left=fillGroups(row,true,stack,limit,left,simulate);
        }
        if (left>0) left=fillGroups(row,false,stack,limit,left,simulate);
        return offered-left;
    }

    // 按位号递增求交集或差集。放入货物只更新当前单元，下一位起仍可直接读取
    private int fillGroups(Row row,boolean same,ItemStack stack,int limit,int left,boolean simulate) {
        var candidates=same?free:newType;
        int i=candidates.nextSetBit(0);
        while (i>=0 && left>0) {
            if (row!=null) {
                int next=same?row.sources.nextSetBit(i):row.sources.nextClearBit(i);
                if (next<0) break;
                if (next!=i) {
                    i=candidates.nextSetBit(next);
                    continue;
                }
            }
            long space=(capacity-units.get(i).amount())*limit;
            left-=put(i,row,stack,(int)Math.min(left,space),simulate);
            i=candidates.nextSetBit(i+1);
        }
        return left;
    }

    private int put(int i,Row row,ItemStack stack,int n,boolean simulate) {
        if (simulate) return n;
        var local=units.get(i);
        long before=local.amount();
        int inserted=local.insertCount(stack,n,false);
        if (inserted>0) adjust(row==null?findOrAdd(stack):row,i,before,inserted);
        return inserted;
    }

    ItemStack take(int slot,int n,boolean simulate) {
        var row=row(slot);
        if (row==null || n<=0) return ItemStack.EMPTY;
        int sent=(int)Math.min(row.count.value,Math.min(n,row.limit));
        if (simulate) return row.key.sample.copyWithCount(sent);
        limits();
        int left=sent;
        if (!over.isEmpty()) {
            var excess=(BitSet)over.clone();
            excess.and(row.sources);
            left=takeFrom(row,excess,left);
        }
        if (left>0) left=takeFrom(row,row.sources,left);
        return left==sent?ItemStack.EMPTY:row.key.sample.copyWithCount(sent-left);
    }

    private int takeFrom(Row row,BitSet candidates,int left) {
        for (int i=candidates.nextSetBit(0);i>=0 && left>0;i=candidates.nextSetBit(i+1)) {
            var local=units.get(i);
            long before=local.amount();
            int got=local.takeCount(local.slot(row.key.sample),left,false);
            if (got>0) adjust(row,i,before,-got);
            left-=got;
        }
        return left;
    }
}
