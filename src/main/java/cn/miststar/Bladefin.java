package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class Bladefin extends WaterAnimal {
    static final String ID="bladefin_pelagic_fish", FINS=ID+"_pectoral_fins";
    // 75 刻恰好是两个完整摆尾周期
    final GiantBody.Motion swim=new GiantBody.Motion(75);
    private Entity quarry;
    private Vec3 course=Vec3.ZERO, flight=Vec3.ZERO;
    private int arc,rest,alarm,anger,pursuit;

    Bladefin(EntityType<? extends Bladefin> type,Level level) { super(type,level); }

    static boolean habitat(EntityType<Bladefin> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=w.getSeaLevel()-p.getY();
        if (depth<4 || depth>9 || !w.getBiome(p).is(DrapeWorm.ABYSS) || !w.canSeeSky(p.atY(w.getSeaLevel()))) return false;
        for (int i=-4;i<=4;i+=4) for (int k=-4;k<=4;k+=4) {
            var q=p.offset(i,0,k);
            if (!w.hasChunkAt(q) || !w.isWaterAt(q.below(2)) || !w.isWaterAt(q) || !w.isWaterAt(q.above(3))) return false;
        }
        return w.getEntitiesOfClass(Bladefin.class,new AABB(p).inflate(56),Entity::isAlive).size()<2;
    }
    @Override public int getMaxSpawnClusterSize() { return 2; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(7); }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (source.getEntity()!=null) anger=120;
        return true;
    }
    private boolean prey(Entity e) {
        if (!e.isAlive() || e.isPassenger() || e.level()!=level() || e.isSpectator()) return false;
        if (e instanceof Boat boat) {
            return (boat.isInWater() || level().isWaterAt(boat.blockPosition().below())) && level().getDifficulty()!=Difficulty.PEACEFUL
                    && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                    && boat.getPassengers().stream().noneMatch(p->p instanceof Player player && player.isCreative());
        }
        if (e instanceof LivingFlyingDisc disc) return disc.skimming();
        if (!(e instanceof Mob m) || m instanceof Roost || m instanceof StormBell || m instanceof Bladefin || m instanceof SeaDisc
                || m.getBbWidth()<2.55f || m.isPersistenceRequired() || m.hasCustomName() || m.isLeashed()) return false;
        return m instanceof WaterAnimal && m.isInWater() || m.getType().getCategory()==MobCategory.AMBIENT && !m.onGround();
    }
    private Vec3 direction(Entity e) {
        return e.position().subtract(position()).multiply(1,0,1).normalize();
    }
    private void sense(ServerLevel w) {
        var region=getBoundingBox().inflate(22,7,22);
        for (var island:w.getEntitiesOfClass(Roost.class,region.inflate(10),Entity::isAlive)) {
            course=direction(island).reverse();
            alarm=80;
            quarry=null;
            return;
        }
        if (rest>0 || alarm>0 || quarry!=null) return;
        double best=Double.MAX_VALUE;
        for (var e:w.getEntities(this,region,this::prey)) {
            double d=distanceToSqr(e);
            if (d<best && hasLineOfSight(e)) {
                best=d;
                quarry=e;
                pursuit=110;
            }
        }
    }
    private void splash(ServerLevel w) {
        w.sendParticles(ParticleTypes.SPLASH,getX(),getY()+1,getZ(),72,2,.55,2,.28);
        playSound(SoundEvents.DOLPHIN_JUMP,1.6f,.56f);
    }
    private void strike() {
        // 只在侧鳍掠过目标时命中一次
        var delta=quarry.position().subtract(position());
        double ahead=delta.dot(course);
        double across=Math.abs(delta.x*course.z-delta.z*course.x);
        double radius=quarry.getBbWidth()*.5;
        if (Math.abs(ahead) > 1.85+radius || across>4.25+radius || delta.y>2.15
                || delta.y+quarry.getBbHeight()<.05 || !hasLineOfSight(quarry)) return;
        var riders=List.copyOf(quarry.getPassengers());
        boolean hit=quarry.hurt(damageSources().mobAttack(this),quarry instanceof Boat?8:CombatTiers.damage(this));
        if (hit && quarry instanceof Boat && quarry.isRemoved())
            for (var rider:riders) if (rider instanceof Player p) Wildlife.award(p,"overboard");
        if (hit && quarry instanceof LivingEntity && !quarry.isAlive()) heal(5);
        quarry=null;
        rest=220;
    }
    private boolean open(Vec3 velocity) {
        // 跳跃路线按中心碰撞箱抽样，不在岩壁或未加载区块内起跳
        for (int t=2;t<=16;t+=2) {
            var shift=velocity.scale(t).add(0,-.04*t*(t-1),0);
            if (!level().hasChunkAt(BlockPos.containing(position().add(shift)))
                    || level().getBlockCollisions(this,getBoundingBox().move(shift)).iterator().hasNext()) return false;
        }
        return true;
    }
    private Vec3 steer(ServerLevel w) {
        if (alarm>0) return course.scale(.47);
        var pursuit=EcologyLink.swimToward(this,.34);
        if (pursuit!=null) return pursuit;
        if (quarry!=null) {
            var delta=quarry.position().subtract(position());
            var forward=direction(quarry);
            double distance=delta.horizontalDistance();
            double rise=delta.y-1;
            if (distance>10.8 || rise>4) {
                course=forward;
                return forward.scale(anger>0?.58:.4).add(0,Mth.clamp(rise*.18,-.23,.29),0);
            }
            // 向侧方错开半个身位，让展开的鳍从船底经过
            double side=getId()%2==0?1:-1;
            course=forward.scale(distance).add(-forward.z*2.65*side,0,forward.x*2.65*side).normalize();
            if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
            double speed=anger>0?.88:.72;
            double ticks=Math.max(3,distance/speed);
            double vy=Mth.clamp(rise/ticks+.04*(ticks-1),.14,.87);
            var v=course.scale(speed).add(0,vy,0);
            if (open(v)) {
                arc=22;
                flight=v;
                splash(w);
                return v;
            }
            rest=35;
            quarry=null;
            course=course.reverse();
        }
        if (course.lengthSqr()<.01 || horizontalCollision || tickCount%100==0)
            course=Vec3.directionFromRotation(0,random.nextFloat()*360);
        var ahead=BlockPos.containing(position().add(course.scale(7)));
        if (!w.hasChunkAt(ahead) || !w.isWaterAt(ahead)) course=course.reverse();
        int depth=0;
        while (depth<8 && w.isWaterAt(blockPosition().above(depth))) depth++;
        return course.scale(anger>0?.32:.14).add(0,(depth-5)*.063,0);
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (rest>0) rest--;
        if (alarm>0) alarm--;
        if (anger>0) anger--;
        if (quarry!=null && (!prey(quarry) || --pursuit<=0 || distanceToSqr(quarry)>1600)) quarry=null;
        if (arc==0 && !isInWater()) { super.travel(input); return; }
        if (arc==0 && (tickCount==1 || (tickCount+getId())%10==0)) sense(w);
        var motion=arc>0?flight:steer(w);
        move(MoverType.SELF,motion);
        setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        setXRot((float)-Math.toDegrees(Math.atan2(motion.y,motion.horizontalDistance())));
        setDeltaMovement(Vec3.ZERO);
        if (arc==0) return;
        if (quarry!=null) strike();
        flight=flight.add(0,-.08,0);
        if (--arc==0 || horizontalCollision || verticalCollision || flight.y<0 && isInWater() && arc<10) {
            arc=0;
            if (isInWater()) splash(w);
            course=course.reverse();
            if (quarry!=null) { quarry=null; rest=40; }
        }
    }
}
