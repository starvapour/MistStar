package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class PrismaticReefShark extends WaterAnimal {
    static final String ID="prismatic_reef_shark", DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<PrismaticReefShark>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(PrismaticReefShark.class,EntityDataSerializers.BYTE);
    static final byte PATROL=0, CIRCLE=1, STRIKE=2;
    private Vec3 course=Vec3.ZERO;
    private LivingEntity quarry;
    private ItemEntity offering;
    private int hesitate,burst,rest;
    static void register() {
        TYPE=Wildlife.animal(ID,PrismaticReefShark::new,2.86f,1.13f,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,22).add(Attributes.ATTACK_DAMAGE,5));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    PrismaticReefShark(EntityType<? extends PrismaticReefShark> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,PATROL);
    }
    byte mode() { return entityData.get(MODE); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(MODE,form==1?STRIKE:CIRCLE); }
    @Override public int getMaxSpawnClusterSize() { return 4; }
    static boolean habitat(EntityType<PrismaticReefShark> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,1,1)))
            if (!w.hasChunkAt(q) || !w.isWaterAt(q) || !w.getBlockState(q).getCollisionShape(w,q).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return (w.getBiome(p).is(DrapeWorm.ABYSS) || w.getBiome(p).is(SHELF))
                && w.getSeaLevel()-p.getY()>=4 && w.isWaterAt(p.below(2))
                && w.getEntitiesOfClass(PrismaticReefShark.class,new AABB(p).inflate(28),Entity::isAlive).size()<6;
    }
    boolean eligible(LivingEntity e) {
        if (e==this || !e.isAlive() || e.level()!=level() || !e.isInWater() || e.isPassenger() || e.isSpectator()) return false;
        if (e instanceof Player player)
            return !player.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL && MiststarAggro.allows(this,player);
        if (!(e instanceof Mob m) || m.isLeashed() || m.hasCustomName() || m.isPersistenceRequired()) return false;
        if (DayNightEcology.active(level()) && !(m instanceof LanxingNpc)
                && (m.hasEffect(SkyReaper.scent()) || m.hasEffect(HookedVine.roots()))) return true;
        if (e instanceof PrismaticReefShark) return e.getHealth()<=e.getMaxHealth()*.2f;
        return e instanceof AbstractFish f && !f.fromBucket() || e instanceof SandFilter;
    }
    private boolean food(ItemEntity e) {
        return e.isAlive() && e.isInWater() && e.getOwner() instanceof Player && e.getItem().is(Wildlife.get(Baitfish.DROP))
                && !e.getItem().has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }
    private void release(int wait) {
        quarry=null;
        offering=null;
        burst=0;
        rest=wait;
        course=getLookAngle().reverse();
        entityData.set(MODE,PATROL);
    }
    private java.util.List<PrismaticReefShark> school() {
        return level().getEntitiesOfClass(PrismaticReefShark.class,getBoundingBox().inflate(12),
                other->other!=this && other.isAlive() && other.isInWater() && hasLineOfSight(other));
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (level() instanceof ServerLevel && amount>=6) {
            release(60);
            for (var shark:school()) {
                shark.release(25);
                shark.course=shark.position().subtract(position()).normalize();
            }
        }
        return true;
    }
    void sense() {
        if (rest>0 || burst>0) return;
        var area=getBoundingBox().inflate(12);
        for (var bait:level().getEntitiesOfClass(ItemEntity.class,area,this::food)) {
            if (!hasLineOfSight(bait)) continue;
            for (var peer:school()) peer.release(120);
            quarry=null;
            offering=bait;
            entityData.set(MODE,PATROL);
            return;
        }
        if (quarry!=null && eligible(quarry) && distanceToSqr(quarry)<=reach(quarry) && hasLineOfSight(quarry)) return;
        quarry=null;
        double best=Double.MAX_VALUE;
        for (var prey:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(20),this::eligible)) {
            double d=distanceToSqr(prey);
            boolean blood=prey.getHealth()<prey.getMaxHealth();
            if (d>(blood?400:64) || !hasLineOfSight(prey)) continue;
            double score=d-(prey instanceof PrismaticReefShark?800:blood?420:0);
            if (score<best) { quarry=prey; best=score; }
        }
        if (quarry==null) {
            entityData.set(MODE,PATROL);
            for (var peer:school()) if (peer.getId()<getId() && distanceToSqr(peer)>16) {
                course=peer.position().subtract(position()).normalize();
                break;
            }
            return;
        }
        signal(quarry);
        for (var peer:school()) if (peer.rest==0 && peer.quarry==null && peer.offering==null && peer.eligible(quarry)
                && peer.hasLineOfSight(quarry) && peer.distanceToSqr(quarry)<324) peer.signal(quarry);
    }
    private int reach(LivingEntity e) {
        return DayNightEcology.active(level()) && e.hasEffect(SkyReaper.scent())?576:400;
    }
    boolean follow(LivingEntity e) {
        if (rest>0 || offering!=null) return true;
        if (!eligible(e)) return false;
        if (quarry!=e) signal(e);
        return true;
    }
    private void signal(LivingEntity e) {
        quarry=e;
        hesitate=(e.getHealth()<e.getMaxHealth()?14:44)+Math.floorMod(getId(),12);
        entityData.set(MODE,CIRCLE);
    }
    private boolean clear(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        return level().hasChunkAt(BlockPos.containing(box.minX,box.minY,box.minZ))
                && level().hasChunkAt(BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && level().isWaterAt(BlockPos.containing(position().add(v)))
                && !level().getBlockCollisions(this,box).iterator().hasNext();
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) {
            if (!isInWater() && level() instanceof ServerLevel && (quarry!=null || offering!=null)) release(30);
            super.travel(input);
            return;
        }
        if (rest>0) rest--;
        if (offering==null && (tickCount+getId())%12==0) sense();
        if (offering!=null) {
            if (!food(offering) || !hasLineOfSight(offering) || distanceToSqr(offering)>225) release(55);
            else {
                course=offering.position().subtract(position()).normalize();
                if (distanceToSqr(offering)<2.56) {
                    if (offering.getOwner() instanceof Player owner) Wildlife.award(owner,"part_the_pack");
                    offering.getItem().shrink(1);
                    if (offering.getItem().isEmpty()) offering.discard();
                    release(160);
                }
            }
        } else if (quarry!=null) {
            if (!eligible(quarry) || distanceToSqr(quarry)>reach(quarry) || !hasLineOfSight(quarry)) release(20);
            else {
                var d=quarry.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
                if (burst==0) {
                    if (hesitate>0) hesitate--;
                    if (hesitate==0 && d.lengthSqr()<36) {
                        burst=21;
                        entityData.set(MODE,STRIKE);
                    } else {
                        var side=new Vec3(-d.z,0,d.x).normalize().scale((getId()&1)==0?1:-1);
                        course=side.add(d.normalize().scale((d.length()-3.6)*.7)).normalize();
                    }
                }
                if (burst>0) {
                    course=d.normalize();
                    if (d.lengthSqr()<2.56 && getLookAngle().dot(course)>.42) {
                        quarry.hurt(damageSources().mobAttack(this),CombatTiers.damage(this));
                        release(55);
                    } else if (--burst==0) release(28);
                }
            }
        } else if (course.lengthSqr()<.01 || (tickCount+getId())%83==0)
            course=Vec3.directionFromRotation(random.nextFloat()*35-17,random.nextFloat()*360);
        var v=getDeltaMovement().lerp(course.scale(burst>0?.39:offering!=null?.21:.106),burst>0?.55:.22);
        if (!clear(v)) {
            course=Vec3.directionFromRotation(random.nextFloat()*35-17,getYRot()+130+random.nextFloat()*100);
            v=Vec3.ZERO;
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yHeadRot=yBodyRot=getYRot();
    }
}
