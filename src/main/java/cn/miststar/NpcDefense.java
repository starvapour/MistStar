package cn.miststar;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import org.joml.Vector3f;
import static cn.miststar.NpcRole.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import static cn.miststar.weather.WeatherKind.*;

final class NpcDefense extends Goal {
    private final LanxingNpc npc;
    final NpcFlight flight;
    private Player threat;
    private BlockPos post, shelter;
    private Vec3 origin;
    private boolean protecting, escaping, approaching;
    private NpcShot shot;
    private int deadline, nextMove, nextHit, nextWarning, evadeAt, nextCall;
    private int recoilUntil;
    private Vec3 recoil = Vec3.ZERO;

    NpcDefense(LanxingNpc npc) {
        this.npc = npc;
        flight = new NpcFlight(npc);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private void say(String action) {
        String id = action.equals("protect_young") ? "common" : npc.landmark() == Landmark.LODGE ? "hunter" : npc.role().id;
        if (action.equals("low_charge") && npc.role() == XINYU_RESIDENT) id = XINYU_FIELD.id;
        if (Bank.isClerk(npc) && (action.equals("counter") || action.equals("low_charge"))) id = "city." + npc.cityJob();
        NpcBubble.say(npc, Component.translatable("npc.miststar." + id + "." + action), null);
    }

    boolean hurt(DamageSource source) {
        if (!(source.getEntity() instanceof Player player) || player.isCreative() || player.isSpectator()
                || source.is(net.minecraft.world.damagesource.DamageTypes.THORNS)) return false;
        var role = npc.role();
        if (SeaAngler.is(npc)) {
            SeaAngler.attacked(npc, player);
            return true;
        }
        if (npc.distanceToSqr(player) >= 576) return false;
        engage(player, npc.position(), false);
        if (npc.tickCount < nextCall && !role.young() && role != QIYUE_FORAGER) return true;
        nextCall = npc.tickCount + 40;
        if (role == QIYUE_PRIEST) {
            npc.playSound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 3, 2);
            evadeAt = npc.tickCount + 40;
            camouflage();
        }
        // 援军按事发地点收拢，不再接力传播警报
        int radius = role.young() ? 32 : role == QIYUE_PRIEST ? 48 : npc.aquatic() ? 24 : role == QIYUE_FORAGER ? 16 : 0;
        int range = npc.cityResident() ? Math.max(32, radius) : radius;
        if (range > 0) {
            for (var ally : npc.level().getEntitiesOfClass(LanxingNpc.class, npc.getBoundingBox().inflate(range))) {
                if (ally == npc || !ally.isAlive() || ally.role().young()) continue;
                double distance = npc.distanceToSqr(ally);
                // 城内居民遇袭可向当值守卫求援，其他居民仍按各自的呼援范围响应
                boolean patrol = npc.cityResident() && ally.cityResident() && ally.role().cityGuard()
                        && npc.aquatic() == ally.aquatic() && distance <= 1024;
                if (!patrol && (radius == 0 || distance > radius * radius)) continue;
                boolean respond = switch (role) {
                    case QIYUE_PRIEST -> ally.role().race.equals(role.race) || ally.role() == XIHAI_ATTENDANT;
                    case QIYUE_FORAGER -> ally.role() == QIYUE_SCOUT;
                    default -> npc.aquatic() ? ally.aquatic() && ally.isInWater() : role.race.equals(ally.role().race);
                };
                if (patrol || respond) ally.defense.engage(player, npc.position(), role.young());
            }
        }
        return true;
    }

    void engage(Player player, Vec3 site, boolean protect) {
        if (player.distanceToSqr(site) >= 576) return;
        boolean fresh = threat != player;
        if (fresh) {
            disengage();
            post = npc.homePos() == null ? npc.blockPosition() : npc.homePos();
            threat = player;
        }
        if (protect && !protecting) {
            escaping = false;
            nextHit = npc.tickCount + Math.max(0, nextHit - npc.tickCount) * 7 / 10;
        }
        protecting |= protect;
        origin = site;
        approaching = npc.distanceToSqr(player) >= 576;
        deadline = npc.tickCount + (npc.role().young() ? 100 : 260);
        if (SeaAngler.is(npc)) {
            SeaAngler.reelIn(npc, 260);
            if (fresh) NpcBubble.say(npc, Component.translatable("npc.miststar.city." + npc.cityJob() + ".counter"), null);
        } else if (protecting) say("protect_young");
        else if (fresh && !flight.empty()) say("counter");
    }

