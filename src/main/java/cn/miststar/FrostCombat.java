package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class FrostCombat {
    private FrostCombat() {}

    private static final net.minecraft.resources.ResourceLocation CADDY=Cocoon.id("thaw_caddy");

    private static boolean carriesHeat(Player p) {
        if (StarEnchantments.armor(p,"warm_vein")>=2) return true;
        return p.isHolding(stack->stack.getItemHolder().is(CADDY)) || p.isOnFire() || p.isHolding(Items.TORCH) || p.isHolding(Items.LANTERN)
                || p.isHolding(Items.MAGMA_BLOCK) || p.isHolding(Items.LAVA_BUCKET);
    }

    static boolean warm(Player p) {
        return carriesHeat(p) || p.level() instanceof ServerLevel w && WeatherKind.WARMTH.strength()>0
                && LocalWeather.warm(w,p.blockPosition());
    }

    static boolean reveal(Mob mob) {
        if (!(mob instanceof FrostShade shade) || !(shade.level() instanceof ServerLevel w)
                || !DayNightEcology.active(w)) return false;
        boolean fresh=shade.tickCount>=shade.thawUntil;
        shade.thawUntil=shade.tickCount+80;
        shade.removeEffect(MobEffects.INVISIBILITY);
        if (fresh || !shade.hasEffect(MobEffects.GLOWING) || shade.tickCount%20==0)
            shade.addEffect(new MobEffectInstance(MobEffects.GLOWING,80,0,false,false));
        if (fresh) {
            shade.playSound(SoundEvents.FIRE_EXTINGUISH,.9f,1.4f);
            w.sendParticles(ParticleTypes.FLAME,shade.getX(),shade.getY(.3),shade.getZ(),10,.4,.2,.4,.032);
            w.sendParticles(ParticleTypes.CLOUD,shade.getX(),shade.getY(.6),shade.getZ(),16,.4,.3,.4,.055);
        }
        return true;
    }

    private static boolean fiery(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE)) return true;
        if (source.getDirectEntity() instanceof Player p) {
            var aspect=p.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FIRE_ASPECT);
            return EnchantmentHelper.getItemEnchantmentLevel(aspect,p.getMainHandItem())>0;
        }
        return source.getDirectEntity()!=null && source.getDirectEntity().isOnFire();
    }

    static float hit(Mob mob,DamageSource source,float amount) {
        if (!(mob instanceof FrostShade shade)) return amount;
        if (shade.isOnFire() || fiery(source) || source.getEntity() instanceof Player p
                && shade.distanceToSqr(p)<=36 && warm(p)) reveal(shade);
        return shade.tickCount<shade.thawUntil?amount*1.4f:amount;
    }

    static void tick(Mob mob) {
        if (!(mob instanceof FrostShade shade) || shade.mode()!=FrostShade.REST || !MiststarAggro.wild(shade)
                || !(shade.getTarget() instanceof Player p) || !MiststarAggro.eligible(shade,p)
                || shade.hasEffect(Conditions.shock())) return;
        var w=(ServerLevel)shade.level();
        double range=shade.distanceToSqr(p);
        // 手持热源即时响应，树根只在猎物换格或定期复查时搜索
        boolean check=!p.blockPosition().equals(shade.lastQuarryPos) || shade.tickCount%20==0;
        shade.lastQuarryPos=p.blockPosition();
        if (shade.isOnFire() || carriesHeat(p) || check && warm(p)) reveal(shade);
        if (shade.tickCount<shade.ambushUntil) return;
        shade.getLookControl().setLookAt(p,45,45);
        var floor=w.getBlockState(shade.getOnPos());
        if (shade.tickCount>=shade.thawUntil && (DayNightEcology.night(w) || floor.is(BlockTags.ICE)
                || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.SNOW) || floor.is(Blocks.POWDER_SNOW)
                || w.getBlockState(shade.blockPosition()).is(Blocks.SNOW))) {
            if (!shade.hasEffect(MobEffects.INVISIBILITY) || shade.tickCount%5==0)
                shade.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,8,0,false,false));
            if (shade.tickCount%3==0)
                w.sendParticles(ParticleTypes.SNOWFLAKE,shade.getX(),shade.getY(.45),shade.getZ(),4,.35,.23,.35,.015);
        }
        // 保留原有摄食和受击逃离状态，只在有视线的近身窗口扑杀
        if (shade.tickCount%10==0) shade.getNavigation().moveTo(p,range<16?1.45:1.05);
        if (range>4 && range<=12 && shade.onGround() && shade.hasLineOfSight(p) && shade.tickCount%10==0) {
            var forward=p.position().subtract(shade.position()).multiply(1,0,1).normalize();
            shade.setDeltaMovement(forward.scale(.48).add(0,.18,0));
            shade.playSound(SoundEvents.GLASS_PLACE,.55f,1.25f);
        }
        if (!shade.getBoundingBox().inflate(.75).intersects(p.getBoundingBox()) || !shade.hasLineOfSight(p)) return;
        shade.getNavigation().stop();
        shade.removeEffect(MobEffects.INVISIBILITY);
        shade.ambushUntil=shade.tickCount+28;
        shade.playSound(SoundEvents.GLASS_BREAK,.75f,.65f);
        p.hurt(shade.damageSources().mobAttack(shade),CombatTiers.damage(shade));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void chill(LivingDamageEvent.Post event) {
        var victim=event.getEntity();
        if (!(event.getSource().getDirectEntity() instanceof Mob mob)
                || !(mob instanceof FrostShade || mob instanceof Whiplash || mob instanceof IceBurrower)
                || !(mob.level() instanceof ServerLevel w) || !DayNightEcology.active(w)
                || event.getNewDamage()<=0 || victim instanceof Player p && warm(p)) return;
        Conditions.chill(victim,mob,mob instanceof FrostShade?80:45);
        w.sendParticles(ParticleTypes.SNOWFLAKE,victim.getX(),victim.getY(.5),victim.getZ(),15,.28,.35,.28,.05);
        w.playSound(null,victim.blockPosition(),SoundEvents.PLAYER_HURT_FREEZE,victim.getSoundSource(),.65f,1.2f);
    }
}
