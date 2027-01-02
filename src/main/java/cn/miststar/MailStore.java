package cn.miststar;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** 每段往来只有一份附件，双方按自己的视角读取同一份记录 */
final class MailStore extends SavedData {
    static final int PAGE = 16;
    private static final long GROUP_INTERVAL = 5 * 60_000L;
    private final Map<Pair, ThreadLog> threads = new LinkedHashMap<>();
    private long sequence;

    private record Pair(UUID first, UUID second) {
        static Pair of(UUID a, UUID b) { return a.compareTo(b)<0 ? new Pair(a,b) : new Pair(b,a); }
    }

    private static final class ThreadLog {
        final NavigableMap<Long, Entry> history = new TreeMap<>();
        final Set<UUID> unread = new HashSet<>();
    }

    private static final class Entry {
        final UUID sender;
        final long time;
        final String text;
        final NonNullList<ItemStack> items = NonNullList.withSize(PlayerLetterMenu.COUNT, ItemStack.EMPTY);
        int claimed;

        Entry(UUID sender, long time, String text) {
            this.sender=sender;
            this.time=time;
            this.text=text;
        }
    }

    static MailStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(MailStore::new,MailStore::load,null),"miststar_player_mail");
    }

    boolean unread(UUID me, UUID other) {
        var log=threads.get(Pair.of(me,other));
        return log!=null && log.unread.contains(me);
    }

    void read(UUID me, UUID other) {
        var log=threads.get(Pair.of(me,other));
        if (log!=null && log.unread.remove(me)) setDirty();
    }

    long lastTime(UUID me, UUID other) {
        var log=threads.get(Pair.of(me,other));
        return log==null ? 0 : log.history.lastEntry().getValue().time;
    }

    long append(UUID from, UUID to, String text, List<ItemStack> items, long time) {
        var log=threads.computeIfAbsent(Pair.of(from,to),key->new ThreadLog());
        var entry=new Entry(from,time,text);
        for (int i=0;i<items.size();i++) entry.items.set(i,items.get(i).copy());
        log.history.put(++sequence,entry);
        log.unread.add(to);
        setDirty();
        return sequence;
    }

    private static PlayerMail.Letter view(ThreadLog log, UUID me, long id) {
        var entry=log.history.get(id);
        var previous=log.history.lowerEntry(id);
        boolean stamp=previous==null || entry.time-previous.getValue().time>=GROUP_INTERVAL;
        return new PlayerMail.Letter(id,entry.sender.equals(me),entry.time,entry.text,
                List.copyOf(entry.items),stamp,entry.claimed);
    }

    PlayerMail.Letter letter(UUID me, UUID other, long id) {
        return view(threads.get(Pair.of(me,other)),me,id);
    }

    List<PlayerMail.Letter> page(UUID me, UUID other, long before) {
        var log=threads.get(Pair.of(me,other));
        if (log==null) return List.of();
        var rows=before==0 ? log.history : log.history.headMap(before,false);
        var result=new ArrayList<PlayerMail.Letter>();
        for (long id:rows.descendingKeySet()) {
            result.add(view(log,me,id));
            if (result.size()==PAGE) break;
        }
        Collections.reverse(result);
        return result;
    }

    boolean more(UUID me,UUID other,long first) {
        var log=threads.get(Pair.of(me,other));
        return log!=null && log.history.firstKey()<first;
    }

    boolean claim(ServerPlayer player, UUID sender, long id, int slot) {
        var log=threads.get(Pair.of(player.getUUID(),sender));
        if (log==null || slot<0 || slot>=PlayerLetterMenu.COUNT) return false;
        var entry=log.history.get(id);
        if (entry==null || !entry.sender.equals(sender) || (entry.claimed & (1<<slot))!=0) return false;
        var stack=entry.items.get(slot);
        if (stack.isEmpty()) return false;
        // 先计算整组能否放下，背包不足时不拆分邮件或丢到地面
        var inventory=player.getInventory();
        int needed=stack.getCount();
        for (var held:inventory.items) {
            if (held.isEmpty()) needed-=inventory.getMaxStackSize(stack);
            else if (ItemStack.isSameItemSameComponents(stack,held))
                needed-=Math.max(0,inventory.getMaxStackSize(held)-held.getCount());
            if (needed<=0) break;
        }
        if (needed>0) {
            if (player.connection!=null) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("mail.miststar.players.full"),true);
            return false;
        }
        entry.claimed|=1<<slot;
        setDirty();
        inventory.add(stack.copy());
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        var logs=new ListTag();
        threads.forEach((pair,log)->{
            var data=new CompoundTag();
            data.putUUID("First",pair.first);
            data.putUUID("Second",pair.second);
            data.putBoolean("UnreadFirst",log.unread.contains(pair.first));
            data.putBoolean("UnreadSecond",log.unread.contains(pair.second));
            var entries=new ListTag();
            log.history.forEach((id,entry)->{
                var row=new CompoundTag();
                row.putLong("Id",id);
                row.putLong("Time",entry.time);
                row.putBoolean("FromFirst",entry.sender.equals(pair.first));
                row.putString("Text",entry.text);
                row.putInt("Claimed",entry.claimed);
                ContainerHelper.saveAllItems(row,entry.items,lookup);
                entries.add(row);
            });
            data.put("Letters",entries);
            logs.add(data);
        });
        tag.put("Threads",logs);
        return tag;
    }

    static MailStore load(CompoundTag tag, HolderLookup.Provider lookup) {
        var store=new MailStore();
        for (var raw:tag.getList("Threads",Tag.TAG_COMPOUND)) {
            var data=(CompoundTag)raw;
            var pair=new Pair(data.getUUID("First"),data.getUUID("Second"));
            var log=new ThreadLog();
            if (data.getBoolean("UnreadFirst")) log.unread.add(pair.first);
            if (data.getBoolean("UnreadSecond")) log.unread.add(pair.second);
            for (var item:data.getList("Letters",Tag.TAG_COMPOUND)) {
                var row=(CompoundTag)item;
                long id=row.getLong("Id");
                var entry=new Entry(row.getBoolean("FromFirst") ? pair.first : pair.second,
                        row.getLong("Time"),row.getString("Text"));
                ContainerHelper.loadAllItems(row,entry.items,lookup);
                entry.claimed=row.getInt("Claimed");
                log.history.put(id,entry);
                store.sequence=Math.max(store.sequence,id);
            }
            store.threads.put(pair,log);
        }
        return store;
    }
}
