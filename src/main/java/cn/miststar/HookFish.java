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
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

final class HookFish {
    static final String NEXT="miststar:next_lure_spawn";
    private static final List<EntityType<? extends Mob>> TYPES=List.of(
            Wildlife.SILVER.get(),Wildlife.FISH.get(),Wildlife.STRIPE_FISH.get(),
            Wildlife.RIDGEBACK.get(),Wildlife.EEL.get(),Wildlife.LANTERN.get(),
            Wildlife.MUD.get(),ShoalSandfish.TYPE.get(),Knotfish.TYPE.get(),
            ThermocolorFish.TYPE.get(),Sluicefish.TYPE.get(),Ringfish.TYPE.get(),
            Wildlife.TUBE.get(),Wildlife.AURORA.get(),Wildlife.BLADEFIN.get(),
            Wildlife.GOLD.get(),Wildlife.CLEANER.get(),Baitfish.TYPE.get(),
            Miststar.FISH.get(),RiffleGrappler.TYPE.get(),CannonLobeFish.TYPE.get(),
            MarineFurball.TYPE.get(),Wildlife.SCORPION.get(),Wildlife.WORM.get(),
            Wildlife.DISC.get(),Wildlife.FILTER.get(),Wildlife.NEEDLE.get(),
            Wildlife.SPINNER.get(),Wildlife.MIRAGE.get(),VineAnemone.TYPE.get(),
            Wildlife.CROWN.get());

    static boolean takes(EntityType<?> type,String bait) {
        return switch (bait) {
            case "", "trophy_bait" -> TYPES.contains(type);
            case "shoal_bait" -> type==Wildlife.SILVER.get() || type==Wildlife.FISH.get() || type==Baitfish.TYPE.get();
            case "reef_bait" -> type==Wildlife.STRIPE_FISH.get() || type==Wildlife.RIDGEBACK.get() || type==Wildlife.CLEANER.get() ||
                    type==Miststar.FISH.get() || type==CannonLobeFish.TYPE.get();
            case "river_fly_bait" -> type==Wildlife.SILVER.get() || type==Wildlife.FISH.get() || type==Wildlife.MUD.get() ||
                    type==Wildlife.GOLD.get() || type==Baitfish.TYPE.get() || type==RiffleGrappler.TYPE.get();
            case "sandworm_bait" -> type==Wildlife.STRIPE_FISH.get() || type==ShoalSandfish.TYPE.get() || type==Knotfish.TYPE.get() ||
                    type==RiffleGrappler.TYPE.get() || type==Wildlife.SCORPION.get() || type==Wildlife.WORM.get() ||
                    type==Wildlife.DISC.get() || type==Wildlife.FILTER.get();
            case "kelp_bait" -> type==Knotfish.TYPE.get() || type==ThermocolorFish.TYPE.get() || type==Sluicefish.TYPE.get() ||
                    type==MarineFurball.TYPE.get() || type==VineAnemone.TYPE.get() || type==Wildlife.CROWN.get();
            case "glow_bait" -> type==Wildlife.LANTERN.get() || type==Ringfish.TYPE.get() || type==Wildlife.TUBE.get() ||
                    type==Miststar.FISH.get() || type==Wildlife.SCORPION.get() || type==Wildlife.NEEDLE.get() ||
                    type==Wildlife.MIRAGE.get();
            case "polar_bait" -> type==Wildlife.LANTERN.get() || type==Wildlife.AURORA.get();
            case "spinner_bait" -> type==Wildlife.RIDGEBACK.get() || type==Wildlife.EEL.get() || type==Wildlife.BLADEFIN.get() ||
                    type==CannonLobeFish.TYPE.get() || type==Wildlife.SPINNER.get();
            default -> false;
        };
    }

    static boolean wild(Mob fish) {
        return fish.isAlive() && !fish.hasCustomName() && (!fish.isPersistenceRequired() || fish.getType()==Wildlife.GOLD.get()) && !fish.isInvulnerable()
                && !fish.isPassenger() && !fish.isVehicle() && !fish.isLeashed() && !fish.isNoAi()
                && !(fish instanceof Bucketable bucket && bucket.fromBucket()) && !Husbandry.isYoung(fish)
                && !(fish instanceof RiffleGrappler crab && (crab.tether()!=null || crab.tucked() || crab.visiting()))
                && !(fish instanceof MirageBeast beast && (!beast.ready() || beast.hidden()))
                && !(fish instanceof Ridgeback ridge && ridge.fry()) && !SeaFishing.busy(fish);
    }

