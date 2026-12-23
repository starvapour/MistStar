package cn.miststar;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class WalletMenu extends AbstractContainerMenu {
    private final Inventory owner;
    private final InteractionHand hand;
    private final ItemStack wallet;
    private final int[] counts = new int[Wallet.TYPES];
    private boolean closed;

    WalletMenu(int id, Inventory inventory) { this(id, inventory, null); }

    WalletMenu(int id, Inventory inventory, InteractionHand hand) {
        super(Wallet.MENU.get(), id);
        owner = inventory;
        this.hand = hand;
        wallet = hand == null ? ItemStack.EMPTY : inventory.player.getItemInHand(hand);
        for (int i = 0; i < Wallet.TYPES; i++) {
            int index = i;
            addDataSlot(new DataSlot() {
                @Override public int get() { return balance(index); }
                @Override public void set(int value) { counts[index] = value; }
            });
        }
        for (int i = 0; i < 36; i++) {
            int y = i < 27 ? 91 + i / 9 * 18 : 149;
            addSlot(new Slot(inventory, (i + 9) % 36, 8 + i % 9 * 18, y) {
                @Override public boolean mayPickup(Player player) { return !(getItem().getItem() instanceof Wallet); }
            });
        }
    }

    int balance(int index) {
        return hand == null ? counts[index] : Wallet.count(wallet, Wallet.coin(index));
    }

    @Override public boolean stillValid(Player player) {
        return !closed && player == owner.player && player.isAlive() && !player.isSpectator()
                && (hand == null || wallet.getItem() instanceof Wallet && player.getItemInHand(hand) == wallet);
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player)) return;
        if (slot >= 0 && slot < slots.size() && !getSlot(slot).mayPickup(player)) return;
        if (type == ClickType.SWAP && (button == 40 || button >= 0 && button < 9)
                && owner.getItem(button).getItem() instanceof Wallet) return;
        super.clicked(slot, button, type, player);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (hand == null || !stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        var stack = slot.getItem();
        int amount = Wallet.deposit(wallet, stack.getItem(), stack.getCount());
        if (amount == 0) return ItemStack.EMPTY;
        var moved = slot.remove(amount);
        slot.setChanged();
        return moved;
    }

    // 币栏只同步余额，取出时按普通物品堆叠上限生成，防止拖拽或丢弃超量物品
    static int action(int index, boolean single, boolean quick) {
        return index + Wallet.TYPES * (quick ? 2 : single ? 1 : 0);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (hand == null || !stillValid(player) || button < 0 || button >= 3 * Wallet.TYPES) return false;
        int index = button % Wallet.TYPES;
        var coin = Wallet.coin(index);
        var cursor = getCarried();
        boolean single = button / Wallet.TYPES == 1;
        if (!cursor.isEmpty()) {
            if (!cursor.is(coin)) return false;
            int amount = Wallet.deposit(wallet, coin, single ? 1 : cursor.getCount());
            if (amount == 0) return false;
            cursor.shrink(amount);
            if (cursor.isEmpty()) setCarried(ItemStack.EMPTY);
        } else {
            int amount = Math.min(balance(index), single ? 1 : coin.getDefaultMaxStackSize());
            if (amount <= 0) return false;
            var coins = new ItemStack(coin, amount);
            if (button / Wallet.TYPES == 2) {
                if (!moveItemStackTo(coins, 0, slots.size(), false)) return false;
                amount -= coins.getCount();
            } else setCarried(coins);
            Wallet.withdraw(wallet, coin, amount);
        }
        owner.setChanged();
        return true;
    }

    @Override public void removed(Player player) {
        closed = true;
        super.removed(player);
    }
}
