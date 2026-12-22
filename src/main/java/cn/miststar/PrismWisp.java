package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class PrismWisp extends PathfinderMob {
    static final String ID="wandering_prism_wisp",DROP=ID+"_observation";
    static final DeferredHolder<EntityType<?>, EntityType<PrismWisp>> TYPE=Wildlife.animal(ID,PrismWisp::new,1.1f,1.65f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18));
    private static final ResourceLocation MOUNTAIN=ResourceLocation.parse("miststar:xiankong_mountain");
    private Vec3 drift=Vec3.ZERO;
    private LivingEntity heat;
    private int retreat;

    private PrismWisp(EntityType<? extends PrismWisp> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    static void register() { Wildlife.item(DROP,()->new Item(new Item.Properties())); }

    @SubscribeEvent public static void placements(RegisterSpawnPlacementsEvent event) {
        event.register(TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,
                PrismWisp::habitat,RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    static boolean habitat(EntityType<PrismWisp> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.getBiome(p).is(MOUNTAIN) || !w.isEmptyBlock(p) || !w.isEmptyBlock(p.above())) return false;
        int height=p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return height>=0 && height<=7 && w.getEntitiesOfClass(PrismWisp.class,new AABB(p).inflate(40),Entity::isAlive).isEmpty();
    }

    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean canFreeze() { return false; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public boolean isPushable() { return false; }

    private void scatter(ServerLevel w) {
        if (retreat>0) return;
        heat=null;
        retreat=60;
        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getY(.5),getZ(),32,.52,.55,.52,.12);
        w.sendParticles(ParticleTypes.END_ROD,getX(),getY(.8),getZ(),18,.48,.75,.48,.12);
    }

    @Override public void thunderHit(ServerLevel w,LightningBolt bolt) { scatter(w); }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (source.is(DamageTypes.LIGHTNING_BOLT) && level() instanceof ServerLevel w) {
            scatter(w);
            return true;
        }
        if (source.is(DamageTypeTags.IS_FIRE)) amount*=2;
        else if (source.getEntity()!=null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) amount*=.5f;
        return super.hurt(source,amount);
    }

    private boolean warm(LivingEntity e) {
        return e.isAlive() && !(e instanceof PrismWisp) && !e.isSpectator()
                && (e instanceof Mob || e instanceof Player player && !player.isCreative());
    }

    private void absorb(ServerLevel w) {
        var nearby=w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(8),this::warm);
        // 大型动物或多只中型动物同时贴身会使光雾过热
        int load=0;
        for (var e:nearby) {
            if (distanceToSqr(e)>4 || !hasLineOfSight(e)) continue;
            if (e.getBbWidth()>=1.8f || e.isOnFire()) load+=3;
            else if (e.getBbWidth()>=.55f) load++;
        }
        if (load>=3) {
            hurt(damageSources().onFire(),4);
            scatter(w);
            return;
        }
        heat=nearby.stream().filter(e->e.getBbWidth()<1.8f && distanceToSqr(e)<64)
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (heat==null || distanceToSqr(heat)>9 || !hasLineOfSight(heat)) return;

        w.sendParticles(ParticleTypes.SNOWFLAKE,heat.getX(),heat.getY(.7),heat.getZ(),4,.22,.28,.22,.015);
        if (tickCount%40==0 && getBoundingBox().inflate(.2).intersects(heat.getBoundingBox())
                && heat.hurt(MistDamage.WISP_CHILL.source(level()),2)) {
            if (heat.isAlive()) Conditions.chill(heat,this,100);
            heal(1);
        }
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        if (w.getDifficulty()==Difficulty.PEACEFUL) heat=null;
        else if (retreat==0 && tickCount%20==0) absorb(w);
        if (retreat>0) {
            retreat--;
            drift=new Vec3(0,.13,0);
        } else if (heat!=null && warm(heat) && distanceToSqr(heat)<81 && !horizontalCollision) {
            drift=heat.getEyePosition().subtract(getBoundingBox().getCenter()).normalize().scale(.058);
        } else if (tickCount%40==0 || horizontalCollision || verticalCollision || drift.horizontalDistanceSqr()==0) {
            double angle=random.nextDouble()*Math.PI*2;
            double altitude=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ())+1+random.nextDouble()*3;
            drift=new Vec3(.035*Math.cos(angle),Math.clamp((altitude-getY())*.04,-.05,.05),.035*Math.sin(angle));
        }
        setDeltaMovement(getDeltaMovement().lerp(drift,.18));
        move(MoverType.SELF,getDeltaMovement());
    }
}
