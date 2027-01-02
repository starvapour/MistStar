package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class OceanSquid extends WaterAnimal {
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(OceanSquid.class,EntityDataSerializers.INT);
    static final String SHATTER_ID="shatterbone_squid";
    static final EntityDimensions HATCHLING=EntityDimensions.scalable(1.9375f,.875f);
    private static final EntityDataAccessor<Boolean> JUVENILE=SynchedEntityData.defineId(OceanSquid.class,EntityDataSerializers.BOOLEAN);
    private int growth;
    private boolean study;
    @Override public boolean isBaby() {return entityData.get(JUVENILE);}
    boolean brace() {return chasing() || escaping() || study;}
    @Override protected boolean shouldDropLoot() {return isBaby() || super.shouldDropLoot();}
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?HATCHLING:super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(key==JUVENILE)refreshDimensions();
    }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(isBaby())tag.putInt("ShatterTicks",growth);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if(tag.getInt("ShatterTicks")>0)juvenile(tag.getInt("ShatterTicks"));
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,net.minecraft.world.DifficultyInstance difficulty,
                                                 MobSpawnType reason,SpawnGroupData group) {
        var data=super.finalizeSpawn(w,difficulty,reason,group);
        if(!lantern() && (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                && random.nextInt(5)==0 && allWater(w,HATCHLING.scale(getScale()).makeBoundingBox(position())))juvenile(24000);
        return data;
    }
    void preview(int form) {
        if(!isAddedToLevel() && form>0) {juvenile(24000);study=form==2;}
    }
    void juvenile(int ticks) {
        if(lantern())return;
        growth=Math.max(1,ticks);
        entityData.set(JUVENILE,true);
        if(!level().isClientSide) {
            getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(14);
            setHealth(Math.min(getMaxHealth(),getHealth()));
        }
    }
    private static boolean allWater(net.minecraft.world.level.LevelReader w,AABB box) {
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        if(!w.hasChunksAt(lo,hi) || !w.getWorldBorder().isWithinBounds(lo) || !w.getWorldBorder().isWithinBounds(hi))return false;
        for(var q:BlockPos.betweenClosed(lo,hi))if(!w.getFluidState(q).is(FluidTags.WATER))return false;
        return true;
    }
    static boolean clearWater(Level w,AABB box,OceanSquid squid) {
        return allWater(w,box) && w.noCollision(squid,box)
                && w.getEntities(squid,box,e->e.isAlive() && e instanceof LivingEntity && !e.isSpectator()).isEmpty();
    }
    boolean molt() {
        if(!isBaby() || isPassenger() || isVehicle() || !clearWater(level(),getType().getDimensions().scale(getScale()).makeBoundingBox(position()),this))return false;
        float health=getHealth()/getMaxHealth();
        entityData.set(JUVENILE,false);
        getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(60);
        setHealth(health*getMaxHealth());
        release();
        growth=0;
        return true;
    }
    static int invite(net.minecraft.server.level.ServerPlayer player,BlockPos pos) {
        var w=player.serverLevel();
        var young=Wildlife.SHATTER.get().create(w);
        if(young==null)return 0;
        young.juvenile(24000);
        young.moveTo(pos,player.getYRot(),0);
        for(var q:BlockPos.betweenClosed(pos.offset(-1,0,-1),pos.offset(1,0,1)))
            if(!w.mayInteract(player,q))return AdminFeather.fail(player,"protected_fail",q.toShortString());
        if(!clearWater(w,young.getBoundingBox(),young) || !w.addFreshEntity(young))
            return AdminFeather.fail(player,"shatterbone_young_space");
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("specimen.miststar.shatterbone_squid.1"),true);
        return 1;
    }
    private boolean smallFish(AbstractFish f) {
        return f.isAlive() && f.isInWater() && f.getType()!=Wildlife.CLEANER.get() && !f.fromBucket()
                && !f.hasCustomName() && !f.isPersistenceRequired() && !f.isPassenger() && !f.isLeashed()
                && f.getBbWidth()<.8f && hasLineOfSight(f);
    }

    private Vec3 course=Vec3.ZERO;
    private BlockPos glass;
    private LivingEntity prey;
    private int remaining,cooldown;
    final VolleyCombat volley=new VolleyCombat();

    OceanSquid(EntityType<? extends OceanSquid> type,Level world) { super(type,world); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(JUVENILE,false);
        b.define(MODE,0);
    }
    boolean lantern() { return getType()==Wildlife.LANTERN.get(); }
    boolean clinging() { return entityData.get(MODE)==1; }
    boolean chasing() { return entityData.get(MODE)==2; }
    boolean attacking(SighWhale whale) { return !lantern() && prey==whale && chasing(); }
    boolean escaping() { return entityData.get(MODE)==3; }

    static boolean surfaceHunt(Level level) {
        return DayNightEcology.active(level) && DayNightEcology.night(level);
    }

    static boolean waterTarget(Player p) {
        return p.isInWater() || p.level().isWaterAt(BlockPos.containing(p.getX(),p.getY()-.6,p.getZ()));
    }

    static boolean habitat(EntityType<OceanSquid> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=w.getSeaLevel()-p.getY();
        if (type==Wildlife.LANTERN.get() ? depth<(surfaceHunt(w.getLevel())?3:14) : depth<3 || depth>12) return false;
        return w.getFluidState(p).is(FluidTags.WATER) && w.getFluidState(p.above()).is(FluidTags.WATER)
                && w.getFluidState(p.below()).is(FluidTags.WATER);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel w && isAlive() && isInWater()) {
            w.sendParticles(lantern()?ParticleTypes.GLOW_SQUID_INK:ParticleTypes.SQUID_INK,
                    getX(),getY(),getZ(),24,.28,.18,.28,.07);
            var origin=source.getSourcePosition();
            course=(origin==null ? getLookAngle().reverse() : position().subtract(origin)).normalize().scale(.32);
            prey=null;
            glass=null;
            entityData.set(MODE,3);
            remaining=lantern()?28:45;
            cooldown=100;
        }
        return true;
    }

    private void hunt(LivingEntity target) {
        prey=target;
        remaining=target instanceof Player?70:lantern()?35:55;
        entityData.set(MODE,2);
    }

    private void search() {
        if (lantern()) {
            for (var dir:Direction.Plane.HORIZONTAL) {
                var q=blockPosition().relative(dir);
                if (!level().getBlockState(q).is(Blocks.GLASS)) continue;
                glass=q;
                remaining=65;
                entityData.set(MODE,1);
                return;
            }
            for (var fish:level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(7),
                    f->f.isAlive() && f.isInWater() && f.getType()!=Wildlife.CLEANER.get() && !f.fromBucket() && !f.hasCustomName() && hasLineOfSight(f))) {
                hunt(fish);
                for (var other:level().getEntitiesOfClass(OceanSquid.class,getBoundingBox().inflate(6),
                        s->s.lantern() && s.remaining==0 && s.cooldown==0 && s.isInWater() && s.hasLineOfSight(fish)))
                    other.hunt(fish);
                break;
            }
        } else if (isBaby()) {
            if(!level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) return;
            for(var fish:level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(3),this::smallFish)) {
                hunt(fish);
                break;
            }
        } else if (getHealth()>getMaxHealth()*.3f) {
            // 同一片水域只让一只碎骨乌贼先靠近息鲸
            if (!level().getEntitiesOfClass(OceanSquid.class,getBoundingBox().inflate(20),s->!s.lantern() && !s.isBaby() && s.chasing()).isEmpty()) return;
            for (var mob:level().getEntitiesOfClass(SighWhale.class,getBoundingBox().inflate(16),
                    m->m.isAlive() && m.isInWater() && hasLineOfSight(m))) {
                hunt(mob);
                break;
            }
        }
    }

    private void release() {
        entityData.set(MODE,0);
        remaining=0;
        cooldown=85;
        prey=null;
        glass=null;
        course=course.reverse().scale(.25);
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) {
            if (isEffectiveAi() && remaining>0) release();
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if(isBaby() && --growth<=0 && !molt())growth=200;
        if (cooldown>0) cooldown--;
        if (remaining>0 && --remaining==0) release();
        if (volley.swimming(this)) {
            if (prey!=null) release();
            return;
        }
        // 沿用变色追猎与喷墨脱离，玩家脱水或失去仇恨时中断冲刺
        if (lantern() && cooldown==0 && !escaping() && getTarget() instanceof Player p && prey!=p
                && waterTarget(p) && MiststarAggro.eligible(this,p) && hasLineOfSight(p)) {
            glass=null;
            hunt(p);
        }
        if (remaining==0 && cooldown==0 && tickCount%10==0) search();
        if (glass!=null) {
            if (!level().getBlockState(glass).is(Blocks.GLASS)) release();
            else {
                var delta=Vec3.atCenterOf(glass).subtract(getBoundingBox().getCenter());
                var target=delta.normalize().scale(delta.length()-1.02);
                course=target.scale(.3);
                face(delta);
            }
        } else if (prey!=null) {
            if (!prey.isAlive() || !hasLineOfSight(prey)
                    || (prey instanceof Player p ? getTarget()!=p || !waterTarget(p) || !MiststarAggro.eligible(this,p) : !prey.isInWater())
                    || isBaby() && (!(prey instanceof AbstractFish target) || !smallFish(target)
                        || !level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING))
                    || prey instanceof AbstractFish fish && (fish.fromBucket() || fish.hasCustomName())) release();
            else {
                // 水面只扑向脚下，避免整只乌贼冲出水体
                var aim=prey instanceof Player ? prey.position() : prey.getBoundingBox().getCenter();
                var delta=aim.subtract(getBoundingBox().getCenter());
                course=delta.normalize().scale(isBaby()?.17:lantern()?.36:.43);
                if (getBoundingBox().inflate(isBaby()?.18:prey instanceof Player?.65:lantern()?.28:1).intersects(prey.getBoundingBox())) {
                    prey.hurt(damageSources().mobAttack(this),isBaby()?3:lantern()?4:9);
                    if (!escaping()) release();
                }
            }
        } else if (!escaping() && (tickCount%40==1 || horizontalCollision || verticalCollision || course.lengthSqr()<.0001)) {
            // 回到各自的深度带，遇到海床时优先上浮
            double angle=random.nextDouble()*Math.PI*2;
            int depth=level().getSeaLevel()-blockPosition().getY();
            int band=lantern()?(surfaceHunt(level())?4:18):7;
            double lift=verticalCollision ? .045 : Math.clamp((depth-band)*.008,-.04,.04);
            course=new Vec3(Math.sin(angle)*.06,lift,Math.cos(angle)*.06);
        }
        if (!lantern() && !escaping() && prey==null && getTarget()!=null && DayNightEcology.active(level()))
            course=getTarget().getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()).normalize().scale(.27);
        if (glass==null) face(course);
        setDeltaMovement(course);
        move(MoverType.SELF,course);
    }

    private void face(Vec3 direction) {
        if (direction.horizontalDistanceSqr()<1e-6) return;
        setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
        yBodyRot=yHeadRot=getYRot();
    }
}
