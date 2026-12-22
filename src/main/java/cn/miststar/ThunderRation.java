package cn.miststar;

import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** 昕羽人的木片食品。普通玩家只拆外袋，接触式使用才耗电。 */
final class ThunderRation extends Item {
    static final String BRANCH="thunderwood_tree_branch";
    static final String SEALED="thunderwood_wrapped_ration", OPEN=SEALED+"_open", BATON="thunderwood_whiteclam_wood_treat";
    ThunderRation() {super(new Properties());}
    static void register() {
        Wildlife.item(SEALED,ThunderRation::new);
        Wildlife.item(BRANCH,()->new Item(new Properties().stacksTo(16)));
        Wildlife.item(OPEN,()->new Item(new Properties()));
        Wildlife.item(BATON,()->new Item(new Properties().durability(4)));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
        ItemStack held=p.getItemInHand(hand);
        if (p.isSpectator()) return InteractionResultHolder.fail(held);
        if (!w.isClientSide) {
            held=ItemUtils.createFilledResult(held,p,new ItemStack(Wildlife.get(OPEN)));
            if (!w.dimension().equals(Transit.MOONS.get("to_ice")))
                w.playSound(null,p.blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.7f,1.25f);
            p.getCooldowns().addCooldown(this,5);
        }
        return InteractionResultHolder.sidedSuccess(held,w.isClientSide);
    }
    static boolean charge(ItemStack s) { return s.is(Wildlife.get(OPEN)) || s.is(Wildlife.get(BATON)) || s.is(Wildlife.get(BRANCH)); }
    static void useCharge(ItemStack s,Player player,InteractionHand hand) {
        if (s.is(Wildlife.get(BATON))) {
            if (!player.hasInfiniteMaterials())
                s.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
        } else s.consume(1,player);
    }
}
