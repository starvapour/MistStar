package cn.miststar;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

// 第 693 章的生物电池庆功菜。两头的焦脆鳗段供挥打，摆盘后仍是三人份。
final class EelClub extends FeastBlock.PlateItem {
    static EelClub create(Block block) { return new EelClub(block); }

    private EelClub(Block block) {
        super(block,new Properties().stacksTo(1).attributes(SwordItem.createAttributes(Tiers.WOOD,2,-2.8f)));
    }

    @Override public boolean hurtEnemy(ItemStack stack,LivingEntity target,LivingEntity attacker) {
        if (attacker instanceof ServerPlayer player && player.level() instanceof ServerLevel level
                && !player.getCooldowns().isOnCooldown(this) && target.isAlive()) {
            player.getCooldowns().addCooldown(this,100);
            Conditions.shock(target,player,20);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,target.getX(),target.getY(.55),target.getZ(),8,.2,.15,.2,.05);
            level.playSound(null,target.blockPosition(),SoundEvents.FISHING_BOBBER_SPLASH,SoundSource.PLAYERS,.55f,1.65f);
        }
        return true;
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        lines.add(Component.translatable("tooltip.miststar.eel_club").withColor(0xf1c063));
    }
}