    private void camouflage() {
        npc.triggerExpression();
        npc.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false));
        escaping = true;
        nextMove = 0;
        dodge();
    }

    // 错开居民采样时间，已进屋时仍按屋外强度判断风暴是否过去
    void tick(ServerLevel level) {
        if (threat != null && finished()) disengage();
        if (npc.tickCount < recoilUntil) {
            npc.getNavigation().stop();
            npc.setDeltaMovement(recoil.x, npc.getDeltaMovement().y, recoil.z);
            return;
        }
        if (SeaAngler.is(npc)) {
            if (npc.isInWater() && !npc.isPassenger()) SeaAngler.rescue(npc, level);
            else if (threat != null) {
                npc.getLookControl().setLookAt(threat, 30, 30);
                if (npc.tickCount >= nextHit && npc.distanceToSqr(threat) < 256 && npc.hasLineOfSight(threat)) {
                    SeaAngler.hook(npc, level, threat);
                    nextHit = npc.tickCount + 40;
                }
            }
            return;
        }
        flight.tick(threat);
        if (threat != null) {
            if (shot != null && shot.tick()) shot = null;
            if (threat.isAlive()) defend();
            else disengage();
        }
        if (threat != null || (npc.tickCount + npc.getId()) % 40 != 0) return;
        if (npc.routine != null && !npc.routine.nearby) return;
        BlockPos pos = npc.blockPosition();
        var weather = LocalWeather.ambient(level, pos);
        if (weather.get(RADIATION) > 0) {
            if (Clearspace.sheltered(level, pos)) shelter = pos;
            else if (LocalWeather.at(level, pos).get(RADIATION) > 0) {
                if (npc.tickCount >= nextWarning && NpcBubble.say(npc, Component.translatable("npc.miststar.common.radiation"), null))
                    nextWarning = npc.tickCount + 400;
                shelter = tree(level, pos);
            } else shelter = null;
            return;
        }
        boolean thunder = Math.max(weather.get(VORTEX), Math.max(weather.get(THUNDERHEAD), weather.get(OCEAN_STORM))) > .58F;
        boolean snow = weather.get(BLIZZARD) > 0 && npc.role() != NpcRole.QIYUE_SENTINEL;
        shelter = !npc.aquatic() && (snow || thunder) ? roof(level, pos) : null;
    }

    private BlockPos roof(ServerLevel level, BlockPos pos) {
        BlockPos base = npc.homePos() == null ? pos : npc.homePos();
        if (!level.hasChunkAt(base)) base = pos;
        for (BlockPos p : BlockPos.withinManhattan(base, 6, 1, 6))
            if (level.hasChunkAt(p) && !LocalWeather.outdoors(level, p) && fits(level, p)) return p.immutable();
        return npc.homePos() == null ? null : base;
    }

    private BlockPos tree(ServerLevel level, BlockPos pos) {
        var trunk = Shore.block(Clearspace.LOG);
        long sections = AiSearch.sections(level, pos, 14, 3, state -> state.is(trunk));
        if (sections == 0) return null;
        // 检查树旁的实际屏蔽效果，孤立原木不提供防护
        for (BlockPos p : BlockPos.withinManhattan(pos, 14, 3, 14)) {
            if (!AiSearch.contains(sections, p) || !level.hasChunkAt(p) || !level.getBlockState(p).is(trunk)) continue;
            for (BlockPos near : BlockPos.withinManhattan(p, 2, 1, 2))
                if (level.hasChunkAt(near) && fits(level, near) && Clearspace.sheltered(level, near)) return near.immutable();
        }
        return null;
    }

    private boolean fits(ServerLevel level, BlockPos p) {
        if (npc.aquatic() ? !level.isWaterAt(p)
                : !level.getBlockState(p.below()).entityCanStandOn(level, p.below(), npc) || !level.getFluidState(p).isEmpty()) return false;
        var step = Vec3.atBottomCenterOf(p).subtract(npc.position());
        return !hazard(level.getBlockState(p.below())) && safe(step)
                && level.noCollision(npc, npc.getBoundingBox().move(step));
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public boolean canUse() {
        return threat != null || npc.getTradingPlayer() == null && (post != null || shelter != null);
    }
    @Override public void stop() { npc.getNavigation().stop(); }

    @Override public void tick() {
        if (threat != null) return;
        BlockPos destination = shelter != null ? shelter : post;
        if (destination == null) return;
        if (destination.equals(npc.blockPosition())) {
            npc.getNavigation().stop();
            if (destination == post) post = null;
        } else if (npc.tickCount >= nextMove) {
            nextMove = npc.tickCount + 20;
            if (!npc.getNavigation().moveTo(destination.getX() + .5, destination.getY(), destination.getZ() + .5, 1.2))
                post = null;
        }
    }

    private void disengage() {
        npc.getNavigation().stop();
        if (npc.role().cityGuard()) npc.aimGun(0);
        if (SeaAngler.is(npc)) {
            post = null;
            npc.getEntityData().set(LanxingNpc.REELED_UNTIL, 0L);
        }
        threat = null;
        shot = null;
        protecting = escaping = approaching = false;
        nextMove = evadeAt = 0;
    }

    private boolean finished() {
        if (!threat.isAlive() || threat.isRemoved() || threat.level() != npc.level() || threat.isCreative()
                || threat.isSpectator() || threat.distanceToSqr(origin) >= 576) return true;
        if (npc.distanceToSqr(threat) < 576) approaching = false;
        if (!approaching && npc.distanceToSqr(threat) >= 576) return true;
        if (!protecting && npc.role() == XIHAI_ATTENDANT) return threat.distanceToSqr(origin) > 256;
        if (!protecting && npc.role() == QIYUE_SENTINEL && threat.distanceToSqr(origin) > 324) return true;
        return npc.tickCount >= deadline;
    }

    private void defend() {
        var role = npc.role();
        double d = npc.distanceTo(threat);
        if (role.cityGuard()) npc.getLookControl().setLookAt(threat.getX(), threat.getY(.5), threat.getZ(), 30, 30);
        else npc.getLookControl().setLookAt(threat, 30, 30);
        if (role.young() || role == QIYUE_PRIEST || escaping && (!protecting || npc.tickCount < nextHit)) {
            if (evadeAt > 0 && npc.tickCount >= evadeAt) {
                if (!protecting) say("evade");
                evadeAt = 0;
            }
            if (role == QIYUE_PRIEST && npc.horizontalCollision && d < 1.6 && npc.tickCount >= nextHit && npc.hasLineOfSight(threat)) {
                repel(.65);
                nextHit = npc.tickCount + 30;
            }
            retreat();
            return;
        }
        boolean electric = role.race.equals("xinyu");
        boolean close = d < 3;
        double reach = switch (role) {
            case XIHAI_WANDERER, XIHAI_MECHANIC, XIHAI_CONVOY -> 4.5;
            case XIHAI_ATTENDANT, XIHAI_PATROL -> 14;
            case HENGGUANG_GUIDE, HENGGUANG_TRAVELER -> 6;
            case QIYUE_SENTINEL -> d < 5 ? 3 : 16;
            default -> 16;
        };
        if (d > reach || !npc.hasLineOfSight(threat)) {
            if (role.cityGuard() && npc.aimTicks() > 0) npc.aimGun(0);
            if (!electric && npc.tickCount >= nextMove) {
                nextMove = npc.tickCount + 10;
                npc.getNavigation().moveTo(threat, 1.25);
            }
            return;
        }
        if (role == QIYUE_SCOUT && d < 7) retreat();
        else npc.getNavigation().stop();
        boolean dry = npc.aquatic() && !npc.isInWater();
        if (role == XIHAI_PATROL && (dry || close) && npc.aimTicks() > 0) npc.aimGun(0);
        if (npc.tickCount < nextHit || dry) return;
        if ((role == QIYUE_GUARD || role == XIHAI_PATROL && !close) && !aim()) return;
        float scale = protecting ? 1.35F : 1;
        int delay = switch (role) {
            case QIYUE_GUARD -> 40;
            case XIHAI_ATTENDANT, XIHAI_PATROL -> close ? 30 : 50;
            default -> 30;
        };
        nextHit = npc.tickCount + (protecting ? delay * 7 / 10 : delay);
        npc.swing(InteractionHand.MAIN_HAND);
        switch (role) {
            case XIHAI_WANDERER, XIHAI_MECHANIC, XIHAI_CONVOY -> {
                var level = (ServerLevel)npc.level();
                for (var particle : new net.minecraft.core.particles.SimpleParticleType[]{ParticleTypes.BUBBLE, ParticleTypes.SPLASH})
                    level.sendParticles(particle, threat.getX(), threat.getY(.5), threat.getZ(), 32, .65, .45, .65, .15);
                strike(6 * scale, 1.9);
                slow(60, 1);
            }
            case XIHAI_ATTENDANT, XIHAI_PATROL -> {
                if (close) {
                    if (!protecting) say("counter_melee");
                    repel(2);
                } else shot = new NpcShot(npc, threat, scale);
            }
            case QIYUE_SENTINEL -> {
                if (d >= 5) {
                    if (!protecting) say("counter_throw");
                    shot = new NpcShot(npc, threat, scale);
                } else {
                    strike(8 * scale, 1.3);
                    threat.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1), npc);
                }
            }
            case QIYUE_GUARD, QIYUE_SCOUT, QIYUE_FORAGER -> {
                shot = new NpcShot(npc, threat, scale);
                if (role == QIYUE_FORAGER) camouflage();
            }
            case HENGGUANG_GUIDE, HENGGUANG_TRAVELER, HENGGUANG_PHYSICIAN -> {
                if (role == HENGGUANG_PHYSICIAN && !close) shot = new NpcShot(npc, threat, scale);
                else {
                    trace(false);
                    strike(5 * scale, 1.65);
                    slow(60, 3);
                }
            }
            case XINYU_RESIDENT, XINYU_VOYAGER, XINYU_FIELD, XINYU_HOST -> {
                if (flight.discharge()) {
                    trace(true);
                    strike(5, .85);
                    slow(20, 1);
                    if (flight.empty()) say("low_charge");
                }
                if (flight.empty()) disengage();
            }
        }
    }

    private boolean aim() {
        // 抬起武器与发射前各核对一次射界，最后四刻保留后坐动作
        int remaining = npc.aimTicks();
        if (remaining > 4) return false;
        if (!NpcShot.clearLane(npc, threat)) {
            if (remaining > 0) npc.aimGun(0);
            nextHit = npc.tickCount + 5;
            return false;
        }
        if (remaining > 0) return true;
        npc.aimGun(16);
        npc.playSound(SoundEvents.CROSSBOW_LOADING_END.value(), .65F, 1.4F);
        return false;
    }

    private void slow(int duration, int strength) {
        threat.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, strength), npc);
    }

    private void strike(float damage, double force) {
        threat.hurt(npc.damageSources().mobAttack(npc), damage);
        repel(force);
    }

    private void repel(double force) {
        threat.knockback(force, npc.getX() - threat.getX(), npc.getZ() - threat.getZ());
        threat.hurtMarked = true;
    }

    private static final DustParticleOptions WHITE = new DustParticleOptions(new Vector3f(1, 1, 1), .55F);
    private static final DustParticleOptions BLUE = new DustParticleOptions(new Vector3f(.16F, .58F, 1), .85F);
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, .76F, .15F), .7F);

    private void trace(boolean arc) {
        var level = (ServerLevel)npc.level();
        Vec3 start = npc.getEyePosition(), end = threat.getBoundingBox().getCenter();
        Vec3 side = end.subtract(start).cross(new Vec3(0, 1, 0)).normalize();
        // 活发分束弯曲收拢，电弧沿放电路径交错跳动
        for (int strand = 0; strand < (arc ? 1 : 8); strand++) {
            double angle = strand * Math.PI / 4;
            int count = arc ? 28 : 9;
            for (int i = 1; i <= count; i++) {
                double t = (double)i / count;
                double spread = .45 * Math.sin(Math.PI * t);
                double x = arc ? npc.getRandom().nextGaussian() * .09 : spread * Math.cos(angle);
                double y = arc ? npc.getRandom().nextGaussian() * .09 : spread * Math.sin(angle);
                Vec3 p = start.lerp(end, t).add(side.scale(x)).add(0, y, 0);
                level.sendParticles(!arc ? WHITE : i % 3 == 0 ? GOLD : BLUE, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
        }
        if (arc) level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, 12, .3, .4, .3, .08);
    }

    private void retreat() {
        if (npc.tickCount < nextMove) return;
        nextMove = npc.tickCount + 10;
        var adult = npc.role().young() ? npc.companion() : null;
        if (adult != null) {
            Vec3 behind = adult.position().add(adult.position().subtract(threat.position()).multiply(1, 0, 1).normalize().scale(1.5));
            if (npc.getNavigation().moveTo(behind.x, behind.y, behind.z, 1.45)) return;
        }
        if (npc.role() == QIYUE_SCOUT && npc.onGround()) dodge();
        Vec3 away = DefaultRandomPos.getPosAway(npc, 9, 3, threat.position());
        if (away != null && away.distanceToSqr(threat.position()) > npc.distanceToSqr(threat))
            npc.getNavigation().moveTo(away.x, away.y, away.z, 1.65);
    }

    private void dodge() {
        Vec3 away = npc.position().subtract(threat.position()).multiply(1, 0, 1).normalize();
        double side = npc.getRandom().nextBoolean() ? .3 : -.3;
        steer(away.scale(.42).add(-away.z * side, npc.onGround() ? .32 : 0, away.x * side));
    }

    static boolean thorns(BlockState state) {
        return state.getBlock() instanceof Frontier part && part.barbed() || Needlewood.host(state);
    }

    static boolean hazard(BlockState state) {
        if (state.isAir()) return false;
        return thorns(state) || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.LAVA) || state.is(BlockTags.FIRE) || CampfireBlock.isLitCampfire(state)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.WITHER_ROSE);
    }

    // 步行由寻路节点评估危险。急闪、滑翔和绕飞会跳过寻路，只检查前方短距离内的碰撞体积
    private boolean safe(Vec3 step) {
        var level = npc.level();
        var box = npc.getBoundingBox().move(step).inflate(.08, 0, .08);
        int x=Mth.floor(box.minX), z=Mth.floor(box.minZ), endX=Mth.floor(box.maxX), endZ=Mth.floor(box.maxZ);
        if (!level.hasChunksAt(x,z,endX,endZ)) return false;
        for (var p : BlockPos.betweenClosed(x,Mth.floor(box.minY),z,endX,Mth.floor(box.maxY),endZ))
            if (hazard(level.getBlockState(p))) return false;
        return true;
    }

    void steer(Vec3 step) {
        if (safe(step)) {
            npc.setDeltaMovement(step);
            return;
        }
        var turn = new Vec3(-step.z, step.y, step.x);
        if (safe(turn)) npc.setDeltaMovement(turn);
        else {
            turn = new Vec3(step.z, step.y, -step.x);
            if (safe(turn)) npc.setDeltaMovement(turn);
            else npc.setDeltaMovement(Vec3.ZERO);
        }
    }

    // 被推入接触区时照常受伤，先沿树干外法线退开，随后恢复原任务
    void backAway(BlockPos trunk) {
        if (!npc.isEffectiveAi() || !npc.isAlive() || npc.isPassenger()) return;
        var away = npc.position().subtract(Vec3.atCenterOf(trunk)).multiply(1, 0, 1).normalize().scale(.22);
        if (!safe(away)) return;
        recoil = away;
        recoilUntil = npc.tickCount + 3;
        npc.getNavigation().stop();
        npc.setDeltaMovement(away.x, npc.getDeltaMovement().y, away.z);
    }
}
