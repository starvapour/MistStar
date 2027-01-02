package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class MirrorSnake extends PathfinderMob {
    static final String ID="mirror_snake", SAMPLE=ID+"_back_film", FRESH="miststar:snake_remains";
    static final byte REST=0,BURIED=1,RAISE=2,SPIN=3,LEAP=4,DAZED=5,FAN=6,RETREAT=7,CLIMB=8;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(MirrorSnake.class,EntityDataSerializers.BYTE);
    private UUID prey;
    private int timer,search,cooldown;
    private Vec3 course=Vec3.ZERO;
    int poseAge;

    MirrorSnake(EntityType<? extends MirrorSnake> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,REST);
    }
    byte mode() { return entityData.get(MODE); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(MODE)) poseAge=tickCount;
    }
    @Override public float getPickRadius() { return .22f; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2); }
    static boolean habitat(EntityType<MirrorSnake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        return SaltFlat.habitat(w,p,true);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel level
                && !level.getEntitiesOfClass(MirrorSnake.class,getBoundingBox().inflate(22),Entity::isAlive).isEmpty()) return false;
        return super.checkSpawnRules(w,reason);
    }
    @SubscribeEvent
    public static void remains(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof MirrorSnake snake)) return;
        for (var item:e.getDrops()) if (item.getItem().is(Wildlife.get(SAMPLE)))
            item.getPersistentData().putLong(FRESH,snake.level().getGameTime()+300);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Rest",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        cooldown=Math.clamp(tag.getInt("Rest"),0,160);
    }
    private void change(byte mode,int time) {
        entityData.set(MODE,mode);
        timer=time;
    }
    private void face(Vec3 v) {
        if (v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yBodyRot=yHeadRot=getYRot();
    }
    private boolean eligible(Player p) {
        return p!=null && p.isAlive() && !p.isRemoved() && p.level()==level() && !p.isCreative()
                && !p.isSpectator() && level().getDifficulty()!=Difficulty.PEACEFUL
                && distanceToSqr(p)<100 && hasLineOfSight(p);
    }
    private Vec3 toward(Player p) { return p.position().subtract(position()).multiply(1,0,1).normalize(); }
    private void flee(Vec3 from) {
        course=position().subtract(from).multiply(1,0,1).normalize();
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot()+180);
        change(DAZED,14);
        cooldown=160;
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            if (src.getEntity() instanceof Player p) prey=p.getUUID();
            flee(src.getSourcePosition()==null?position():src.getSourcePosition());
        }
        return true;
    }
    private void glare(ServerLevel w,Player target) {
        if (!w.isDay() || LocalWeather.wet(w,blockPosition()) || !w.canSeeSky(blockPosition())) return;
        w.sendParticles(ParticleTypes.END_ROD,getX(),getY()+.32,getZ(),5,.16,.07,.16,.022);
        if (eligible(target) && distanceToSqr(target)<36
                && target.getLookAngle().dot(getEyePosition().subtract(target.getEyePosition()).normalize())>.72)
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,26,0,false,false,true));
    }
    private void moveAlong(Vec3 v) {
        if (!level().hasChunkAt(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
        setDeltaMovement(v.x,getDeltaMovement().y,v.z);
    }
    @Override protected void customServerAiStep() {
        var w=(ServerLevel)level();
        if (cooldown>0) cooldown--;
        if (timer>0) timer--;
        var p=prey==null?null:w.getPlayerByUUID(prey);
        boolean flat=SaltFlat.salt(w,blockPosition().below());
        switch (mode()) {
            case REST,BURIED -> {
                if (--search>0) return;
                search=9+random.nextInt(7);
                if (cooldown==0 && w.getDifficulty()!=Difficulty.PEACEFUL) {
                    var near=w.getNearestPlayer(getX(),getY(),getZ(),5.5,e->e instanceof Player player && eligible(player));
                    if (near!=null) {
                        prey=near.getUUID();
                        course=toward(near);
                        face(course);
                        change(RAISE,14);
                        playSound(SoundEvents.CAT_HISS,.48f,1.25f);
                        if (!flat) glare(w,near);
                        return;
                    }
                }
                if (flat) {
                    change(BURIED,0);
                    moveAlong(Vec3.ZERO);
                } else if (horizontalCollision && !w.canSeeSky(blockPosition())) {
                    change(CLIMB,14);
                    playSound(SoundEvents.GRINDSTONE_USE,.24f,1.7f);
                } else {
                    change(REST,0);
                    course=Vec3.directionFromRotation(0,random.nextInt(360));
                    face(course);
                    moveAlong(course.scale(.15));
                }
            }
            case RAISE,SPIN -> {
                if (!eligible(p)) { flee(position().add(course)); return; }
                if (mode()==SPIN && timer>0 && timer<=15 && DayNightEcology.active(w))
                    ElectricCombat.warn(this,getEyePosition(),timer);
                course=toward(p);
                if (mode()==RAISE) face(course);
                moveAlong(mode()==RAISE && timer>11?course.scale(-.17):Vec3.ZERO);
                if (timer==0 && mode()==RAISE) change(SPIN,20);
                else if (timer==0) {
                    change(LEAP,9);
                    setDeltaMovement(0,Math.clamp((p.getY()-getY())*.14+.23,.16,.44),0);
                    moveAlong(course.scale(.9));
                    playSound(SoundEvents.PLAYER_ATTACK_SWEEP,.42f,1.6f);
                }
            }
            case LEAP -> {
                if (!eligible(p) || horizontalCollision || timer==0) { flee(position().add(course)); return; }
                if (getBoundingBox().inflate(.38,.24,.38).intersects(p.getBoundingBox())) {
                    if (DayNightEcology.active(w))
                        ElectricCombat.strike(this,p,damageSources().mobAttack(this),CombatTiers.damage(this),30);
                    else if (p.hurt(damageSources().mobAttack(this),4))
                        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,30,0,false,false,true));
                    flee(p.position());
                    moveAlong(Vec3.ZERO);
                    return;
                }
                course=course.lerp(toward(p),.06).normalize();
                face(course);
                moveAlong(course.scale(.9));
            }
            case DAZED -> {
                moveAlong(Vec3.ZERO);
                if (timer==0) {
                    change(FAN,12);
                    face(course);
                    setDeltaMovement(0,.25,0);
                    glare(w,p);
                }
            }
            case FAN,RETREAT -> {
                if (horizontalCollision) course=course.yRot(1.7f);
                face(course);
                moveAlong(course.scale(mode()==FAN?.16:.28));
                if (timer==0) {
                    if (mode()==FAN) change(RETREAT,20);
                    else { prey=null; change(flat?BURIED:REST,0); search=1; }
                }
            }
            case CLIMB -> {
                if (timer==0 || !horizontalCollision) { change(REST,0); search=1; }
                else setDeltaMovement(course.x*.09,.14,course.z*.09);
            }
        }
    }
}
