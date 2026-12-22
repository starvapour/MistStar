package cn.miststar;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class FieldAwards {
    private FieldAwards() {}
    private static final Set<String> KIT=Set.of("bellhart_pillow","thaw_caddy","remedy_case","sky_meter","wake_fins",
            "brachiation_grips","snow_skim","stone_mooring","needle_lanyard","tail_feeler");
    private static final Map<Mob,Set<UUID>> interrupted=new WeakHashMap<>();

    static void inscribed(ServerPlayer p) { Wildlife.award(p,"star_inscribed"); }

    static void collected(ServerPlayer p,String key) {
        if (KIT.contains(key)) kit(p);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            kit(p);
            BossRewards.Pending.get(p.serverLevel()).deliver(p);
        }
    }

    private static void kit(ServerPlayer p) {
        // 用终端已有的获得记录去重，消耗、遗失或存箱都不会抹掉进度
        var known=Survey.known(p);
        if (KIT.stream().filter(known::contains).limit(3).count()==3) Wildlife.award(p,"field_kit");
    }

    static void cloud(ServerPlayer p) {
        if (p.getY()<216 || p.isPassenger()) return;
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof FlightGear gear)) return;
        boolean flying=switch (gear.id) {
            case FlightGear.STAR -> p.getAbilities().flying && !p.isCreative() && !p.isSpectator();
            case FlightGear.PULSE -> FlightGear.powered(p);
            default -> p.isFallFlying();
        };
        if (flying) Wildlife.award(p,"cloud_rider");
    }

    static void interrupted(Mob mob,Entity attacker) {
        if (attacker instanceof ServerPlayer p)
            interrupted.computeIfAbsent(mob,k->new HashSet<>()).add(p.getUUID());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void kill(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(event.getSource().getEntity() instanceof ServerPlayer p)
                || !DayNightEcology.active(mob.level())) return;
        if (DayNightEcology.night(mob.level()) && MiststarAggro.NIGHT_HOSTILE.contains(DayNightEcology.id(mob))
                && MiststarAggro.wild(mob) && mob.getTarget() instanceof ServerPlayer) Wildlife.award(p,"night_vigil");
        if (ShellCombat.armored(mob) && (ShellCombat.vulnerable(mob)
                || StarEnchantments.level(event.getSource(),"shell_breaker")>0)) Wildlife.award(p,"shell_crack");
        // 中断与击杀可能分属两次攻击，按同一只猎手与同一名玩家核对
        var players=interrupted.remove(mob);
        if (players!=null && players.contains(p.getUUID())) Wildlife.award(p,"wing_breaker");
    }
}
