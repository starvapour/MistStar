package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class PhantomPlumeQiyi extends FlyingMob implements Specimen.Animated {
    static final String ID="phantom_plume_qiyi",DROP=ID+"_feather_observation";
    static final int HOLD=60,FADE=40,WINDOW=HOLD+FADE;
    static DeferredHolder<EntityType<?>, EntityType<PhantomPlumeQiyi>> TYPE;
    private static final EntityDataAccessor<Integer> LIFT=SynchedEntityData.defineId(PhantomPlumeQiyi.class,EntityDataSerializers.INT);
    private Vec3 course=Vec3.ZERO;
    private int timer=160,escape;
    private boolean climbing;
    private int study=-1;

    static void register() {
        TYPE=Wildlife.animal(ID,PhantomPlumeQiyi::new,2.4375f,2.1875f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,14).add(Attributes.MOVEMENT_SPEED,.16));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    PhantomPlumeQiyi(EntityType<? extends PhantomPlumeQiyi> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LIFT,0);
    }
    int lift() { return entityData.get(LIFT); }
    boolean studyRipple() { return study==2; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=form;
        entityData.set(LIFT,form==1?8:0);
    }
    @Override public void previewTick(int tick) {
        study=-1;
        int cur=lift(),target=(tick/80)%2==1?8:0;
        entityData.set(LIFT,cur+Integer.signum(target-cur));
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean removeWhenFarAway(double distance) { return true; }
    static boolean habitat(EntityType<PhantomPlumeQiyi> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (p.getY()<w.getMinBuildHeight() || p.getY()+3>w.getMaxBuildHeight()
                || !w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1))) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(p.atY(192)).is(PlanetEcology.NUCLEAR_WASTELAND) && w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND)
                && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                && w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ())==p.getY()
                && w.canSeeSky(p) && w.getEntitiesOfClass(PhantomPlumeQiyi.class,new AABB(p).inflate(96),Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("GlideTicks",timer);
        tag.putBoolean("Rising",climbing);
        tag.putInt("PlumeLift",lift());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        timer=Math.clamp(tag.getInt("GlideTicks"),1,720);
        climbing=tag.getBoolean("Rising");
        entityData.set(LIFT,Math.clamp(tag.getInt("PlumeLift"),0,8));
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            escape=36;
            climbing=true;
            timer=360;
            var from=source.getSourcePosition();
            if (from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
        }
        return true;
    }

    // 第312章以目视触发，游戏中视线中断后沿用个人状态的剩余时长
    boolean visibleTo(Player p) {
        if (!isAlive() || isInvisible() || p.level()!=level() || !p.isAlive() || p.isSpectator() || p.isCreative()
                || p.hasEffect(MobEffects.BLINDNESS) || distanceToSqr(p)>80*80) return false;
        var delta=getEyePosition().subtract(p.getEyePosition());
        return p.getLookAngle().dot(delta.normalize())>=Math.cos(Math.PI/6) && p.hasLineOfSight(this);
    }
    void observe(Player p) {
        if (level().isClientSide || !visibleTo(p)) return;
        boolean first=!p.hasEffect(Conditions.trance());
        if (p.addEffect(new MobEffectInstance(Conditions.trance(),WINDOW,0,false,false,false),this) && first)
            Wildlife.award(p,"fleeting_plumes");
    }

    // 倒计时控制淡出，只有在淡出途中重新看见绮漪时才从当前亮度回升
    static final class Afterimage {
        private int previous=WINDOW;
        private float strength=1,from=1;
        private double renewed;

        private static float ease(float value) {
            float t=Math.clamp(value,0f,1f);
            return t*t*(3-2*t);
        }

        float sample(int tick,float partial,int duration) {
            double time=tick+(double)partial;
            if (previous<=FADE && duration>FADE) {
                from=strength;
                renewed=time;
            }
            previous=duration;
            float fade=ease((duration-partial)/FADE);
            float rise=from+(1-from)*ease((float)((time-renewed)/6));
            strength=Math.min(fade,rise);
            return strength;
        }
    }
    boolean glide(Vec3 delta) {
        var box=getBoundingBox().expandTowards(delta);
        if (box.maxY>level().getMaxBuildHeight() || box.minY<level().getMinBuildHeight()
                || !level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level().noCollision(this,box) || !isInWater() && level().containsAnyLiquid(box)) return false;
        if (delta.horizontalDistanceSqr()>.00001) {
            setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        move(MoverType.SELF,delta);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        int age=tickCount+getId();
        if (age%6==0) for (var p:w.players()) observe(p);
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        if (age%40==0 && escape==0) {
            course=course.yRot((random.nextFloat()-.5f)*1.68f);
            var ahead=BlockPos.containing(position().add(course.scale(8)));
            if (!w.hasChunkAt(ahead) || w.getBiome(blockPosition().atY(192)).is(PlanetEcology.NUCLEAR_WASTELAND)
                    && !w.getBiome(ahead.atY(192)).is(PlanetEcology.NUCLEAR_WASTELAND)) course=course.reverse();
        }
        double surface=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,getBlockX(),getBlockZ());
        double height=getY()-surface;
        if (--timer<=0) {
            climbing=!climbing;
            timer=climbing ? 480+random.nextInt(161) : 440+random.nextInt(101);
        }
        if (!climbing && height<.15 && age%27==0) playSound(SoundEvents.GRASS_STEP,.28f,1.27f);
        if (age%3==0) entityData.set(LIFT,Math.clamp(lift()+(climbing || height>.15?1:-1),0,8));
        var delta=escape>0 ? course.scale(.31).add(0,.15,0)
                : course.scale(climbing?.078:.031).add(0,Math.clamp(((climbing?16:0)-height)*.09,-.052,.045),0);
        if (escape>0) escape--;
        if (isInWater()) delta=new Vec3(0,.19,0);
        if (!glide(delta)) {
            course=course.yRot(2.24f);
            if (!glide(course.scale(.045))) glide(new Vec3(0,.085,0));
        }
    }
}
