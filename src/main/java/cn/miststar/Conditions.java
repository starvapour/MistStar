package cn.miststar;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

final class Conditions extends MobEffect {
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(net.minecraft.core.registries.Registries.MOB_EFFECT,"miststar");
    static final DeferredHolder<MobEffect, MobEffect> FROST=EFFECTS.register("frostbite",()->new Conditions("frostbite",0x87dcff,.3,0));
    static final DeferredHolder<MobEffect, MobEffect> SHOCK=EFFECTS.register("electric_shock",()->new Conditions("electric_shock",0xffd763,.45,.35));
    static final DeferredHolder<MobEffect, MobEffect> OUTCAST=EFFECTS.register("rainforest_outcast",Outcast::new);
    static Holder<MobEffect> outcast() { return OUTCAST; }
    private static final class Outcast extends MobEffect {
        Outcast() { super(MobEffectCategory.HARMFUL,0xc84742); }
    }
    static final DeferredHolder<MobEffect, MobEffect> TRANCE=EFFECTS.register("plume_trance",()->new Conditions("plume_trance",0x85bbf2,.15,.2));
    static Holder<MobEffect> trance() { return TRANCE; }
    static final DeferredHolder<MobEffect, MobEffect> VENOM=EFFECTS.register("abyssal_venom",AbyssalVenom::new);
    static final List<String> IDS=List.of("frostbite","electric_shock","radiation","blood_scent","hooked_roots","rainforest_outcast","plume_trance","abyssal_venom",
            "gale_poise","carapace_ward","night_keen","polar_insulation","lunar_vacuum","hypoxia","lunar_heat","amphibious");
    static final DeferredHolder<MobEffect,MobEffect> AMPHIBIOUS=EFFECTS.register("amphibious",()->
            new MobEffect(MobEffectCategory.BENEFICIAL,0x45cdbb) {}
                .addAttributeModifier(Attributes.MOVEMENT_SPEED,Cocoon.id("trail"),.12,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                .addAttributeModifier(Attributes.WATER_MOVEMENT_EFFICIENCY,Cocoon.id("fin"),.45,AttributeModifier.Operation.ADD_VALUE)
                .addAttributeModifier(Attributes.SAFE_FALL_DISTANCE,Cocoon.id("glide"),4,AttributeModifier.Operation.ADD_VALUE));
    static final DeferredHolder<MobEffect,MobEffect> VACUUM=EFFECTS.register("lunar_vacuum",()->new Conditions("lunar_vacuum",0x8693cc,.16,0));
    static final DeferredHolder<MobEffect,MobEffect> HYPOXIA=EFFECTS.register("hypoxia",()->new Conditions("hypoxia",0x81bfd7,.12,.22));
    static final DeferredHolder<MobEffect,MobEffect> HEAT=EFFECTS.register("lunar_heat",()->new Conditions("lunar_heat",0xff773e,.18,0));
    private static final DeferredHolder<MobEffect, MobEffect> GALE=benefit("gale_poise",0x69e4e1);
    private static final DeferredHolder<MobEffect, MobEffect> WARD=benefit("carapace_ward",0xe1ab66);
    private static final DeferredHolder<MobEffect, MobEffect> KEEN=benefit("night_keen",0xb4a2ff);
    private static final DeferredHolder<MobEffect, MobEffect> POLAR=benefit("polar_insulation",0x76eaff);

    private static DeferredHolder<MobEffect, MobEffect> benefit(String id,int color) {
        return EFFECTS.register(id,()->new MobEffect(MobEffectCategory.BENEFICIAL,color) {});
    }
    static Holder<MobEffect> gale() { return GALE; }
    static Holder<MobEffect> ward() { return WARD; }
    static Holder<MobEffect> keen() { return KEEN; }
    static Holder<MobEffect> polar() { return POLAR; }

    private Conditions(String name,int color,double slow,double attack) {
        super(MobEffectCategory.HARMFUL,color);
        var id=ResourceLocation.fromNamespaceAndPath("miststar",name);
        addAttributeModifier(Attributes.MOVEMENT_SPEED,id,-slow,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (attack>0) addAttributeModifier(Attributes.ATTACK_SPEED,id,-attack,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
    static void register(IEventBus bus) { EFFECTS.register(bus); }
    static Holder<MobEffect> frost() { return FROST; }
    static Holder<MobEffect> shock() { return SHOCK; }
    static Holder<MobEffect> venom() { return VENOM; }

    private static final class AbyssalVenom extends MobEffect {
        AbyssalVenom() { super(MobEffectCategory.HARMFUL,0x9f57d0); }

        @Override public boolean shouldApplyEffectTickThisTick(int duration,int amplifier) {
            // 在每秒末结算，首跳避开刺入直伤的无敌帧
            return duration%20==1;
        }
        @Override public boolean applyEffectTick(LivingEntity target,int amplifier) {
            if (!target.level().isClientSide && target.isAlive())
                target.hurt(MistDamage.ABYSSAL_VENOM.source(target.level()),3);
            return true;
        }
    }

    static void shock(LivingEntity target,LivingEntity source,int ticks) {
        if (target instanceof AuroraFish || !target.isAlive() || target.level().isClientSide) return;
        int arc=StarEnchantments.armor(target,"arc_grounding");
        if (arc<2 && !ElectricCombat.insulated(target))
            target.addEffect(new MobEffectInstance(shock(),arc==1?Math.round(ticks*.55f):ticks),source);
        if (arc>0) target.addEffect(new MobEffectInstance(polar(),60,0,false,false,true),source);
    }

    static void chill(LivingEntity target,LivingEntity source,int ticks) {
        int warmth=StarEnchantments.armor(target,"warm_vein");
        if (warmth<2) target.addEffect(new MobEffectInstance(frost(),warmth==1?(ticks+1)/2:ticks),source);
    }
}
