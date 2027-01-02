package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

final class FractalDust extends FlyingMob implements Specimen.Animated {
    static final String ID="fractal_veil_dust",SILK=ID+"_silverblue_filament";
    static final float WIDTH=2.8125f,HEIGHT=1.875f;
    static DeferredHolder<EntityType<?>, EntityType<FractalDust>> TYPE;
    private static final ResourceKey<DamageType> SEA=ResourceKey.create(
            net.minecraft.core.registries.Registries.DAMAGE_TYPE,Cocoon.id("space_dissociation"));
    private static final EntityDataAccessor<Boolean> PRESENT=SynchedEntityData.defineId(FractalDust.class,EntityDataSerializers.BOOLEAN);
    private final Map<UUID,Reading> readings=new HashMap<>();
    private int escape;
    private Vec3 course=Vec3.ZERO;
    private float focus,lastFocus;
    private int study=-1;
    private record Reading(long deadline,Vec3 near) {}
    enum Result { OUTSIDE, NEAR, ACROSS, CLEAR, SEEN }

    static void register() {
        TYPE=Wildlife.animal(ID,FractalDust::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.21));
        Wildlife.item(SILK,()->new Item(new Item.Properties()));
    }

    FractalDust(EntityType<? extends FractalDust> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PRESENT,false);
    }
    static boolean habitat(EntityType<FractalDust> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeHitByProjectile() { return present() && super.canBeHitByProjectile(); }
    @Override public boolean isAttackable() { return present(); }
    @Override public boolean isInvulnerableTo(DamageSource src) {
        return !present() && !src.is(SEA) && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(src);
    }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<48*48; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    boolean present() { return entityData.get(PRESENT); }
    static double noise(Player viewer,double distance) {
        if (viewer!=null && viewer.isHolding(Wildlife.get(SILK))) return 0;
        return viewer!=null && viewer.isScoping() ? 1 : Math.clamp((5-distance)/2.75,0,1);
    }
    int study() { return study; }
    float focus(float partial) { return lastFocus+(focus-lastFocus)*partial; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=form;
        focus=lastFocus=form==2?1:0;
    }
    @Override public void previewTick(int tick) {
        int form=(tick/76)%2;
        study=form==1?2:0;
        lastFocus=focus;
        focus=Specimen.approach(focus,form==1?1:0,.08f);
    }
    @Override public void tick() {
        super.tick();
        lastFocus=focus;
        focus=Math.max(0,Math.min(1,focus+(present()?.125f:-.125f)));
        if (level() instanceof ServerLevel w) {
            if (escape>0 && --escape==0) {
                entityData.set(PRESENT,false);
                course=Vec3.ZERO;
            }
            if (tickCount%20==0 && !readings.isEmpty())
                readings.values().removeIf(r->w.getGameTime()>=r.deadline());
        }
    }

    // 进度属于本实体与单名调查者，不保存到区块，不因同侧重复观察延期
    Result probe(UUID who,long now,Vec3 eye) {
        if (present()) return Result.SEEN;
        var d=eye.subtract(getBoundingBox().getCenter());
        var r=readings.get(who);
        double distance=d.length();
        if (distance>=6 && distance<=16) {
            readings.put(who,new Reading(now+300,null));
            return Result.NEAR;
        }
        if (r==null || now>=r.deadline()) {
            readings.remove(who);
            return Result.OUTSIDE;
        }
        if (distance>3.5 || d.horizontalDistanceSqr()<.25) return r.near()==null?Result.NEAR:Result.ACROSS;
        var dir=d.multiply(1,0,1).normalize();
        if (r.near()==null) readings.put(who,new Reading(r.deadline(),dir));
        if (r.near()==null || r.near().dot(dir)>-.25) return Result.ACROSS;
        entityData.set(PRESENT,true);
        readings.clear();
        escape=120;
        course=dir.scale(-1);
        return Result.CLEAR;
    }
    Component observe(ServerPlayer p) {
        if (!isAlive() || p.level()!=level() || p.isSpectator() || !p.hasLineOfSight(this)) return null;
        var result=probe(p.getUUID(),level().getGameTime(),p.getEyePosition());
        if (result==Result.CLEAR) Wildlife.award(p,"one_in_many");
        return Component.translatable("message.miststar.fractal_dust."+result.name().toLowerCase(Locale.ROOT));
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        double height=0;
        if (!present()) {
            if (course.lengthSqr()==0 || (tickCount+getId())%180==0)
                course=Vec3.directionFromRotation(0,random.nextFloat()*360);
            height=.006*Math.sin((tickCount+getId())*.063);
        }
        if (w.dimension()==Cocoon.KEY) {
            double r=Math.hypot(getX()-.5,getZ()-.5);
            if (r>22) course=new Vec3(.5-getX(),0,.5-getZ()).normalize();
            else if (r<10) course=new Vec3(getX()-.5,0,getZ()-.5).normalize();
            height=Math.clamp((67.7-getY())*.08,-.04,.04);
        }
        double speed=present()?.012+.19*Math.pow(1-escape/120.,2):.009;
        var step=course.scale(speed).add(0,height,0);
        if (!ShimmerMoteColony.air(w,getBoundingBox().expandTowards(step),this)) {
            course=course.yRot(2.13f);
            return;
        }
        move(MoverType.SELF,step);
    }
}
