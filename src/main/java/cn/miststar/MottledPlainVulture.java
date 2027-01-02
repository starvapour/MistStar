package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

final class MottledPlainVulture extends FlyingMob {
    static final String ID="mottled_plain_vulture", DROP=ID+"_feather";
    static final float WIDTH=1.76f, HEIGHT=.66f;
    static DeferredHolder<EntityType<?>, EntityType<MottledPlainVulture>> TYPE;
    private static final EntityDataAccessor<Boolean> EATING=SynchedEntityData.defineId(MottledPlainVulture.class,EntityDataSerializers.BOOLEAN);
    private static final TagKey<Item> MEAT=TagKey.create(Registries.ITEM,ResourceLocation.parse("minecraft:meat"));
    private static final ResourceLocation PLAIN=ResourceLocation.parse("miststar:prairie");
    private static final ResourceLocation JUNGLE=ResourceLocation.parse("miststar:gulong_rainforest");
    private Vec3 center,goal,escape;
    private int circle,search,linger,flight,sated,blocked;
    private ItemEntity food;
    private float folded,oldFolded;
    static void register() {
        TYPE=Wildlife.animal(ID,MottledPlainVulture::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.28));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    MottledPlainVulture(EntityType<? extends MottledPlainVulture> t,Level w) {
        super(t,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(EATING,false);
    }
    @Override public int getMaxSpawnClusterSize() { return 4; }
    @Override public boolean removeWhenFarAway(double distance) { return true; }
    @Override public void tick() {
        super.tick();
        oldFolded=folded;
        folded=Mth.approach(folded,eating()?1:0,.14f);
    }
    float folded(float t) { return Mth.lerp(t,oldFolded,folded); }
    boolean eating() { return entityData.get(EATING); }
    boolean fleeing() { return flight>0; }
    static boolean habitat(EntityType<MottledPlainVulture> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1)) || !w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return (w.getBiome(p).is(PLAIN) || w.getBiome(p).is(Habitat.NORTH) || w.getBiome(p).is(JUNGLE)) && w.canSeeSky(p)
                && p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ())<=12
                && w.getEntitiesOfClass(MottledPlainVulture.class,new AABB(p).inflate(32),Entity::isAlive).size()<6;
    }
    private void retreat(Vec3 source) {
        food=null;
        linger=0;
        blocked=0;
        flight=32;
        entityData.set(EATING,false);
        var away=position().subtract(source).multiply(1,0,1);
        if (away.lengthSqr()<.01) away=Vec3.directionFromRotation(0,getYRot()).reverse();
        escape=away.normalize().scale(.25).add(0,.18,0);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (isAlive() && !level().isClientSide) retreat(src.getSourcePosition()==null?position():src.getSourcePosition());
        return true;
    }
    boolean carrion(ItemEntity e) {
        if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || !e.isAlive() || e.level()!=level()
                || e.getOwner()!=null || e.hasPickUpDelay() || e.hasCustomName() || e.isInWater() || !e.onGround()
                || e.getAge()<60 || e.getAge()>4800 || e.getItem().has(DataComponents.CUSTOM_NAME)) return false;
        var stack=e.getItem();
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!stack.is(Items.ROTTEN_FLESH) && (!stack.is(MEAT) || !id.getNamespace().equals("miststar")
                || id.getPath().startsWith("cooked_"))) return false;
        // Owner and thrower UUIDs can outlive the player connection.
        var saved=e.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        return !saved.hasUUID("Owner") && !saved.hasUUID("Thrower");
    }
    private void scout() {
        search=32+random.nextInt(17);
        if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        double best=21*21;
        for (var e:level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(18,21,18),this::carrion)) {
            double d=distanceToSqr(e);
            if (d<best && hasLineOfSight(e)) { food=e;best=d; }
        }
    }
    void flyTo(Vec3 next) { goal=next; }
    private void orbit() {
        if (center==null || --circle<=0 || distanceToSqr(center)>22*22) {
            double x=getX(),z=getZ();
            for (var bird:level().getEntitiesOfClass(MottledPlainVulture.class,getBoundingBox().inflate(16),
                    b->b.getId()<getId() && b.isAlive() && b.center!=null && !b.fleeing() && !b.eating())) {
                if (distanceToSqr(bird.center)<18*18) {x=bird.center.x;z=bird.center.z;break;}
            }
            if (!level().hasChunkAt(BlockPos.containing(x,getY(),z))) { x=getX();z=getZ(); }
            int surface=level().getHeight(Heightmap.Types.MOTION_BLOCKING,Mth.floor(x),Mth.floor(z));
            double y=Math.min(level().getMaxBuildHeight()-2,Math.clamp(surface+11+getId()%5,getY()-12,getY()+15));
            center=new Vec3(x,y,z);
            circle=180+random.nextInt(80);
            if (random.nextInt(4)==0) playSound(SoundEvents.PARROT_AMBIENT,.42f,.57f);
        }
        double a=(tickCount+getId()*41.)*.031,r=6+getId()%4;
        flyTo(center.add(r*Math.sin(a),.84*Math.sin(2*a),r*Math.cos(a)));
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (isInWater()) { retreat(position()); goal=position().add(0,2,0); return; }
        if (flight>0) {
            goal=position().add(escape);
            if (--flight==0) center=null;
            return;
        }
        if (sated>0) sated--;
        if (food!=null && (!carrion(food) || distanceToSqr(food)>24*24 || !hasLineOfSight(food))) {
            food=null;
            linger=blocked=0;
            entityData.set(EATING,false);
        }
        if (food==null && sated==0 && --search<=0) scout();
        if (food==null) { orbit();return; }
        var player=level().getNearestPlayer(this,3);
        if (player!=null && !player.isSpectator() && !player.isShiftKeyDown() && hasLineOfSight(player)) {
            retreat(player.position());
            goal=position().add(escape);
            return;
        }
        var toward=food.position().subtract(position());
        goal=food.position().subtract(toward.multiply(1,0,1).normalize().scale(.43));
        if (toward.horizontalDistanceSqr()>.85*.85 || Math.abs(toward.y)>.18) {
            linger=0;
            entityData.set(EATING,false);
            if (++blocked>150) { retreat(food.position());search=90; }
            return;
        }
        entityData.set(EATING,true);
        if (++linger<22) return;
        var remains=food.position();
        food.getItem().shrink(1);
        if (food.getItem().isEmpty()) food.discard();
        heal(2);
        sated=180;
        retreat(remains);
        goal=position().add(escape);
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        if (goal==null) return;
        var motion=goal.subtract(position());
        if (!eating() && getTarget()!=null && DayNightEcology.active(level()))
            motion=getTarget().getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
        double speed=eating()?.055:food!=null?.31:.26;
        if (motion.lengthSqr()>speed*speed) motion=motion.normalize().scale(speed);
        var v=getDeltaMovement().lerp(motion,eating()?.65:.31);
        if (horizontalCollision && !eating()) v=new Vec3(v.x,.18,v.z);
        var look=food!=null?food.position().subtract(position()):v;
        if (look.horizontalDistanceSqr()>.0001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));
            setYRot(Mth.approachDegrees(getYRot(),yaw,18));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
}