    static boolean water(ServerLevel w,BlockPos pos) {
        return w.hasChunkAt(pos) && w.getBlockState(pos).is(Blocks.WATER);
    }

    // 深水种按实际连续水柱判定，不能在低海拔的浅池内诱出
    private static int depth(ServerLevel w,EntityType<?> type) {
        if (type==Wildlife.EEL.get() || type==Wildlife.FILTER.get()) return 12;
        if (type==Wildlife.WORM.get() || type==Wildlife.DISC.get() || type==Wildlife.SCORPION.get()) return 8;
        if (type==Wildlife.NEEDLE.get()) return 9;
        if (type==Wildlife.SPINNER.get()) return 10;
        if (type==Wildlife.MIRAGE.get()) return 17;
        if (type==Wildlife.AURORA.get()) return 15;
        if (type==Wildlife.BLADEFIN.get()) return 5;
        if (type==Ringfish.TYPE.get()) return 8;
        if (type==Wildlife.LANTERN.get()) return OceanSquid.surfaceHunt(w)?3:14;
        return 2;
    }

    private static boolean room(ServerLevel w,BlockPos surface,EntityType<?> type) {
        int radius=(int)Math.ceil(type.getWidth()/2);
        for (var cell:BlockPos.betweenClosed(surface.offset(-radius,1-depth(w,type),-radius),surface.offset(radius,0,radius)))
            if (!water(w,cell)) return false;
        return true;
    }

