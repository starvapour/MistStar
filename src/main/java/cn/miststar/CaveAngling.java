package cn.miststar;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

final class CaveAngling {
    private static boolean dark(ServerLevel w,BlockPos p) {
        return w.getBiome(p).is(Cocoon.id("deep_caverns")) && p.getY()<w.getSeaLevel()
                && !w.canSeeSkyFromBelowWater(p) && w.getBrightness(LightLayer.SKY,p)<=4;
    }

    private static List<EntityType<? extends Mob>> targets(String bait) {
        return switch (bait) {
            case "sandworm_bait" -> List.of(Wildlife.BEETLE.get());
            case "glow_bait" -> List.of(SpringDrake.TYPE.get());
            case "reef_bait" -> List.of(Wildlife.MIRAGE.get());
            case "shoal_bait" -> List.of(SiltMimic.TYPE.get());
            case "river_fly_bait" -> List.of(Wildlife.EMBER_MOUSE.get(),Wildlife.TENDRIL.get());
            case "spinner_bait" -> List.of(Wildlife.MIRROR.get(),Wildlife.VULTURE.get());
            default -> List.of();
        };
    }

    private static boolean bank(EntityType<?> type) {
        return type==Wildlife.EMBER_MOUSE.get() || type==Wildlife.TENDRIL.get()
                || type==Wildlife.MIRROR.get() || type==Wildlife.VULTURE.get();
    }

    private static boolean available(ServerPlayer player,BlockPos surface,Mob mob) {
        var w=player.serverLevel();
        var pos=mob.blockPosition();
        if (!HookFish.wild(mob) || !dark(w,pos) || !player.hasLineOfSight(mob)) return false;
        if (!bank(mob.getType())) {
            if (!HookFish.reachable(player,surface,mob)) return false;
            return switch (mob) {
                case CaveBeetle b -> !b.pinned();
                case SpringDrake d -> !d.circling() && SpringDrake.nearest(w,pos,4)!=null;
                case MirageBeast b -> b.ready() && !b.hidden() && DrapeWorm.marine(w,pos);
                case SiltMimic m -> m.half()==0 && !m.stunned() && m.mode()!=SiltMimic.OPEN
                        && m.mode()!=SiltMimic.FLEE && SiltMimic.wall(w,pos)!=null;
                default -> false;
            };
        }
        // 岸栖种只扑水面附近的饵，钩到猎物之间必须始终有净空。
        if (!w.isEmptyBlock(surface.above()) || !w.mayInteract(player,pos) || mob.distanceToSqr(player)>784
                || !Habitat.listed(mob.getType(),w,MobSpawnType.NATURAL,pos)
                || pos.getY()<=surface.getY() || pos.getY()>surface.getY()+2) return false;
        var origin=surface.above().getBottomCenter().add(0,.1,0);
        if (mob.distanceToSqr(origin)>16) return false;
        for (int i=1;i<=16;i++)
            if (!w.isEmptyBlock(BlockPos.containing(origin.lerp(mob.getEyePosition(),i/16.0)))) return false;
        return switch (mob) {
            case EmberMouse m -> !m.sheltered() && LocalWeather.nuclearRegion(w.getBiome(pos.atY(192)));
            case TendrilButterfly b -> b.form()==0 && LocalWeather.nuclearRegion(w.getBiome(pos.atY(192)));
            case MirrorSnake s -> s.mode()==MirrorSnake.REST && SaltFlat.salt(w,pos.below());
            case GlowEyeVulture v -> w.isNight() && !v.listening() && v.state()!=GlowEyeVulture.FLEE && !v.showing();
            default -> false;
        };
    }

    static Mob find(ServerPlayer player,FishingHook hook,String bait) {
        var types=targets(bait);
        if (types.isEmpty() || hook.getOwner()!=player || player.level()!=hook.level()) return null;
        var w=player.serverLevel();
        var top=hook.blockPosition();
        var surface=HookFish.water(w,top)?top:top.below();
        if (!HookFish.water(w,surface) || !dark(w,surface) || !w.mayInteract(player,surface)) return null;
        for (var q:BlockPos.betweenClosed(surface.offset(-1,-2,-1),surface.offset(1,0,1)))
            if (!HookFish.water(w,q)) return null;
        var fish=w.getEntitiesOfClass(Mob.class,hook.getBoundingBox().inflate(6),
                m->types.contains(m.getType()) && m.distanceToSqr(hook)<=36 && available(player,surface,m));
        if (!fish.isEmpty()) return fish.stream().min(Comparator.comparingDouble(m->m.distanceToSqr(hook))).orElseThrow();

        // 与水面诱鱼共用冷却。附近同种即便正在被牵引或已被命名，也不再补生。
        if (!NaturalRecovery.enabled(w) || w.getGameTime()<player.getPersistentData().getLong(HookFish.NEXT)
                || w.random.nextInt(12)>SeaFishing.rare(player)) return null;
        var type=types.get(w.random.nextInt(types.size()));
        if (!w.getEntitiesOfClass(Mob.class,new AABB(surface).inflate(16),m->m.isAlive() && m.getType()==type).isEmpty()) return null;
        if (bank(type) || type==SiltMimic.TYPE.get()) {
            // 岸边陆地和水下岩壁不能在钩点正下方生成。
            int y=bank(type)?1:-2;
            for (var q:BlockPos.withinManhattan(surface.above(y),4,0,4)) {
                if (!w.hasChunkAt(q) || q.distSqr(surface)>20 || (bank(type)?!w.isEmptyBlock(q)
                        || !w.getBlockState(q.below()).isFaceSturdy(w,q.below(),net.minecraft.core.Direction.UP)
                        :!HookFish.water(w,q) || SiltMimic.wall(w,q)==null)) continue;
                var mob=spawn(player,surface,type,q.immutable());
                if (mob!=null) return mob;
            }
            return null;
        }
        return spawn(player,surface,type,surface.below(2));
    }

    private static Mob spawn(ServerPlayer player,BlockPos surface,EntityType<? extends Mob> type,BlockPos pos) {
        var w=player.serverLevel();
        var reason=MobSpawnType.NATURAL;
        if (!dark(w,pos) || !w.getWorldBorder().isWithinBounds(pos) || !Habitat.listed(type,w,reason,pos)
                || !SpawnPlacements.isSpawnPositionOk(type,w,pos)
                || !SpawnPlacements.checkSpawnRules(type,w,reason,pos,w.random)) return null;
        var mob=type.create(w);
        if (mob==null) return null;
        mob.moveTo(Vec3.atBottomCenterOf(pos),w.random.nextFloat()*360,0);
        if (!available(player,surface,mob)
                || !EventHooks.checkSpawnPosition(mob,w,reason)) return null;
        EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(pos),reason,null);
        if (mob.isSpawnCancelled() || !available(player,surface,mob) || !w.noCollision(mob) || !w.addFreshEntity(mob)) return null;
        player.getPersistentData().putLong(HookFish.NEXT,w.getGameTime()+600);
        return mob;
    }
}
