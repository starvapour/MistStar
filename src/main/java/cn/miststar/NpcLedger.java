package cn.miststar;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.trading.MerchantOffers;

final class NpcLedger {
    private final LanxingNpc npc;
    private CompoundTag relations = new CompoundTag();
    private long lastWindow = -1;
    private int unlocked;
    private boolean bankStock;
    int branch;
    MerchantOffers offers = new MerchantOffers();

    NpcLedger(LanxingNpc npc) { this.npc = npc; }

    int tier() {
        int xp = npc.getVillagerXp();
        int rank = xp < 10 ? 1 : xp < 70 ? 2 : xp < 150 ? 3 : xp < 250 ? 4 : 5;
        return Bank.isClerk(npc) ? rank : Math.min(rank, NpcSpecialty.maxTier(npc.role()));
    }

    // 银行只按当前汇率建单，同一交易窗口复用同一份报价。
    private void rebuildBank() {
        offers = Bank.offers();
        bankStock = true;
        unlocked = branch = 0;
    }

    void overrideOffers(MerchantOffers value) {
        if (Bank.isClerk(npc)) {
            rebuildBank();
            return;
        }
        bankStock = false;
        value.removeIf(NpcTrades::exchange);
        offers = value;
        if (offers.isEmpty()) unlocked = 0;
    }

    MerchantOffers stock() {
        if (Bank.isClerk(npc)) {
            if (!bankStock) rebuildBank();
            return offers;
        }
        if (bankStock) overrideOffers(new MerchantOffers());
        if (npc.cityChild() || npc.role().cityGuard()) return offers;
        if (npc.level() instanceof ServerLevel level) {
            if (branch == 0) {
                branch = NpcSpecialty.choose(npc, level);
                // 既有商人只补已解锁级别的特色条目，保留原书籍、唱片和售罄状态
                for (int i = 1; i <= unlocked; i++) NpcTrades.append(npc, i, offers, level, false);
            }
            while (unlocked < tier()) NpcTrades.append(npc, ++unlocked, offers, level, true);
        }
        return offers;
    }

    private CompoundTag account(ServerPlayer player) {
        String key = player.getStringUUID();
        if (!relations.contains(key)) relations.put(key, new CompoundTag());
        return relations.getCompound(key);
    }

    boolean refuses(ServerPlayer player) {
        return account(player).getLong("Until") > npc.level().getGameTime() || reputation(player) <= -40;
    }

    private int reputation(ServerPlayer player) {
        return npc.homePos() == null ? 0 : CityProperty.reputation(player, npc);
    }

    void boycott(ServerPlayer player) {
        CompoundTag record = account(player);
        record.putLong("Until", npc.level().getGameTime() + 6000);
        record.putInt("Favor", -10);
        record.remove("Bonus");
        if (npc.getTradingPlayer() == player) player.closeContainer();
    }

    void befriend(ServerPlayer player) {
        CompoundTag record = account(player);
        record.putInt("Favor", Math.min(5, record.getInt("Favor") + 1));
    }

    void bonus(ServerPlayer player) {
        account(player).putLong("Bonus", npc.level().getGameTime() + 3600);
    }

    void price(ServerPlayer player) {
        if (Bank.isClerk(npc)) return;
        CompoundTag record = account(player);
        int favor = record.getInt("Favor");
        if (favor >= 0 && record.getLong("Bonus") > npc.level().getGameTime()) favor = 5;
        favor = Math.clamp(favor + Math.clamp(reputation(player) / 20, -4, 4), -10, 5);
        // 价格仅在打开窗口时结算，避免快捷交易中途改变输入数量
        for (var offer : stock()) {
            offer.resetSpecialPriceDiff();
            int count = offer.getBaseCostA().getCount();
            offer.setSpecialPriceDiff(-count * favor / 20);
        }
    }

    void restock(long day) {
        if (npc.tickCount % 20 != 0 || npc.getTradingPlayer() != null || offers.isEmpty() || Bank.isClerk(npc)) return;
        int time = (int)(day % 24000);
        if (time < 2000 || time >= 12000) return;
        long window = day / 24000 * 2 + (time >= 8000 ? 1 : 0);
        if (window <= lastWindow || offers.stream().noneMatch(o -> o.getUses() > 0)) return;
        // 聚落先到工位，巡旅与被阻挡的居民在各时段后半补货
        var station = npc.workstation();
        if (station != null && station.distSqr(npc.blockPosition()) > 9 && time < (time < 8000 ? 5000 : 10000)) {
            if (npc.getNavigation().isDone() && npc.homePos().distSqr(npc.blockPosition()) < 256)
                npc.getNavigation().moveTo(station.getX() + .5, station.getY(), station.getZ() + .5, 1);
            return;
        }
        lastWindow = window;
        offers.forEach(o -> o.resetUses());
        npc.triggerExpression();
        npc.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        NpcBubble.say(npc, Component.translatable("npc.miststar.common.restock"), null);
    }

    void save(CompoundTag tag) {
        tag.put("Relations", relations.copy());
        if (Bank.isClerk(npc)) return;
        tag.putLong("LastSupply", lastWindow);
        tag.putInt("Unlocked", unlocked);
        if (branch != 0) tag.putInt("TradeBranch", branch);
        if (!offers.isEmpty()) tag.put("Offers", MerchantOffers.CODEC.encodeStart(
                npc.registryAccess().createSerializationContext(NbtOps.INSTANCE), offers).getOrThrow());
    }

    void load(CompoundTag tag) {
        relations = tag.getCompound("Relations").copy();
        if (Bank.isClerk(npc)) {
            rebuildBank();
            return;
        }
        lastWindow = tag.contains("LastSupply") ? tag.getLong("LastSupply") : -1;
        unlocked = tag.getInt("Unlocked");
        branch = tag.getInt("TradeBranch");
        overrideOffers(!npc.role().cityGuard() && tag.contains("Offers")
                ? MerchantOffers.CODEC.parse(npc.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                        tag.get("Offers")).getOrThrow()
                : new MerchantOffers());
        offers.forEach(o -> o.resetSpecialPriceDiff());
    }
}