    static boolean reachable(ServerPlayer player,BlockPos surface,Mob fish) {
        var w=player.serverLevel();
        var q=fish.blockPosition();
        if (fish.distanceToSqr(player)>784 || !w.mayInteract(player,q) || !water(w,q)
                || !w.getBiome(surface).equals(w.getBiome(q))
                || !Habitat.listed(fish.getType()==Wildlife.CLEANER.get()?Wildlife.REEF.get():fish.getType(),w,MobSpawnType.NATURAL,q)) return false;
        var box=fish.getBoundingBox().deflate(.001);
        for (var cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
            if (!water(w,cell)) return false;
        // 沿拉线逐段检查，排除隔墙、相邻水缸以及水面下的夹层
        var target=surface.getCenter();
        int steps=(int)Math.ceil(fish.position().distanceTo(target)*4);
        for (int i=1;i<=steps;i++)
            if (!water(w,BlockPos.containing(fish.position().lerp(target,(double)i/steps)))) return false;
        return true;
    }

    // 天顶鱼随树冠浅池落地，自带常驻标记，钓饵不额外生成此种
    private static Mob canopy(ServerPlayer player,BlockPos p,String bait) {
        var w=player.serverLevel();
        if (!takes(Wildlife.GOLD.get(),bait) || !w.getBiome(p).is(Habitat.GROVE)) return null;
        var pool=Shore.block("rain_canopy_pool");
        for (var hub:BlockPos.betweenClosed(p.offset(-1,-1,-1),p.offset(1,-1,1))) {
            if (!w.hasChunkAt(hub) || !w.getBlockState(hub).is(Shore.block("rain_canopy_hub"))) continue;
            var lo=hub.offset(-1,1,-1);
            var hi=hub.offset(1,1,1);
            for (var cell:BlockPos.betweenClosed(lo,hi))
                if (!w.hasChunkAt(cell) || !w.getBlockState(cell).is(pool)) return null;
            for (var mob:w.getEntitiesOfClass(RiverFish.class,AABB.encapsulatingFullBlocks(lo,hi)))
                if (mob.getType()==Wildlife.GOLD.get() && wild(mob) && w.getBlockState(mob.blockPosition()).is(pool)
                        && mob.distanceToSqr(player)<=784 && w.mayInteract(player,mob.blockPosition())
                        && player.hasLineOfSight(mob)) return mob;
        }
        return null;
    }

    private static int weight(EntityType<?> type,int rare,int large) {
        boolean unusual=type==Wildlife.EEL.get() || type==Wildlife.AURORA.get() || type==Wildlife.MIRAGE.get()
                || type==Ringfish.TYPE.get() || type==Wildlife.BLADEFIN.get() || type==Wildlife.LANTERN.get();
        return (unusual?1+rare:4)+(type.getWidth()>1?large*2:0);
    }

    // 河岸甲壳类取水面，底栖类贴近底床，其余在各自可活动的水层出现
    private static BlockPos location(EntityType<?> type,ServerLevel w,BlockPos top,int height) {
        if (type==RiffleGrappler.TYPE.get()) return top;
        if (type==ShoalSandfish.TYPE.get() || type==Wildlife.SCORPION.get()
                || type==Wildlife.WORM.get() || type==Wildlife.DISC.get()) return top.below(height-1);
        if (type==Wildlife.FILTER.get()) return top.below(height-2);
        return top.below(depth(w,type)-1);
    }

    static Mob find(ServerPlayer player,FishingHook hook,String bait,boolean allowSpawn) {
        var w=player.serverLevel();
        var top=hook.blockPosition();
        var surface=w.isWaterAt(top)?top:top.below();
        if (!w.mayInteract(player,surface)) return null;
        if (w.getBlockState(surface).is(Shore.block("rain_canopy_pool"))) return canopy(player,surface,bait);
        for (var cell:BlockPos.betweenClosed(surface.offset(-1,-1,-1),surface.offset(1,0,1)))
            if (!water(w,cell)) return null;
        int column=2;
        while (column<27 && water(w,surface.below(column))) column++;
        int height=column;
        var nearby=w.getEntitiesOfClass(Mob.class,hook.getBoundingBox().inflate(6),
                f->takes(f.getType(),bait) && f.distanceToSqr(hook)<=36 && wild(f)
                        && height>=depth(w,f.getType()) && reachable(player,surface,f) && room(w,surface,f.getType()));
        if (!nearby.isEmpty()) return nearby.stream().min(Comparator.comparingDouble(f->f.distanceToSqr(hook))).orElseThrow();
        int rare=SeaFishing.rare(player),large=SeaFishing.large(player);
        if (!allowSpawn || bait.isEmpty() || !NaturalRecovery.enabled(w)
                || w.getGameTime()<player.getPersistentData().getLong(NEXT) || w.random.nextInt(8-rare)!=0) return null;
        if (w.getEntitiesOfClass(Mob.class,new AABB(surface).inflate(16),
                f->f.isAlive() && TYPES.contains(f.getType())).size()>=6) return null;

        // 按群系实配的自然生成表筛选，每次最多补一尾，沿用物种生成条件与事件
        var pool=TYPES.stream().filter(type->takes(type,bait) && depth(w,type)<=height
                && Habitat.listed(type,w,MobSpawnType.NATURAL,surface)).toList();
        if (pool.isEmpty()) return null;
        int roll=w.random.nextInt(pool.stream().mapToInt(type->weight(type,rare,large)).sum());
        int i=0;
        while ((roll-=weight(pool.get(i),rare,large))>=0) i++;
        var type=pool.get(i);
        var pos=location(type,w,surface,height);
        if (!room(w,surface,type) || !w.getWorldBorder().isWithinBounds(pos)
                || !SpawnPlacements.isSpawnPositionOk(type,w,pos)
                || !SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,pos,w.random)) return null;
        var mob=type.create(w);
        if (mob==null) return null;
        mob.moveTo(Vec3.atBottomCenterOf(pos),w.random.nextFloat()*360,0);
        if (!reachable(player,surface,mob) || !EventHooks.checkSpawnPosition(mob,w,MobSpawnType.NATURAL)) return null;
        EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(pos),MobSpawnType.NATURAL,null);
        if (mob.isSpawnCancelled() || !wild(mob) || !w.noCollision(mob) || !w.addFreshEntity(mob)) return null;
        player.getPersistentData().putLong(NEXT,w.getGameTime()+600);
        return mob;
    }
}
