package cn.miststar;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;

class WalletTrade extends MerchantMenu {
    private final Inventory inventory;
    private final ItemStack[] reserved = {ItemStack.EMPTY, ItemStack.EMPTY};

    WalletTrade(int id, Inventory inventory, Merchant trader) {
        super(id, inventory, trader);
        this.inventory = inventory;
    }

    static void open(Merchant trader, ServerPlayer player, Component title, int tier) {
        var id = player.openMenu(new SimpleMenuProvider((container, inventory, guest) ->
                new WalletTrade(container, inventory, trader), title));
        if (id.isPresent() && !trader.getOffers().isEmpty())
            player.sendMerchantOffers(id.getAsInt(), trader.getOffers(), tier, trader.getVillagerXp(),
                    trader.showProgressBar(), trader.canRestock());
    }

    private int available(Item coin, boolean room) {
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); ++i) {
            var stack = inventory.getItem(i);
            if (!(stack.getItem() instanceof Wallet)) continue;
            int count = Wallet.count(stack, coin);
            total += room ? Wallet.CAPACITY - count : count;
        }
        return total;
    }

    private int transfer(Item coin, int amount, boolean deposit) {
        int remaining = amount;
        for (int i = 0; remaining > 0 && i < inventory.getContainerSize(); ++i) {
            var stack = inventory.getItem(i);
            if (!(stack.getItem() instanceof Wallet)) continue;
            remaining -= deposit ? Wallet.deposit(stack, coin, remaining) : Wallet.withdraw(stack, coin, remaining);
        }
        if (remaining != amount) inventory.setChanged();
        return amount - remaining;
    }

    // 原版先从背包填入散币。钱包只补足能成交的整批，两个输入格分别记下垫付数量
    private void fund(int index, ItemStack cost, int uses) {
        if (cost.isEmpty() || !Wallet.isCoin(cost.getItem())) return;
        var slot = getSlot(index);
        var loose = slot.getItem();
        if (!loose.isEmpty() && !ItemStack.isSameItemSameComponents(loose, cost)) return;
        int money = Math.min(slot.getMaxStackSize(cost), loose.getCount() + available(cost.getItem(), false));
        int need = Math.min(uses, money / cost.getCount()) * cost.getCount() - loose.getCount();
        if (need <= 0) return;
        int paid = transfer(cost.getItem(), need, false);
        reserved[index] = cost.copyWithCount(paid);
        slot.set(cost.copyWithCount(loose.getCount() + paid));
    }

    // 只把输入格中仍然存在的垫款退回，余额不足或钱包被移走时交给原版返还
    private void refund() {
        for (int i = 0; i < reserved.length; ++i) {
            var credit = reserved[i];
            reserved[i] = ItemStack.EMPTY;
            var slot = getSlot(i);
            var actual = slot.getItem();
            if (credit.isEmpty() || !ItemStack.isSameItemSameComponents(actual, credit)) continue;
            actual.shrink(transfer(actual.getItem(), Math.min(actual.getCount(), credit.getCount()), true));
            slot.set(actual);
        }
    }

    @Override public void tryMoveItems(int index) {
        if (index < 0 || index >= getOffers().size()) return;
        refund();
        super.tryMoveItems(index);
        var offer = getOffers().get(index);
        if (offer.isOutOfStock()) return;
        int uses = offer.getMaxUses() - offer.getUses();
        fund(PAYMENT1_SLOT, offer.getCostA(), uses);
        fund(PAYMENT2_SLOT, offer.getCostB(), uses);
        broadcastChanges();
    }

    @Override public void removed(Player player) {
        refund();
        super.removed(player);
    }

    private void collect(ItemStack result) {
        if (Wallet.isCoin(result.getItem())) result.shrink(transfer(result.getItem(), result.getCount(), true));
    }

    // 普通点击先让结果槽完成原版扣款，之后只存入这笔交易新取得的币
    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (index == RESULT_SLOT && type == ClickType.SWAP && (button >= 0 && button < 9 || button == 40)
                && inventory.getItem(button).isEmpty() && Wallet.isCoin(getSlot(index).getItem().getItem())) {
            super.clicked(index, button, type, player);
            collect(inventory.getItem(button));
            return;
        }
        if (index == RESULT_SLOT && type == ClickType.PICKUP && (button == 0 || button == 1)) {
            var result = getSlot(index).getItem();
            var carried = getCarried();
            int before = carried.getCount();
            if (!result.isEmpty() && Wallet.isCoin(result.getItem())
                    && (carried.isEmpty() || ItemStack.isSameItemSameComponents(result, carried))) {
                var coin = result.getItem();
                super.clicked(index, button, type, player);
                int amount = getCarried().getCount() - before;
                if (amount > 0 && getCarried().is(coin)) getCarried().shrink(transfer(coin, amount, true));
                return;
            }
        }
        super.clicked(index, button, type, player);
    }

    // 快捷取货需要预留完整一批的空间。原版在这里强转实体商人，远程会话没有实体
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index != RESULT_SLOT) return super.quickMoveStack(player, index);
        var slot = getSlot(index);
        if (!slot.hasItem() || !stillValid(player)) return ItemStack.EMPTY;
        var item = slot.getItem();
        int need = item.getCount();
        if (Wallet.isCoin(item.getItem())) need -= available(item.getItem(), true);
        for (int i = 3; i < slots.size() && need > 0; ++i) {
            var dest = getSlot(i);
            var stack = dest.getItem();
            if (stack.isEmpty() || ItemStack.isSameItemSameComponents(stack, item))
                need -= dest.getMaxStackSize(item) - stack.getCount();
        }
        if (need > 0) return ItemStack.EMPTY;
        var taken = slot.remove(item.getCount());
        var result = taken.copy();
        slot.onTake(player, taken);
        collect(taken);
        if (!taken.isEmpty() && !moveItemStackTo(taken, 3, slots.size(), true))
            inventory.placeItemBackInInventory(taken);
        return result;
    }
}
