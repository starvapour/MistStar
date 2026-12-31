package cn.miststar;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

final class Radiation extends MobEffect {
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(net.minecraft.core.registries.Registries.MOB_EFFECT,"miststar");
    static final DeferredHolder<MobEffect, MobEffect> EFFECT=EFFECTS.register("radiation",Radiation::new);
    Radiation() { super(MobEffectCategory.NEUTRAL,0xeec968); }
    static void register(IEventBus bus) {
        EFFECTS.register(bus);
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Applicable e)->{
            if (e.getEffectInstance().getEffect().value()==EFFECT.get() && SiphonArmor.complete(e.getEntity()))
                e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        });
        NeoForge.EVENT_BUS.addListener((LivingEquipmentChangeEvent e)->{
            if (e.getTo().getItem() instanceof SiphonArmor && SiphonArmor.complete(e.getEntity()))
                e.getEntity().removeEffect(EFFECT);
        });
    }

    static void clear(ServerPlayer p) {
        var effect=EFFECT;
        var current=p.getEffect(effect);
        if (current!=null && current.isAmbient()) p.removeEffect(effect);
    }

    static void strike(LivingEntity target,LivingEntity attacker) {
        var effect=EFFECT;
        var previous=target.getEffect(effect);
        if (previous!=null && previous.isAmbient()) target.removeEffect(effect);
        target.addEffect(new MobEffectInstance(effect,100,0,false,true,true),attacker);
    }

    // 天气只提供环境标记，银羽在第二、第四秒结算，事故辐射从第三秒起每三秒结算
    @Override public boolean shouldApplyEffectTickThisTick(int duration,int amplifier) {
        return amplifier==1?duration%60==1:duration==60 || duration==20;
    }
    @Override public boolean applyEffectTick(LivingEntity target,int amplifier) {
        if (SiphonArmor.complete(target)) return false;
        var active=target.getEffect(EFFECT);
        if (!target.level().isClientSide && active!=null && !active.isAmbient()) {
            if (amplifier==1 && target instanceof ServerPlayer player) MoltenCore.irradiate(player,1,0);
            else target.hurt(MistDamage.FEATHER_RADIATION.source(target.level()),1);
        }
        return true;
    }
    static void update(ServerPlayer p) {
        var s=LocalWeather.at(p.serverLevel(),p.blockPosition());
        if (s.get(cn.miststar.weather.WeatherKind.RADIATION)==0 || p.isSpectator() || !p.isAlive()) clear(p);
        else LocalWeather.apply(p,s);
    }
}
