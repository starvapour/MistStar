package cn.miststar.mixin;

import cn.miststar.TridentChanneling;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentTarget;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Enchantment.class)
abstract class ChannelingScope {
    @WrapMethod(method="doPostAttack(Lnet/minecraft/server/level/ServerLevel;ILnet/minecraft/world/item/enchantment/EnchantedItemInUse;Lnet/minecraft/world/item/enchantment/EnchantmentTarget;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;)V",remap=false)
    private void miststar$channelEntity(ServerLevel level,int rank,EnchantedItemInUse item,EnchantmentTarget side,
                                        Entity victim,DamageSource damage,Operation<Void> original) {
        try (var scope=side==EnchantmentTarget.ATTACKER ? TridentChanneling.begin((Enchantment)(Object)this,
                level,damage.getDirectEntity(),victim,victim.position()) : null) {
            original.call(level,rank,item,side,victim,damage);
        }
    }

    @WrapMethod(method="onHitBlock",remap=false)
    private void miststar$channelRod(ServerLevel level,int rank,EnchantedItemInUse item,Entity projectile,
                                     Vec3 hit,BlockState state,Operation<Void> original) {
        try (var scope=state.is(Blocks.LIGHTNING_ROD) ? TridentChanneling.begin((Enchantment)(Object)this,
                level,projectile,projectile,hit) : null) {
            original.call(level,rank,item,projectile,hit,state);
        }
    }
}
