package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

final class PrismaticTowel extends Item {
    private static final String LOCK="MiststarTowelLocked";
    static final int DURATION=Integer.MAX_VALUE;

    PrismaticTowel() { super(new Properties().stacksTo(1).rarity(Rarity.EPIC)); }

    @Override public net.minecraft.world.entity.EquipmentSlot getEquipmentSlot(ItemStack stack) {
        return net.minecraft.world.entity.EquipmentSlot.HEAD;
    }

    @Override public boolean canFitInsideContainerItems() { return false; }

    static boolean accepts(ItemStack item) {
        return !item.isEmpty() && item.getItem().canFitInsideContainerItems()
                && !(item.getItem() instanceof PrismaticTowel || item.getItem() instanceof RiftRing)
                && !item.has(DataComponents.CONTAINER) && !item.has(DataComponents.CONTAINER_LOOT)
                && !item.has(DataComponents.BUNDLE_CONTENTS) && !item.has(DataComponents.BLOCK_ENTITY_DATA);
    }

    static ItemStack content(ItemStack towel) {
        return towel.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).copyOne();
    }

    static boolean locked(ItemStack towel) {
        var data=towel.get(DataComponents.CUSTOM_DATA);
        return data!=null && data.copyTag().getBoolean(LOCK);
    }

    static void lock(ItemStack towel) {
        if (towel.getItem() instanceof PrismaticTowel && !content(towel).isEmpty() && !locked(towel))
            CustomData.update(DataComponents.CUSTOM_DATA,towel,tag->tag.putBoolean(LOCK,true));
    }

    static void setContent(ItemStack towel,ItemStack item) {
        if (!(towel.getItem() instanceof PrismaticTowel) || locked(towel)) return;
        if (item.isEmpty()) towel.remove(DataComponents.CONTAINER);
        else if (accepts(item))
            towel.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(item.copyWithCount(1))));
    }

    static Component navigation(ItemStack towel) {
        var key=Transit.MOONS.get(Transit.towelRoute(towel));
        return key==null?Component.translatable("towel.miststar.locked"):
                Rocket.text("route",Component.translatable("atlas.miststar.lunar_"+key.location().getPath()));
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("towel.miststar.lore").withStyle(ChatFormatting.GRAY,ChatFormatting.ITALIC));
        var item=content(stack);
        lines.add((item.isEmpty()?Component.translatable("towel.miststar.empty"):item.getHoverName().copy())
                .withStyle(ChatFormatting.AQUA));
        if (locked(stack)) lines.add(navigation(stack).copy().withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("towel.miststar.use").withStyle(ChatFormatting.GRAY));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var towel=player.getItemInHand(hand);
        if (!player.isAlive() || player.isSpectator() || player.containerMenu!=player.inventoryMenu)
            return InteractionResultHolder.fail(towel);
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer p && !Transit.active(p))
                p.openMenu(new SimpleMenuProvider((id,inv,owner)->new TowelMenu(id,inv,hand),
                        Component.translatable("menu.miststar.towel")));
            return InteractionResultHolder.sidedSuccess(towel,level.isClientSide);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(towel);
    }

    @Override public int getUseDuration(ItemStack item,LivingEntity user) { return DURATION; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    static boolean shouldCheck(int remaining) { return remaining==DURATION-99; }

    @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
        // 1.21.1 在递减剩余时间之前回调。一次按住只判一次，失败也不中断挥舞
        if (shouldCheck(remaining) && user instanceof ServerPlayer p && p.getItemInHand(p.getUsedItemHand())==stack)
            Transit.towel(p,stack);
    }
}
