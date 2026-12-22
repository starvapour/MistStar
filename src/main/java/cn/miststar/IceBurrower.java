package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class IceBurrower extends PathfinderMob {
    static final String ID="ice_burrower",DROP=ID+"_secretion";
    private static final ResourceLocation SEA=ResourceLocation.parse("miststar:polar_sea");
    static final byte FREE=0,HIDDEN=1,SHADOW=2,EXPOSED=3,RETREAT=4;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(IceBurrower.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Direction> FACE=SynchedEntityData.defineId(IceBurrower.class,EntityDataSerializers.DIRECTION);
    private static final Direction[] FACES={Direction.UP,Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST};
    private int since,rest,quiet;
    private LivingEntity prey;
    private BlockPos den,next;
    private Vec3 swim=Vec3.ZERO;

    IceBurrower(EntityType<? extends IceBurrower> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,FREE);
        b.define(FACE,Direction.UP);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==STATE) since=tickCount;
    }
    byte state() { return entityData.get(STATE); }
    Direction face() { return entityData.get(FACE); }
    int age() { return tickCount-since; }
    private void enter(byte s) { entityData.set(STATE,s); }
    @Override public boolean canFreeze() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return null; }
    @Override protected SoundEvent getDeathSound() { return null; }
    @Override public boolean isPushable() { return state()==FREE && super.isPushable(); }
    @Override public boolean isInWall() { return state()==FREE && !ice(level(),blockPosition()) && super.isInWall(); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Repose",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.max(0,tag.getInt("Repose"));
    }

    private static boolean ice(LevelReader w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        var s=w.getBlockState(p);
        return s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE) || s.is(Blocks.BLUE_ICE);
    }
    static boolean habitat(EntityType<IceBurrower> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return ice(w,p.below()) && w.getBiome(p).is(SEA) && w.getFluidState(p).isEmpty()
                && w.getBlockState(p).getCollisionShape(w,p).isEmpty()
                && w.getEntitiesOfClass(IceBurrower.class,new AABB(p).inflate(32),Entity::isAlive).size()<2;
    }
    private boolean passage(BlockPos p) {
        if (!level().hasChunkAt(p) || !level().getWorldBorder().isWithinBounds(p)) return false;
        var s=level().getBlockState(p);
        return s.isAir() || s.is(Blocks.SNOW) && s.getCollisionShape(level(),p).isEmpty();
    }
    private static Vec3 center(BlockPos p) { return Vec3.atCenterOf(p).add(0,-.12,0); }
    private boolean toward(Vec3 end,double speed) {
        var v=end.subtract(position());
        boolean done=v.lengthSqr()<=speed*speed;
        var to=done?end:position().add(v.normalize().scale(speed));
        if (v.horizontalDistanceSqr()>.0001 && state()==HIDDEN)
            yHeadRot=yBodyRot=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        setPos(to.x,to.y,to.z);
        return done;
    }
    @Override public void travel(Vec3 input) {
        if (state()!=FREE) {
            setDeltaMovement(Vec3.ZERO);
            fallDistance=0;
        } else if (isInWater()) {
            move(MoverType.SELF,getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(.91));
        } else super.travel(input);
    }
    private void seekIce() {
        var p=blockPosition();
        if (ice(level(),p)) den=p;
        else if (ice(level(),p.below())) den=p.below();
        else {
            for (var f:FACES) if (ice(level(),p.relative(f))) { den=p.relative(f); break; }
        }
        if (den!=null) {
            next=null;
            enter(HIDDEN);
            return;
        }
        if (isInWater()) {
            if (tickCount%24==1 || horizontalCollision)
                swim=new Vec3(random.nextDouble()-.5,random.nextDouble()-.32,random.nextDouble()-.5).normalize().scale(.067);
            setDeltaMovement(swim);
            yHeadRot=yBodyRot=(float)Math.toDegrees(Math.atan2(-swim.x,swim.z));
        }
    }
    private boolean available(LivingEntity e) {
        return e!=null && e.isAlive() && e.level()==level() && !e.isSpectator() && e.isAttackable()
                && !(e instanceof IceBurrower) && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)
                && (!(e instanceof Player p) || !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL);
    }
    private boolean vibrates(LivingEntity e) {
        return available(e) && e.onGround() && !e.isSteppingCarefully() && !e.isPassenger()
                && (e.getKnownMovement().horizontalDistanceSqr()>.0004 || e.walkDist>e.walkDistO+.006f);
    }
    private boolean inReach(LivingEntity e,Direction f) {
        var outside=den.relative(f);
        return passage(outside) && e.getBoundingBox().intersects(new AABB(outside).deflate(.06,0,.06))
                && e.position().distanceToSqr(Vec3.atBottomCenterOf(outside))<1.18;
    }
    // Only move between face-adjacent cells of real ice. No fluid updates or tunnel blocks.
    private BlockPos step(Vec3 goal) {
        double best=Vec3.atCenterOf(den).distanceToSqr(goal);
        BlockPos result=null;
        for (var f:Direction.values()) {
            var p=den.relative(f);
            double d=Vec3.atCenterOf(p).distanceToSqr(goal);
            if (d<best && ice(level(),p) && level().getWorldBorder().isWithinBounds(p)) {
                best=d;
                result=p;
            }
        }
        return result;
    }
    private void retreat(int cooldown) {
        prey=null;
        next=null;
        rest=cooldown;
        if (den!=null) enter(RETREAT);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (source.getDirectEntity() instanceof LivingEntity e && e.getMainHandItem().is(ItemTags.SWORDS))
            amount*=.58f;
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel w) {
            retreat(140);
            for (var other:w.getEntitiesOfClass(IceBurrower.class,getBoundingBox().inflate(12),e->e!=this && e.state()==HIDDEN))
                if (other.den!=null && linked(w,other.den)) other.retreat(80);
        }
        return true;
    }
    private boolean linked(ServerLevel w,BlockPos end) {
        if (den==null) return false;
        var v=Vec3.atCenterOf(den);
        var dir=Vec3.atCenterOf(end).subtract(v);
        int steps=(int)Math.ceil(dir.length()*2);
        for (int i=1;i<steps;i++) if (!ice(w,BlockPos.containing(v.add(dir.scale((double)i/steps))))) return false;
        return true;
    }
    private void spray(ServerLevel w) {
        var v=Vec3.atCenterOf(den).relative(face(),.55);
        w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,w.getBlockState(den)),v.x,v.y,v.z,9,.11,.08,.11,.055);
    }
    private void ambush(ServerLevel w) {
        var f=face();
        if (!passage(den.relative(f))) { retreat(50); return; }
        if (state()==SHADOW) {
            if (age()==7) spray(w);
            if (age()<16) return;
            enter(EXPOSED);
            spray(w);
        }
        toward(center(den).relative(f,.72),.25);
        if (age()==3 && available(prey)) {
            if (inReach(prey,f)) {
                if (doHurtTarget(prey)) FieldEffects.ambush(prey,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,65,2));
            } else if (prey instanceof Player player && distanceToSqr(player)<36) Wildlife.award(player,"thin_ice");
        }
        if (age()>=17) {
            spray(w);
            retreat(112);
        }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if (rest>0) rest--;
        if (den==null || !ice(w,den)) {
            den=next=null;
            prey=null;
            enter(FREE);
            seekIce();
            return;
        }
        if (state()==SHADOW || state()==EXPOSED) { ambush(w); return; }
        if (next!=null && !ice(w,next)) next=null;
        if (!toward(center(next!=null?next:den),state()==RETREAT?.22:.136)) return;
        if (next!=null) { den=next; next=null; }
        if (state()==RETREAT) {
            if (age()<20) {
                var back=den.relative(face().getOpposite());
                if (ice(w,back)) next=back;
                else next=step(Vec3.atCenterOf(den).relative(getId()%2==0?Direction.NORTH:Direction.SOUTH,3));
                if (next!=null) return;
            }
            enter(HIDDEN);
        }
        if (rest>0) return;
        if (--quiet<=0) {
            quiet=6;
            var animal=w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(5,2,5),this::vibrates).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (animal!=null) { prey=animal; quiet=8; }
            else prey=null;
        }
        if (available(prey) && !prey.isSteppingCarefully()) {
            for (var f:FACES) if (inReach(prey,f)) {
                entityData.set(FACE,f);
                yHeadRot=yBodyRot=f==Direction.UP?yBodyRot:f.toYRot();
                enter(SHADOW);
                return;
            }
            next=step(prey.position());
        } else if (tickCount%65==0) {
            next=step(position().relative(Direction.getRandom(random),3));
        }
    }
}
