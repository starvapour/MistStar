package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

final class RotorwingGnat extends PathfinderMob {
    static final String ID="rotorwing_gnat",DROP="rotorwing_gnat_observation";
    static final float WIDTH=.17f,HEIGHT=.08f,LIFT=HEIGHT*.5f;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    static DeferredHolder<EntityType<?>, EntityType<RotorwingGnat>> TYPE;
    private Vec3 aim;
    private int turn,alarm;
    static void register() {
        TYPE=Wildlife.animal(ID,RotorwingGnat::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.15));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    RotorwingGnat(EntityType<? extends RotorwingGnat> type,Level world) {
        super(type,world);
        setNoGravity(true);
    }
    @Override public int getMaxSpawnClusterSize() { return 2; }
    @Override public float getPickRadius() { return .085f; }
    @Override public boolean removeWhenFarAway(double distance) { return true; }
    static boolean low(LevelReader w,BlockPos p) {
        for(int i=1;i<=6;i++) {
            var q=p.below(i);
            if (!w.getFluidState(q).isEmpty()) return false;
            if (!w.getBlockState(q).getCollisionShape(w,q).isEmpty()) return true;
        }
        return false;
    }
    static boolean habitat(EntityType<RotorwingGnat> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.isEmptyBlock(p) || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5))) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(p).is(FOREST) && low(w,p)
                && w.getEntitiesOfClass(RotorwingGnat.class,new AABB(p).inflate(15),Entity::isAlive).size()<4;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    boolean startled() { return alarm>0; }
    private void flee(Vec3 source) {
        var delta=position().subtract(source).multiply(1,0,1).normalize();
        for(int i=0;i<4;i++) {
            var q=position().add(delta.scale(1.1)).add(random.nextDouble()-.5,1.35-.36*i,random.nextDouble()-.5);
            if (open(q)) { aim=q;alarm=17;return; }
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        var origin=source.getSourcePosition();
        if (!level().isClientSide && isAlive()) flee(origin==null?position():origin);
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
        for(var h:BlockPos.withinManhattan(blockPosition(),1,1,1)) {
            if(level().hasChunkAt(h) && level().getBlockState(h).is(net.minecraft.tags.BlockTags.FIRE)) {
                flee(Vec3.atCenterOf(h));
                if(startled()) return;
            }
        }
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
        if (!isEffectiveAi()) return;
        var dir=isInWater()?new Vec3(0,.13,0):aim==null?Vec3.ZERO:aim.subtract(position());
        double speed=startled()?.10:.074;
        if (dir.lengthSqr()>speed*speed) dir=dir.normalize().scale(speed);
        var v=getDeltaMovement().lerp(dir,.48);
        if (v.horizontalDistanceSqr()>.0001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
            setYRot(Mth.approachDegrees(getYRot(),yaw,40));
            yHeadRot=yBodyRot=getYRot();
        }
        if(v.lengthSqr()>.01)v=v.normalize().scale(.10);
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
}
