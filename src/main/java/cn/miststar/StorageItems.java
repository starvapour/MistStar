package cn.miststar;

import io.netty.buffer.Unpooled;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;

// 菜单内的货目只随当前查看者存活，服务端保留已发样品用于复核取货请求
final class StorageItems {
    private static final int LIMIT=512, NORMAL=48*1024;
    static final int MAXIMUM=768*1024;
    private static final int NUMBER=0,SAMPLE=1,LIMITED=2,FLUID=3,FLUID_LIMITED=4;
    private record Entry(ItemStack sample,FluidStack fluid,long count,boolean limited) {
        Entry amount(long n) { return new Entry(sample,fluid,n,limited); }
    }

    private final LinkedHashMap<Integer,Entry> entries=new LinkedHashMap<>();
    private final Collection<Integer> ids=Collections.unmodifiableSet(entries.keySet());
    private long revision,catalog;

    Collection<Integer> ids() { return ids; }
    long revision() { return revision; }
    long catalog() { return catalog; }
    long count(int id) {
        var row=entries.get(id);
        return row==null?0:row.count;
    }
    ItemStack sample(int id) {
        var row=entries.get(id);
        return row==null?ItemStack.EMPTY:row.sample;
    }
    FluidStack fluid(int id) {
        var row=entries.get(id);
        return row==null?FluidStack.EMPTY:row.fluid;
    }
    boolean limited(int id) {
        var row=entries.get(id);
        return row!=null && row.limited;
    }

    void clear() {
        if (!entries.isEmpty()) {
            entries.clear();
            catalog++;
            revision++;
        }
    }

    // 小批次按真实编码字节数截断，较大的单条独占一包，异常组件仅展示基础物品
    private static boolean encode(RegistryFriendlyByteBuf buf,ItemStack sample,FluidStack fluid,int start) {
        int before=buf.writerIndex();
        boolean media=!fluid.isEmpty();
        try {
            buf.writeByte(media?FLUID:SAMPLE);
            if (media) FluidStack.STREAM_CODEC.encode(buf,fluid);
            else ItemStack.STREAM_CODEC.encode(buf,sample);
            if (buf.writerIndex()-start<=MAXIMUM) {
                if (media?fluid.isComponentsPatchEmpty():sample.getComponentsPatch().isEmpty()) return true;
                // 短标签密集的 NBT 可能在解码时先达到内存配额，借用本次写入的切片核验
                var slice=buf.slice(before+1,buf.writerIndex()-before-1);
                var test=new RegistryFriendlyByteBuf(slice,buf.registryAccess(),buf.getConnectionType());
                if (media) {
                    var decoded=FluidStack.STREAM_CODEC.decode(test);
                    if (!test.isReadable() && FluidStack.matches(decoded,fluid)) return true;
                } else {
                    var decoded=ItemStack.STREAM_CODEC.decode(test);
                    if (!test.isReadable() && decoded.is(sample.getItem()) && decoded.getCount()==1) return true;
                }
            }
        } catch (RuntimeException ignored) {
            // 超过缓冲上限或组件自身的编码上限时回退到只读条目
        }
        buf.writerIndex(before);
        buf.writeByte(media?FLUID_LIMITED:LIMITED);
        if (media) FluidStack.STREAM_CODEC.encode(buf,new FluidStack(fluid.getFluid(),1));
        else ItemStack.STREAM_CODEC.encode(buf,new ItemStack(sample.getItem()));
        return false;
    }

    byte[] batch(StoragePool.Reader reader,ServerPlayer player) {
        var bytes=Unpooled.buffer(512,MAXIMUM+NORMAL);
        try {
            var buf=new RegistryFriendlyByteBuf(bytes,player.registryAccess(),player.connection.getConnectionType());
            for (int i=0;i<LIMIT && reader.pending() && buf.writerIndex()<NORMAL;i++) {
                var row=reader.next((i&1)==0);
                int id=row.id();
                long n=row.count();
                var prior=entries.get(id);
                if ((prior==null?0:prior.count)==n) continue;
                int start=buf.writerIndex();
                buf.writeVarInt(id);
                buf.writeVarLong(n);
                boolean limited=prior!=null && prior.limited;
                if (n==0) {
                    entries.remove(id);
                } else if (prior!=null) {
                    buf.writeByte(NUMBER);
                    entries.put(id,prior.amount(n));
                } else {
                    var sample=row.sample();
                    var fluid=row.fluid();
                    limited=!encode(buf,sample,fluid,start);
                    if (start>0 && buf.writerIndex()>NORMAL) {
                        buf.writerIndex(start);
                        reader.retry(row);
                        break;
                    }
                    entries.put(id,new Entry(sample,fluid,n,limited));
                    if (limited) break;
                }
            }
            if (!buf.isReadable()) return null;
            revision++;
            var payload=new byte[buf.readableBytes()];
            buf.readBytes(payload);
            return payload;
        } finally { bytes.release(); }
    }

    void accept(byte[] data,RegistryAccess registries,ConnectionType connection) {
        var bytes=Unpooled.wrappedBuffer(data);
        try {
            var buf=new RegistryFriendlyByteBuf(bytes,registries,connection);
            while (buf.isReadable()) {
                int id=buf.readVarInt();
                long n=buf.readVarLong();
                if (n==0) {
                    entries.remove(id);
                    catalog++;
                    continue;
                }
                int kind=buf.readUnsignedByte();
                if (kind==NUMBER) {
                    var prior=entries.get(id);
                    if (prior!=null) entries.put(id,prior.amount(n));
                } else {
                    if (kind==FLUID || kind==FLUID_LIMITED)
                        entries.put(id,new Entry(ItemStack.EMPTY,FluidStack.STREAM_CODEC.decode(buf),n,kind==FLUID_LIMITED));
                    else entries.put(id,new Entry(ItemStack.STREAM_CODEC.decode(buf),FluidStack.EMPTY,n,kind==LIMITED));
                    catalog++;
                }
            }
            revision++;
        } finally { bytes.release(); }
    }
}
