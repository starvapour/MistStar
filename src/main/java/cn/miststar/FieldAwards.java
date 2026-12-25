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
    private static final Map<Mob,Set<UUID>> interrupted=new WeakHashMap<>();

    static void inscribed(ServerPlayer p) { Wildlife.award(p,"star_inscribed"); }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p)
            BossRewards.Pending.get(p.serverLevel()).deliver(p);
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
