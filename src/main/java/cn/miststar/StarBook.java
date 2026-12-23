package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

final class StarBook extends Item {
    static final String ID = "star_awareness";
    static final int DURATION = 100;
    private static final String OPENED = "miststar:book_opened";

    static void register() {
        Wildlife.item(ID, StarBook::new);
    }

    private StarBook() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar.star_awareness").withStyle(ChatFormatting.GRAY));
    }

    // 只同步翻开时刻。松开按键不会中断书页，旁观者也能从当前帧看到余下的动画
    static int elapsed(ItemStack stack, long now) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(OPENED)) return -1;
        long age = now - data.copyTag().getLong(OPENED);
        return age >= 0 && age < DURATION ? (int) age : -1;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        long now = level.getGameTime();
        if (!level.isClientSide && elapsed(stack, now) < 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putLong(OPENED, now));
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, .7f, 1.1f);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(this);
    }

    @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(holder instanceof ServerPlayer player)) return;
        if (!StarMail.fengyuSent(player)) {
            Wildlife.award(player, "omniscient");
            StarMail.sendFengyu(player);
        }
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(OPENED)) return;
        int age = elapsed(stack, level.getGameTime());
        if (age < 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(OPENED));
        } else if ((age == 9 || age == 14 || age == 19 || age == 94)
                && (selected || player.getOffhandItem() == stack)) {
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS,
                    .45f, age == 94 ? .75f : 1.2f + .02f * age);
        }
    }
}
