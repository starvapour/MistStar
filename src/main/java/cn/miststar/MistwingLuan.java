package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class MistwingLuan extends FlyingMob {
    static final String ID="mistwing_luan",DROP=ID+"_tail_feather";
    static final int FLYING=0,BRUSH=1,TEND=2;
    private static final String CREDIT="miststar:luan_credit";
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(MistwingLuan.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WILD=SynchedEntityData.defineId(MistwingLuan.class,EntityDataSerializers.BOOLEAN);
    static DeferredHolder<EntityType<?>, EntityType<MistwingLuan>> TYPE;
    private int rest,contact,escape,approach;
    private Vec3 course=Vec3.ZERO;
    private double height;
    private LivingEntity patient;
    static void register() {
        TYPE=Wildlife.animal(ID,MistwingLuan::new,1.5625f,.6875f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.24));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    MistwingLuan(EntityType<? extends MistwingLuan> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,FLYING);
        b.define(WILD,false);
    }
    int mode() { return entityData.get(MODE); }
    boolean wild() { return entityData.get(WILD); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(MODE,form); }
    @Override public int getMaxSpawnClusterSize() { return 2; }
    @Override public boolean removeWhenFarAway(double distance) { return true; }
    static boolean habitat(EntityType<MistwingLuan> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1))) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return w.getBiome(p).is(Ghostface.HOME) && p.getY()>=w.getSeaLevel() && p.getY()<=h+18
                && w.getEntitiesOfClass(MistwingLuan.class,new AABB(p).inflate(48),Entity::isAlive).size()<3;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData group) {
        var data=super.finalizeSpawn(w,d,reason,group);
        entityData.set(WILD,reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION);
        return data;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("WildHealer",wild());
        tag.putInt("CareRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(WILD,tag.getBoolean("WildHealer"));
        rest=tag.getInt("CareRest");
    }
    @Override public void die(DamageSource source) {
        if (!level().isClientSide && !dead && source.getEntity() instanceof LivingEntity killer && killer!=this) {
            killer.addEffect(new MobEffectInstance(Conditions.outcast(),6000),this);
            killer.getPersistentData().remove(CREDIT);
        }
        super.die(source);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            if (source.getEntity() instanceof LivingEntity attacker && attacker!=this) {
                var current=attacker.getEffect(Conditions.outcast());
                if (current==null || current.getDuration()<1200)
                    attacker.addEffect(new MobEffectInstance(Conditions.outcast(),1200),this);
                attacker.getPersistentData().remove(CREDIT);
            }
            stopCare(120);
            escape=45;
            var from=source.getSourcePosition();
            if (from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
        }
        return true;
    }
    static boolean prepaid(Player p) { return p.getPersistentData().getBoolean(CREDIT); }
    private static boolean remedy(ItemStack stack) {
        return stack.is(Wildlife.get(Ghostface.SAP)) || stack.is(Wildlife.get(Ghostface.BARK))
                || stack.is(Wildlife.get(Ghostface.ROOT)) || stack.is(Wildlife.get(FruitMimicBug.MEAT));
    }
    private static boolean injured(LivingEntity e) {
        return e.getHealth()<e.getMaxHealth() || e.hasEffect(MobEffects.POISON) || e instanceof PrismDancer d && d.sick();
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        ItemStack held=player.getItemInHand(hand);
        if (!wild() || isLeashed() || !remedy(held) || player.hasEffect(Conditions.outcast()) || player.isSpectator())
            return super.mobInteract(player,hand);
        if (!level().isClientSide && !prepaid(player) && distanceToSqr(player)<=16 && hasLineOfSight(player)) {
            held.consume(1,player);
            player.getPersistentData().putBoolean(CREDIT,true);
            playSound(SoundEvents.PARROT_AMBIENT,.5f,1.34f);
            if (patient==null && rest==0 && injured(player)) patient=player;
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private boolean eligible(LivingEntity other) {
        if (!other.isAlive() || other.isRemoved() || other.level()!=level() || other.isSpectator() || other.hasEffect(Conditions.outcast())) return false;
        if (other instanceof Player p) return prepaid(p) && injured(p);
        return other instanceof PrismDancer dancer && dancer.sick() || other instanceof Wildlife.Sunback && injured(other);
    }
    void seek(ServerLevel w) {
        if (!wild() || rest>0 || patient!=null || isLeashed()) return;
        double nearest=14*14;
        for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(14),this::eligible)) {
            double d=distanceToSqr(e);
            if (d<nearest && hasLineOfSight(e)) {
                patient=e;
                nearest=d;
            }
        }
    }
    private void stopCare(int delay) {
        patient=null;
        contact=approach=0;
        rest=delay;
        entityData.set(MODE,FLYING);
    }
    private void treat() {
        if (patient instanceof Player player) {
            player.getPersistentData().remove(CREDIT);
            Wildlife.award(player,"white_wing_doctor");
        }
        if (patient instanceof PrismDancer dancer) dancer.recover();
        patient.removeEffect(MobEffects.POISON);
        patient.heal(6);
        playSound(SoundEvents.PARROT_AMBIENT,.6f,1.47f);
        stopCare(300);
    }
    // 旭日兽背部为落脚点，飞行病患和玩家从侧面接触
    private Vec3 visit() {
        if (!wild() || isLeashed() || !eligible(patient) || distanceToSqr(patient)>18*18 || !hasLineOfSight(patient) || ++approach>150) {
            stopCare(30);
            return Vec3.ZERO;
        }
        Vec3 goal=patient.position().add(0,patient.getBbHeight(),0);
        if (!(patient instanceof Wildlife.Sunback)) {
            var away=position().subtract(patient.position()).multiply(1,0,1).normalize();
            if (away.horizontalDistanceSqr()<.01) away=new Vec3(1,0,0);
            goal=patient.position().add(0,patient.getBbHeight()*.52,0).add(away.scale(patient.getBbWidth()*.5+.42));
        }
        var delta=goal.subtract(position());
        if (delta.lengthSqr()>.09) {
            contact=0;
            entityData.set(MODE,FLYING);
            return delta.normalize().scale(Math.min(.42,delta.length()));
        }
        if (!(patient instanceof Wildlife.Sunback)) {
            var toward=patient.position().subtract(position());
            setYRot(90+(float)Math.toDegrees(Math.atan2(-toward.x,toward.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        if (patient instanceof PrismDancer dancer) dancer.pauseForCare();
        entityData.set(MODE,patient instanceof Wildlife.Sunback?TEND:BRUSH);
        if (++contact>=24) treat();
        return delta;
    }
    boolean fly(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        if (box.maxY>=level().getMaxBuildHeight() || box.minY<level().getMinBuildHeight()
                || !level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level().noCollision(this,box) || !isInWater() && level().containsAnyLiquid(box)) return false;
        if (v.horizontalDistanceSqr()>.0001 && mode()!=BRUSH) {
            course=v.multiply(1,0,1).normalize();
            setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        move(MoverType.SELF,v);
        return true;
    }
    @Override protected void pushEntities() { if (patient==null) super.pushEntities(); }
    @Override public boolean isPushable() { return mode()==FLYING; }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        int age=tickCount+getId();
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        if (rest>0) rest--;
        if (age%16==0) seek(w);
        Vec3 v;
        if (patient!=null) v=visit();
        else if (escape>0) {
            escape--;
            v=course.scale(.34).add(0,.17,0);
        } else {
            if (height==0 || age%36==0) {
                course=course.yRot((random.nextFloat()-.5f)*2.32f);
                var ahead=BlockPos.containing(position().add(course.scale(10)));
                if (w.getBiome(blockPosition()).is(Ghostface.HOME) && w.hasChunkAt(ahead) && !w.getBiome(ahead).is(Ghostface.HOME))
                    course=course.reverse();
                int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,getBlockX(),getBlockZ());
                height=h+2+random.nextInt(4);
            }
            v=course.scale(.15).add(0,Math.clamp((height-getY())*.091,-.18,.18),0);
        }
        if (isInWater()) v=new Vec3(0,.19,0);
        if (!fly(v)) {
            if (patient!=null) stopCare(30);
            course=course.yRot(2.18f);
            if (!fly(course.scale(.2))) fly(new Vec3(0,.16,0));
        }
    }
}
