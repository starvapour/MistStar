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
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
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
final class PrismWisp extends FlyingMob {
    static final String ID="wandering_prism_wisp",DROP=ID+"_condensed_light";
    static final DeferredHolder<EntityType<?>, EntityType<PrismWisp>> TYPE=Wildlife.animal(ID,PrismWisp::new,1.1f,1.65f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.FLYING_SPEED,.058)
                    .add(Attributes.STEP_HEIGHT,0).add(Attributes.JUMP_STRENGTH,0));
    private static final ResourceLocation MOUNTAIN=ResourceLocation.parse("miststar:xiankong_mountain");
    private double course,turn;
    private int coast;
    private Vec3 glide=Vec3.ZERO;
    private LivingEntity heat;
    private int retreat;

    private PrismWisp(EntityType<? extends PrismWisp> type,Level level) {
        super(type,level);
        moveControl=new FlyingMoveControl(this,12,true);
        setNoGravity(true);
        course=random.nextDouble()*Math.PI*2;
    }

    @Override protected FlyingPathNavigation createNavigation(Level level) { return new FlyingPathNavigation(this,level); }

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
    @Override protected void doPush(Entity other) {}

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

    private Vec3 drift(ServerLevel w) {
        if (retreat>0) {
            retreat--;
            return new Vec3(0,.13,0);
        }
        // 接近猎物时先加速，临近头部逐渐收速，避免穿过目标后反复掉头
        if (heat!=null && warm(heat) && distanceToSqr(heat)<81) {
            var offset=heat.getEyePosition().subtract(getBoundingBox().getCenter());
            double distance=offset.length();
            double speed=getAttributeValue(Attributes.FLYING_SPEED)*(1+.45*Math.clamp(3-distance,0,1));
            return offset.scale(speed/Math.max(1,distance));
        }
        // 巡游只改变转弯速率，高度随着地形和缓慢的气流起伏
        if (--coast<=0) {
            coast=55+random.nextInt(65);
            turn=(random.nextDouble()-.5)*.046;
        }
        course+=turn;
        double phase=tickCount*.035+getId();
        double altitude=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ())+2+.72*Math.sin(phase);
        return new Vec3(.035*Math.cos(course),Math.clamp((altitude-getY())*.04,-.05,.05),.035*Math.sin(course));
    }

    private Vec3 steer(ServerLevel w,Vec3 desired) {
        var body=getBoundingBox();
        var ahead=desired.multiply(1,0,1).normalize().scale(1.15);
        var courseBox=body.expandTowards(ahead);
        // 使用完整的判定框预探前方，越过岩坎前先平缓抬升
        if (!w.noBlockCollision(this,courseBox)) {
            if (w.noBlockCollision(this,body.expandTowards(0,.55,0)))
                return new Vec3(desired.x*.32,.064,desired.z*.32);
            // 岩壁与低顶交叠时沿侧面让开
            course+=.07;
            return new Vec3(-desired.z,0,desired.x);
        }
        double rise=desired.y;
        if (rise<0 && !w.noBlockCollision(this,courseBox.expandTowards(0,-.36,0))) rise=0;
        if (!w.noBlockCollision(this,body.expandTowards(0,-.18,0))) rise=Math.max(rise,.035);
        if (rise>0 && !w.noBlockCollision(this,body.expandTowards(0,.38,0))) rise=0;
        return new Vec3(desired.x,rise,desired.z);
    }

    // 原版 aiStep 会归零过小的单轴速度，保留上一刻的微小分量，让雾团能连续转向
    private static double carry(double current,double previous) {
        return current==0 && Math.abs(previous)<.003?previous:current;
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        if (w.getDifficulty()==Difficulty.PEACEFUL) heat=null;
        else if (retreat==0 && tickCount%20==0) absorb(w);
        var v=getDeltaMovement();
        var motion=new Vec3(carry(v.x,glide.x),carry(v.y,glide.y),carry(v.z,glide.z));
        setDeltaMovement(motion.lerp(steer(w,drift(w)),.14));
        move(MoverType.SELF,getDeltaMovement());
        glide=getDeltaMovement();
    }
}
