package cn.miststar;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;

final class StarEnchantments {
    static final List<String> IDS=List.of("land_bane","sea_bane","sky_bane","cosmos_bane",
            "wind_glide","night_ward","shell_breaker","warm_vein","arc_grounding","swift_volley","mercy",
            "heavy_lure","rare_lure");

    static ItemEnchantments recorded(ItemStack stack) {
        return stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS,stack.getEnchantments());
    }

    static int level(ItemStack stack,String id) {
        if (stack==null || stack.isEmpty()) return 0;
        // 交易书只供收录，手持书本不具有武器效果
        for (var entry:stack.getEnchantments().entrySet()) {
            var key=entry.getKey().unwrapKey().orElse(null);
            if (key!=null && key.location().getNamespace().equals("miststar") && key.location().getPath().equals(id))
                return entry.getIntValue();
        }
        return 0;
    }

    static int level(DamageSource source,String id) {
        // 弹道取发射时保存的武器，持续伤害不能继承攻击者手里的铭刻
        if (source.getDirectEntity() instanceof RangedGear.Shot shot) return level(shot.weapon(),id);
        if (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.getDirectEntity() instanceof Projectile)
            return level(source.getWeaponItem(),id);
        return 0;
    }

    static int armor(LivingEntity wearer,String id) {
        int best=0;
        for (var piece:wearer.getArmorSlots()) best=Math.max(best,level(piece,id));
        return best;
    }
}
