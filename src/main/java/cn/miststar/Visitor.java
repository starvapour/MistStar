package cn.miststar;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Visitor extends PathfinderMob {
    static final String HAKUN="hakun_sky_drifter",CHAKA="chaka_creature",HOUND="shifting_hound",DEMON="celestial_demon";
    static final Map<String,DeferredHolder<EntityType<?>, EntityType<Visitor>>> TYPES=new LinkedHashMap<>();
    private final String species;
    private int course,cooldown,warning;
    private Vec3 heading=Vec3.ZERO;

    private static final EntityDataAccessor<Long> VAPOR=SynchedEntityData.defineId(Visitor.class,EntityDataSerializers.LONG);

    long vapor() { return entityData.get(VAPOR); }

    private void measureRun(double x,double z) {
        double dx=getX()-x,dz=getZ()-z;
        var target=getTarget();
        boolean chasing=target!=null && target.isAlive() && warning==0 && cooldown==0 && !isNoAi();
        double toward=chasing?dx*(target.getX()-x)+dz*(target.getZ()-z):0;
        boolean air=isAlive() && !isPassenger() && !isInWaterOrBubble() && !isInLava();
        long state=AnimalAccentPose.transition(vapor(),level().getGameTime(),air,chasing,dx,dz,toward);
        if (state!=vapor()) entityData.set(VAPOR,state);
    }

    static void register() {
        add(HAKUN,1.4f,.9f,24,4,.18);
        add(CHAKA,.55f,.7f,8,0,.32);
        add(HOUND,1.6f,1.3f,32,6,.28);
        add(DEMON,1.7f,1.5f,48,0,.14);
    }

    private static void add(String id,float width,float height,double health,double damage,double speed) {
        TYPES.put(id,Wildlife.animal(id,(type,w)->new Visitor(type,w,id),width,height,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,health).add(Attributes.ATTACK_DAMAGE,damage)
                .add(Attributes.ARMOR,id.equals(DEMON)?8:0).add(Attributes.MOVEMENT_SPEED,speed)));
        Wildlife.item(material(id),()->new Item(new Item.Properties()));
    }

    static String material(String id) {
        return switch (id) {
            case HAKUN -> "hakun_sky_drifter_fin";
            case CHAKA -> "chaka_creature_ear_plume";
            case HOUND -> "shifting_hound_photoscale";
            case DEMON -> "celestial_demon_carapace_strip";
            default -> throw new IllegalArgumentException(id);
        };
    }

    private Visitor(EntityType<? extends Visitor> type,Level w,String id) {
        super(type,w);
        species=id;
        if (id.equals(HAKUN) || id.equals(DEMON)) {
            setNoGravity(true);
            return;
        }
        goalSelector.addGoal(0,new FloatGoal(this));
        if (id.equals(CHAKA)) {
            // Sample the visible anatomy only, without inferring elapsed time on Xi
            entityData.set(CHAKA_JOINTS,!w.isClientSide && random.nextBoolean()?(byte)4:(byte)2);
            goalSelector.addGoal(1,new PanicGoal(this,1.6));
            goalSelector.addGoal(2,new AvoidEntityGoal<>(this,Player.class,4,1.15,1.45));
        }
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.8) {
            @Override public boolean canUse() { return getTarget()==null && super.canUse(); }
            @Override public boolean canContinueToUse() { return getTarget()==null && super.canContinueToUse(); }
        });
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }

    String species() { return species; }

    private static final EntityDataAccessor<Byte> CHAKA_JOINTS=SynchedEntityData.defineId(Visitor.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> WEB_OPEN=SynchedEntityData.defineId(Visitor.class,EntityDataSerializers.BOOLEAN);
    private float web,webOld;

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VAPOR,0L);
        b.define(CHAKA_JOINTS,(byte)0);
        b.define(WEB_OPEN,false);
    }
    int joints() { return entityData.get(CHAKA_JOINTS); }
    boolean deployed() { return entityData.get(WEB_OPEN); }
    float spread(float partial) { return Mth.lerp(partial,webOld,web); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (CHAKA.equals(species)) tag.putByte("ChakaJoints",(byte)joints());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (CHAKA.equals(species) && tag.contains("ChakaJoints"))
            entityData.set(CHAKA_JOINTS,tag.getByte("ChakaJoints")==4?(byte)4:(byte)2);
    }
    @Override public void tick() {
        super.tick();
        if (!CHAKA.equals(species)) return;
        if (level().isClientSide) {
            webOld=web;
            web=Mth.approach(web,deployed()?1:0,.25f);
        } else if (deployed() && (!canSpread() || onGround())) entityData.set(WEB_OPEN,false);
    }
    private boolean canSpread() {
        return isEffectiveAi() && isAlive() && !isInWaterOrBubble() && !isInLava() && !isPassenger()
                && !isNoGravity() && !hasEffect(MobEffects.LEVITATION) && !hasEffect(MobEffects.SLOW_FALLING);
    }
    // An approaching runner can startle a Chaka on the open centre of the island
    boolean boundOnIsland() {
        if (!CHAKA.equals(species) || cooldown>0 || !onGround() || !canSpread()
                || level().dimension()!=Cocoon.KEY || Math.abs(getY()-67)>.01 || getX()*getX()+getZ()*getZ()>21.9*21.9) return false;
        var w=level();
        var runner=w.getNearestPlayer(getX(),getY(),getZ(),5,true);
        if (runner==null || !runner.isSprinting() || !hasLineOfSight(runner)) return false;
        var away=position().subtract(runner.position()).multiply(1,0,1).normalize();
        if (away.lengthSqr()<.5 || runner.getLookAngle().dot(away)<.55) return false;
        var path=getBoundingBox().expandTowards(away.scale(5).add(0,3,0));
        if (!w.hasChunksAt(BlockPos.containing(path.minX,path.minY,path.minZ),BlockPos.containing(path.maxX,path.maxY,path.maxZ))
                || !w.noCollision(this,path) || w.containsAnyLiquid(path)) return false;
        getNavigation().stop();
        cooldown=120;
        setOnGround(false);
        setDeltaMovement(away.scale(.18).add(0,.66,0));
        return true;
    }
    // Only flee across a clear outer lip with room to drop below the shell
    boolean leaveRim() {
        if (!CHAKA.equals(species) || !onGround() || !canSpread()) return false;
        var w=level();
        var lip=getOnPos();
        if (!w.getBlockState(lip).is(Shore.block(Highforest.ID+"_rim"))) return false;
        LivingEntity threat=w.getNearestPlayer(getX(),getY(),getZ(),4,true);
        if (threat!=null && !hasLineOfSight(threat)) threat=null;
        for (var h:w.getEntitiesOfClass(Visitor.class,getBoundingBox().inflate(5),
                v->HOUND.equals(v.species) && v.isAlive() && hasLineOfSight(v))) {
            if (threat==null || distanceToSqr(h)<distanceToSqr(threat)) threat=h;
        }
        if (threat==null) return false;
        var away=position().subtract(threat.position()).multiply(1,0,1).normalize();
        for (var side:Direction.Plane.HORIZONTAL) {
            var dir=Vec3.atLowerCornerOf(side.getNormal());
            var edge=lip.relative(side);
            if (away.dot(dir)<.56 || !w.hasChunksAt(edge.offset(-1,0,-1),edge.offset(1,0,1))) continue;
            if (!w.isEmptyBlock(edge) || !w.isEmptyBlock(edge.below()) || !w.isEmptyBlock(edge.below(2))
                    || !w.noCollision(this,getBoundingBox().expandTowards(dir.scale(1.45).add(0,.46,0)))) continue;
            getNavigation().stop();
            setOnGround(false);
            setDeltaMovement(dir.scale(.35).add(0,.18,0));
            return true;
        }
        return false;
    }
    // Slow a real descent without turning off gravity or adding a status effect
    private boolean glide() {
        var v=getDeltaMovement();
        if (!canSpread() || onGround() || v.y>=-.06 || (!deployed() && fallDistance<1.12f)) return false;
        var course=v.horizontalDistanceSqr()>.0009?v.multiply(1,0,1).normalize():Vec3.directionFromRotation(0,getYRot());
        var push=course.scale(Mth.clamp(v.horizontalDistance(),.205,.32));
        var next=BlockPos.containing(position().add(push));
        if (horizontalCollision || !level().hasChunkAt(next)
                || (level().dimension()==Cocoon.KEY && !Cocoon.island(next.getX(),next.getZ()))) push=Vec3.ZERO;
        if (push.lengthSqr()>.001) {
            setYRot((float)Math.toDegrees(Math.atan2(-push.x,push.z)));
            yHeadRot=yBodyRot=getYRot();
        }
        fallDistance=0;
        setDeltaMovement(push.x,Math.max(-.146,v.y),push.z);
        return true;
    }

    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && super.checkSpawnRules(w,reason);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            if (species.equals(DEMON)) course=0;
            else if (!species.equals(CHAKA) && source.getEntity() instanceof LivingEntity foe && canAttack(foe)
                    && !(foe instanceof Visitor v && v.species.equals(CHAKA))) challenge(foe);
        }
        return true;
    }

    private void challenge(LivingEntity foe) {
        if (getTarget()==foe) return;
        setTarget(foe);
        warning=24;
        getNavigation().stop();
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (cooldown>0) cooldown--;
        if (!species.equals(HOUND) && !species.equals(HAKUN)) return;
        boolean hunter=species.equals(HOUND);
        var foe=getTarget();
        if (foe!=null && (foe.level()!=level() || !canAttack(foe) || distanceToSqr(foe)>100 || !hasLineOfSight(foe))) {
            setTarget(null);
            foe=null;
        }
        // 哈昆只驱赶挡路者，流形獚先以鳞片警告靠近的陌生者
        if (foe==null && cooldown==0 && tickCount%5==0) {
            var p=level().getNearestPlayer(getX(),getY(),getZ(),hunter?6:3,true);
            if (p!=null && canAttack(p) && hasLineOfSight(p)
                    && (hunter || heading.normalize().dot(p.getBoundingBox().getCenter().subtract(position()).normalize())>.75))
                challenge(p);
        }
        if (foe==null || cooldown>0) return;
        if (hunter) {
            getLookControl().setLookAt(foe,35,30);
            if (warning>0) {
                if (warning--%6==0) playSound(SoundEvents.AMETHYST_BLOCK_HIT,.65f,1.6f);
                if (distanceToSqr(foe)>49) setTarget(null);
                else if (warning==0 && onGround()) {
                    var dash=foe.position().subtract(position()).multiply(1,0,1).normalize();
                    setDeltaMovement(dash.scale(.65).add(0,.18,0));
                }
                return;
            }
            if (tickCount%5==0) getNavigation().moveTo(foe,1.55);
        }
        if (getBoundingBox().inflate(.65).intersects(foe.getBoundingBox())) {
            doHurtTarget(foe);
            cooldown=hunter?45:70;
            getNavigation().stop();
            setTarget(null);
            course=0;
        }
    }

    @Override public void travel(Vec3 input) {
        if (CHAKA.equals(species) && !level().isClientSide) {
            boolean leap=onGround() && (tickCount&3)==0 && (boundOnIsland() || leaveRim());
            boolean open=glide();
            entityData.set(WEB_OPEN,open);
            super.travel(open || leap?Vec3.ZERO:input);
            if (open && (onGround() || !canSpread())) entityData.set(WEB_OPEN,false);
            return;
        }
        if (!species.equals(DEMON) && !species.equals(HAKUN)) {
            double x=getX(),z=getZ();
            super.travel(input);
            if (species.equals(HOUND) && !level().isClientSide) measureRun(x,z);
            return;
        }
        if (!isEffectiveAi()) return;
        boolean demon=species.equals(DEMON);
        // 天魔喷气改向后直线滑行，哈昆用短鳍游弋并随气囊升降
        if (--course<=0 || horizontalCollision || verticalCollision) {
            course=demon?90:125;
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360).scale(demon?.085:.13);
            if (demon && level() instanceof ServerLevel w) {
                // 借蹬跳接近观察者，保持原文中的无害接触
                var observer=w.getNearestPlayer(getX(),getY(),getZ(),7,true);
                if (observer!=null && hasLineOfSight(observer)) {
                    heading=observer.position().subtract(position()).multiply(1,0,1).normalize().scale(.19);
                    course=36;
                }
                w.sendParticles(ParticleTypes.CLOUD,getX(),getY(.5),getZ(),4,.12,.1,.12,.035);
            }
        }
        if (!demon) heading=heading.yRot(.037f);
        var foe=getTarget();
        double lift=!level().isEmptyBlock(blockPosition().below(2))?.09:
                level().isEmptyBlock(blockPosition().below(5))?-.09:demon?0:.03*Math.sin(tickCount*.065);
        var velocity=foe==null?heading.add(0,lift,0):foe.getBoundingBox().getCenter()
                .subtract(getBoundingBox().getCenter()).normalize().scale(.2);
        // 预判岛岸并折返，保留星海对活体的正常处理
        var next=BlockPos.containing(position().add(velocity.scale(15)));
        if (level().dimension()==Cocoon.KEY && !Cocoon.island(next.getX(),next.getZ())) {
            heading=new Vec3(-getX(),0,-getZ()).normalize().scale(.13);
            velocity=heading.add(0,lift,0);
            setTarget(null);
        }
        if (!level().hasChunkAt(BlockPos.containing(position().add(velocity)))) velocity=Vec3.ZERO;
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)),9));
        yHeadRot=yBodyRot=getYRot();
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }
}
