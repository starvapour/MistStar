package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SeaWhorlSwarm extends WaterAnimal {
    static final String ID="sea_whorl_swarm", DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<SeaWhorlSwarm>> TYPE;
    static final float RADIUS=100, FRONT=16;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private boolean wheel=true;
    private Vec3 course=Vec3.ZERO;
    private int stunned;
    static void register() {
        TYPE=Wildlife.animal(ID,SeaWhorlSwarm::new,1.84f,.82f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,32));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SeaWhorlSwarm(EntityType<? extends SeaWhorlSwarm> type,Level level) { super(type,level); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<256*256; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(RADIUS,2,RADIUS); }
    void preview(int form) { if (!isAddedToLevel()) wheel=form==1; }
    boolean wheel() { return wheel; }
    static boolean wet(LevelReader w,BlockPos q) {
        return w.hasChunkAt(q) && w.isWaterAt(q) && w.getBlockState(q).getCollisionShape(w,q).isEmpty();
    }
    static boolean habitat(EntityType<SeaWhorlSwarm> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1)))
            if (!wet(w,q)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int depth=w.getSeaLevel()-p.getY();
        if (depth<4 || depth>12 || !(w.getBiome(p).is(DrapeWorm.ABYSS) || w.getBiome(p).is(SHELF))
                || !w.canSeeSkyFromBelowWater(p)) return false;
        for (int x=-12;x<=12;x+=6) for (int z=-12;z<=12;z+=6) {
            var at=p.offset(x,0,z);
            if (!wet(w,at) || !wet(w,at.below()) || !wet(w,at.above())) return false;
        }
        return w.getEntitiesOfClass(SeaWhorlSwarm.class,new AABB(p).inflate(192,28,192),Entity::isAlive).isEmpty();
    }
    boolean exposed(LivingEntity e) {
        if (e==this || !e.isAlive() || !e.isInWater() || e.isSpectator() || e.isPassenger()
                || e instanceof SeaWhorlSwarm || e instanceof TridentCrab || e instanceof EchoBasinWhale) return false;
        if (e instanceof Player player) {
            if (player.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL) return false;
        } else if (!(e instanceof WaterAnimal mob) || mob.isLeashed() || mob.hasCustomName() || mob.isPersistenceRequired()
                || mob instanceof AbstractFish fish && fish.fromBucket()) return false;
        var delta=e.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
        if (delta.horizontalDistanceSqr()>FRONT*FRONT || Math.abs(delta.y)>.72+e.getBbHeight()*.5) return false;
        var pos=e.blockPosition();
        var a=blockPosition();
        if (!level().hasChunksAt(new BlockPos(Math.min(a.getX(),pos.getX()),Math.min(a.getY(),pos.getY()),Math.min(a.getZ(),pos.getZ())),
                new BlockPos(Math.max(a.getX(),pos.getX()),Math.max(a.getY(),pos.getY()),Math.max(a.getZ(),pos.getZ()))) || !hasLineOfSight(e)) return false;
        int steps=(int)Math.ceil(delta.length());
        for (int i=1;i<steps;i++)
            if (!wet(level(),BlockPos.containing(getBoundingBox().getCenter().add(delta.scale((double)i/steps))))) return false;
        return true;
    }
    @Override public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (isDeadOrDying() && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player && player.isUnderWater())
            Wildlife.award(player,"still_the_wheel");
    }
    void sweep(ServerLevel w) {
        if (stunned>0) return;
        for (var whale:w.getEntitiesOfClass(EchoBasinWhale.class,getBoundingBox().inflate(36,12,36),
                e->e.isAlive() && e.isInWater() && hasLineOfSight(e))) {
            var away=whale.position().subtract(position()).multiply(1,0,1);
            whale.retreat(away.lengthSqr()<.01?course.reverse():away.normalize());
        }
        var front=new java.util.ArrayList<LivingEntity>(18);
        w.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(LivingEntity.class),
                getBoundingBox().inflate(FRONT,1,FRONT),this::exposed,front,18);
        for (var e:front) {
            if (e instanceof AuroraFish && e.distanceToSqr(this)<9) {
                w.sendParticles(ParticleTypes.ELECTRIC_SPARK,e.getX(),e.getY(),e.getZ(),8,.45,.22,.45,.06);
                hurt(damageSources().mobAttack(e),3);
                if (!isAlive() || stunned>0) return;
            } else e.hurt(damageSources().mobAttack(this),2);
        }
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        // 普通袭击不会改变整群的方向，电击会短暂打断前沿的取食
        if (isAlive() && isEffectiveAi() && (hit.getEntity() instanceof AuroraFish
                || hit.is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT))) {
            stunned=30;
            var from=hit.getSourcePosition();
            var away=from==null?Vec3.ZERO:position().subtract(from).multiply(1,0,1);
            course=away.lengthSqr()>.01?away.normalize():Vec3.directionFromRotation(0,getYRot()+180);
        }
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        var w=(ServerLevel)level();
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        if (stunned>0) stunned--;
        var v=course.scale(stunned>0?.08:.27);
        var next=BlockPos.containing(position().add(course.scale(2)));
        if (!wet(w,next) || !w.noCollision(this,getBoundingBox().move(v))) {
            course=course.yRot((float)(Math.PI*(.65+random.nextFloat()*.7)));
            v=Vec3.ZERO;
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
        yHeadRot=yBodyRot=getYRot();
        if ((tickCount+getId())%12==0) sweep(w);
        if ((tickCount+getId())%36==0) playSound(SoundEvents.BEE_LOOP,1.6f,.67f);
    }
}
