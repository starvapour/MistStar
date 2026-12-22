package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;

enum MistDamage {
    DRAKE_HEAT, REAPER_BLEED, NEEDLEWOOD_SPINES, GLIMMER_BARBS, STORM_CORE, WISP_CHILL, FEATHER_RADIATION, ABYSSAL_VENOM;

    final ResourceKey<DamageType> key=ResourceKey.create(Registries.DAMAGE_TYPE,Cocoon.id(name().toLowerCase(java.util.Locale.ROOT)));

    DamageSource source(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key));
    }
}
