package cn.miststar;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class MetalFile extends Item {
    MetalFile() {
        super(new Properties().durability(128));
    }

    @Override public boolean hasCraftingRemainingItem(ItemStack stack) { return true; }

    @Override public ItemStack getCraftingRemainingItem(ItemStack stack) {
        if (stack.getDamageValue() + 1 >= stack.getMaxDamage()) return ItemStack.EMPTY;
        ItemStack next = stack.copyWithCount(1);
        next.setDamageValue(stack.getDamageValue() + 1);
        return next;
    }
}
