package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Drumwing extends PathfinderMob {
    static final String ID="drumwing_butterfly",DROP="drumwing_toxic_wing";
    static final float WIDTH=.5f,HEIGHT=.34f,LIFT=.12f;
    private static final ResourceLocation GLADE=ResourceLocation.parse("miststar:indigo_glade");
    private static final ResourceLocation WOODS=ResourceLocation.parse("miststar:moonlight_forest");
    static DeferredHolder<EntityType<?>, EntityType<Drumwing>> TYPE;
    private Vec3 aim;
    private int turn,alarm;
    static void register() {
        TYPE=Wildlife.animal(ID,Drumwing::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.15));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Drumwing(EntityType<? extends Drumwing> type,Level world) {
        super(type,world);
        setNoGravity(true);
    }
    @Override public int getMaxSpawnClusterSize() { return 5; }
    @Override public float getPickRadius() { return .08f; }
    @Override public boolean removeWhenFarAway(double distance) { return true; }
    static boolean wet(LevelReader w,BlockPos p) {
        for(var q:BlockPos.withinManhattan(p,4,2,4)) {
            if (!w.hasChunkAt(q)) continue;
            if (w.getBlockState(q).is(Shore.block("indigo_mat_soil"))
                    || w.isWaterAt(q) && !w.isWaterAt(q.below(2)) && w.isEmptyBlock(q.above())) return true;
        }
        return false;
    }
    static boolean habitat(EntityType<Drumwing> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.isEmptyBlock(p) || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5))) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return (w.getBiome(p).is(GLADE) || w.getBiome(p).is(WOODS)) && w.getRawBrightness(p,0)>=7 && wet(w,p)
                && w.getEntitiesOfClass(Drumwing.class,new AABB(p).inflate(18),Entity::isAlive).size()<7;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    boolean startled() { return alarm>0; }
    private void flee(Vec3 source) {
        alarm=30;
        var away=position().subtract(source).multiply(1,0,1).normalize();
        aim=position().add(away.scale(4)).add(random.nextDouble()*2-1,.55+random.nextDouble(),random.nextDouble()*2-1);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level().isClientSide) return true;
        if (source.getDirectEntity() instanceof Player p && source.getEntity()==p && p.getMainHandItem().isEmpty()
                && !p.isCreative() && !p.isSpectator())
            p.addEffect(new MobEffectInstance(MobEffects.POISON,100),this);
        var origin=source.getSourcePosition();
        if (origin!=null && !startled()) for(var other:level().getEntitiesOfClass(Drumwing.class,getBoundingBox().inflate(5),
                e->e.isAlive() && (e==this || e.hasLineOfSight(this)))) other.flee(origin);
        return true;
    }
    private boolean open(Vec3 q) {
        var p=BlockPos.containing(q);
        return level().hasChunkAt(p) && !level().isOutsideBuildHeight(p)
                && level().isEmptyBlock(p) && level().noCollision(this,getBoundingBox().move(q.subtract(position())));
    }
    void flyTo(Vec3 destination) { aim=destination; }
    private void choose() {
        var center=position();
        Drumwing leader=this;
        for (var peer:level().getEntitiesOfClass(Drumwing.class,getBoundingBox().inflate(6),
                e->e.isAlive() && e.getId()<getId() && !e.startled())) {
            if (peer.getId()<leader.getId() && hasLineOfSight(peer)) leader=peer;
        }
        if (leader!=this) center=leader.position();
        for (int i=0;i<5;i++) {
            var q=center.add(random.nextDouble()*5-2.5,0,random.nextDouble()*5-2.5);
            var p=BlockPos.containing(q);
            if (!level().hasChunkAt(p)) continue;
            int below=0;
            while (below<5 && level().isEmptyBlock(p.below(below+1))) below++;
            q=new Vec3(q.x,p.getY()-below+.5+random.nextDouble()*1.65,q.z);
            if (open(q)) { flyTo(q);return; }
        }
        aim=position();
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (alarm>0) {
            if (--alarm>0 && !horizontalCollision && !verticalCollision) return;
            alarm=0;
            turn=0;
        }
        if (--turn<=0 || aim==null || horizontalCollision || verticalCollision) {
            turn=16+random.nextInt(17);
            choose();
        }
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        var dir=isInWater()?new Vec3(0,.13,0):aim==null?Vec3.ZERO:aim.subtract(position());
        double speed=startled()?.21:.125;
        if (dir.lengthSqr()>speed*speed) dir=dir.normalize().scale(speed);
        var v=getDeltaMovement().lerp(dir,.29);
        if (v.horizontalDistanceSqr()>.0001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
            setYRot(Mth.approachDegrees(getYRot(),yaw,24));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
}
