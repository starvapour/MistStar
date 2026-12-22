package cn.miststar;

import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** 从伞蚁身上取下的丝伞只能在下落途中张开一次。 */
final class SilkCanopy extends Item {
    SilkCanopy() { super(new Properties()); }

    @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (player.onGround() || player.getDeltaMovement().y>=0 || player.isInWaterOrBubble()
                || player.isPassenger() || player.isFallFlying() || player.getAbilities().flying
                || player.hasEffect(MobEffects.SLOW_FALLING)) return InteractionResultHolder.pass(stack);
        if (!w.isClientSide) {
            if (!player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,40)))
                return InteractionResultHolder.fail(stack);
            player.resetFallDistance();
            stack.consume(1,player);
            player.getCooldowns().addCooldown(this,40);
            w.playSound(null,player.blockPosition(),SoundEvents.WOOL_PLACE,SoundSource.PLAYERS,.65f,1.37f);
            Wildlife.award(player,"catch_the_wind");
        }
        return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
    }
}
