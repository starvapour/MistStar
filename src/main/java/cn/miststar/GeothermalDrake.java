package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class GeothermalDrake extends PathfinderMob {
    private static final EntityDataAccessor<Integer> DISPLAY=SynchedEntityData.defineId(GeothermalDrake.class,EntityDataSerializers.INT);
    private int cycle;
    GeothermalDrake(EntityType<? extends GeothermalDrake> type,Level level) { super(type,level); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DISPLAY,0);
    }
    int display() { return entityData.get(DISPLAY); }

    @SubscribeEvent public static void shoreline(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%400!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.getDifficulty()==Difficulty.PEACEFUL || w.random.nextInt(3)!=0) return;
        if (!w.getEntitiesOfClass(GeothermalDrake.class,player.getBoundingBox().inflate(96)).isEmpty()) return;
        for (int i=0;i<128;i++) {
            var pos=player.blockPosition().offset(w.random.nextInt(113)-56,0,w.random.nextInt(113)-56);
            if (!w.hasChunksAt(pos.offset(-6,0,-6),pos.offset(6,0,6))) continue;
            if (settle(w,w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,pos).below())) return;
        }
    }

    private static boolean lava(ServerLevel w,BlockPos pos) {
        var fluid=w.getFluidState(pos);
        return fluid.is(FluidTags.LAVA) && fluid.isSource();
    }

    // 只沿同高且露天的源头扩展，达到九格即停
    static boolean openLake(ServerLevel w,BlockPos lake) {
        if (!lava(w,lake)) return false;
        var seen=new java.util.HashSet<BlockPos>();
        var queue=new java.util.ArrayDeque<BlockPos>();
        queue.add(lake);
        int area=0;
        while (!queue.isEmpty()) {
            var p=queue.remove();
            if (!seen.add(p) || !w.hasChunkAt(p) || !lava(w,p) || w.getHeight(Heightmap.Types.WORLD_SURFACE,p.getX(),p.getZ())!=p.getY()+1) continue;
            if (++area==9) return true;
            for (var d:Direction.Plane.HORIZONTAL) queue.add(p.relative(d));
        }
        return false;
    }

    static boolean settle(ServerLevel w,BlockPos lake) {
        if (!openLake(w,lake)) return false;
        for (var d:Direction.Plane.HORIZONTAL) for (int i=2;i<=4;i++) {
            var pos=w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,lake.relative(d,i));
            if (Math.abs(pos.getY()-lake.getY())>2 || !w.getBlockState(pos.below()).isFaceSturdy(w,pos.below(),Direction.UP)
                    || w.hasNearbyAlivePlayer(pos.getX(),pos.getY(),pos.getZ(),24)) continue;
            var mob=Wildlife.DRAKE.get().create(w);
            mob.moveTo(Vec3.atBottomCenterOf(pos),d.getOpposite().toYRot(),0);
            if (w.noCollision(mob) && !w.containsAnyLiquid(mob.getBoundingBox()) && w.addFreshEntity(mob)) return true;
        }
        return false;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var player=level().getNearestPlayer(getX(),getY(),getZ(),12,e->e instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator());
        if (level().getDifficulty()==Difficulty.PEACEFUL || player==null || player.isCreative()
                || !player.isAlive() || !hasLineOfSight(player)) {
            cycle=0;
            entityData.set(DISPLAY,Math.max(0,Math.min(10,display())-1));
            return;
        }
        lookAt(player,30,30);
        setYBodyRot(getYRot());
        if (cycle==0 && getLastHurtByMob()==player) cycle=15;
        cycle++;
        entityData.set(DISPLAY,cycle>=58 && cycle<=98 ? 10+Math.min(10,Math.min(cycle-58,98-cycle)) : Math.min(10,cycle/2));
        if (cycle==21) playSound(SoundEvents.ENDER_DRAGON_GROWL,1,.75f);
        if (cycle==45 && distanceToSqr(player)<16 && doHurtTarget(player))
            player.knockback(1.3,getX()-player.getX(),getZ()-player.getZ());
        if (cycle==72 || cycle==92) {
            playSound(SoundEvents.FIRE_EXTINGUISH,1,.6f);
            player.hurt(MistDamage.DRAKE_HEAT.source(level()),4);
        }
        if (cycle>=130) cycle=0;
    }
}
