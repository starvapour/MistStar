package cn.miststar;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

enum BossRewards {
    CHANGMING("changming_defeated",BossMusic.CHANGMING), XINGLAN("xinglan_defeated",BossMusic.XINGLAN);

    private final String advancement,theme;
    BossRewards(String advancement,String theme) {
        this.advancement=advancement;
        this.theme=theme;
    }

    Item disc() {return BuiltInRegistries.ITEM.get(Cocoon.id(theme+"_disc"));}

    void loot(DamageSource source,boolean playerKill,RandomSource random,Consumer<ItemStack> drop) {
        drop.accept(new ItemStack(disc()));
        coins(source,playerKill,random,drop);
    }

    // 只计算致命攻击的武器。各面额独立判定，抢夺每级给各额外掉落加五个百分点。
    void coins(DamageSource source,boolean playerKill,RandomSource random,Consumer<ItemStack> drop) {
        int bonus=5*Math.min(3,FigurineDrops.looting(source,playerKill));
        drop.accept(new ItemStack(this==XINGLAN?Miststar.RED_COIN.get():Miststar.PURPLE_COIN.get()));
        if (this==XINGLAN && random.nextInt(100)<25+bonus) drop.accept(new ItemStack(Miststar.PURPLE_COIN.get()));
        if (random.nextInt(100)<50+bonus) drop.accept(new ItemStack(Miststar.WHITE_COIN.get(),1+random.nextInt(5)));
        if (random.nextInt(100)<60+bonus) drop.accept(new ItemStack(Miststar.BLUE_COIN.get(),1+random.nextInt(6)));
    }

    void award(ServerLevel w,Set<UUID> participants,DamageSource source) {
        // 致命一击会在 hurt 返回前进入 die，首次出手就击杀的玩家尚未加入战斗。
        if (source.getEntity() instanceof ServerPlayer p && !p.isCreative() && !p.isSpectator()
                && !source.is(DamageTypes.THORNS) && !participants.contains(p.getUUID())) {
            Wildlife.award(p,advancement);
        }
        for (var id:participants) {
            // 复活、换维度、重连后以当前的玩家实例为准。
            var player=w.getServer().getPlayerList().getPlayer(id);
            if (player==null && w.getPlayerByUUID(id) instanceof ServerPlayer local) player=local;
            if (player!=null && !player.hasDisconnected()) Wildlife.award(player,advancement);
            else Pending.get(w).add(this,id);
        }
    }

    // 只有已经赢得但尚未送达的成就跨存档保存，按首领种类和玩家去重。
    static final class Pending extends SavedData {
        private final Map<BossRewards,Set<UUID>> waiting=new EnumMap<>(BossRewards.class);

        static Pending get(ServerLevel w) {
            return w.getServer().overworld().getDataStorage().computeIfAbsent(
                    new Factory<>(Pending::new,(tag,provider)->load(tag),null),"miststar_boss_victories");
        }

        private void add(BossRewards reward,UUID id) {
            if (waiting.computeIfAbsent(reward,key->new HashSet<>()).add(id)) setDirty();
        }

        void deliver(ServerPlayer player) {
            waiting.forEach((reward,ids)->{
                if (ids.remove(player.getUUID())) {
                    Wildlife.award(player,reward.advancement);
                    setDirty();
                }
            });
        }

        static Pending load(CompoundTag tag) {
            var pending=new Pending();
            for (var reward:values()) {
                var ids=new HashSet<UUID>();
                for (var id:tag.getList(reward.advancement,Tag.TAG_INT_ARRAY)) ids.add(NbtUtils.loadUUID(id));
                if (!ids.isEmpty()) pending.waiting.put(reward,ids);
            }
            return pending;
        }

        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
            waiting.forEach((reward,ids)->{
                if (ids.isEmpty()) return;
                var list=new ListTag();
                for (var id:ids) list.add(NbtUtils.createUUID(id));
                tag.put(reward.advancement,list);
            });
            return tag;
        }
    }
}
