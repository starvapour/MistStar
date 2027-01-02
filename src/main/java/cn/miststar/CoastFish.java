package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class CoastFish extends AbstractSchoolingFish {
    private Mob companion;
    private long nextClean;

    void accompany(Mob host) {
        companion=host;
        if (host==null || clientWhale!=null || pause>0 || level().getGameTime()<nextClean
                || !getBoundingBox().inflate(1.25).intersects(host.getBoundingBox())) return;
        nextClean=level().getGameTime()+120;
        host.heal(1);
        host.getActiveEffects().stream().filter(e->e.getEffect().value().getCategory()==net.minecraft.world.effect.MobEffectCategory.HARMFUL)
                .findFirst().ifPresent(e->host.removeEffect(e.getEffect()));
        ((ServerLevel)level()).sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),5,.12,.12,.12,.02);
    }

    private RoamingReef home;
    private SighWhale clientWhale;
    private int pause,contact,search;

    CoastFish(EntityType<? extends CoastFish> type,Level level) { super(type,level); }
    boolean cleaner() { return getType()==Wildlife.CLEANER.get(); }
    @Override public int getMaxSchoolSize() { return cleaner()?4:7; }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }
    @Override public ItemStack getBucketItemStack() {
        return new ItemStack(Wildlife.get(cleaner()?"cleaner_suckerfish_bucket":"sevenstripe_fish_bucket"));
    }
    @Override public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        if (getType()==Wildlife.STRIPE_FISH.get()) FishNursery.save(this,bucket);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        if (getType()==Wildlife.STRIPE_FISH.get()) FishNursery.load(this,tag);
    }

    static boolean habitat(EntityType<CoastFish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return p.getY()>=w.getSeaLevel()-12 && p.getY()<w.getSeaLevel()
                && w.isWaterAt(p) && w.isWaterAt(p.below());
    }

    boolean residentOf(RoamingReef reef){return home==reef;}
    void relocate(RoamingReef reef){
        home=reef;
        clientWhale=null;
        contact=0;
        pause=Math.max(60,pause);
    }

    private <T extends WaterAnimal> T closest(Class<T> kind,int range) {
        return level().getEntitiesOfClass(kind,getBoundingBox().inflate(range),
                e->e.isAlive() && e.isInWater() && (!(e instanceof RoamingReef reef) || reef.hosts()) && hasLineOfSight(e)).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!cleaner() || !isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (pause>0) pause--;
        if (hurtTime>0) { pause=95; clientWhale=null; }
        if (home!=null && (!home.isAlive() || !home.hosts() || distanceToSqr(home)>256)) relocate(null);
        if (--search<=0) {
            search=25+random.nextInt(15);
            if (home==null) home=closest(RoamingReef.class,9);
            if (home!=null && clientWhale==null && pause==0) clientWhale=closest(SighWhale.class,9);
        }
        if (companion!=null && clientWhale==null && pause==0 && companion.isAlive() && companion.isInWater()
                && companion.level()==level() && DayNightEcology.active(level()) && distanceToSqr(companion)<=256) {
            var flank=companion.getBoundingBox().getCenter().add(companion.getLookAngle().yRot(1.57f).scale(companion.getBbWidth()*.5+.3));
            swim(flank,input);
            return;
        }
        if (home==null) { clientWhale=null; super.travel(input); return; }
        if (clientWhale!=null && (!clientWhale.isAlive() || !clientWhale.isInWater()
                || clientWhale.distanceToSqr(home)>196 || !hasLineOfSight(clientWhale))) clientWhale=null;
        double angle=tickCount*.045+getId()*2.4;
        double radius=home.getBbWidth()*.5+.26;
        Vec3 goal=home.position().add(radius*Math.cos(angle),home.getBbHeight()*(.48+.2*Math.sin(angle*2)),radius*Math.sin(angle));
        if (clientWhale!=null) {
            // 幼鲸和翻滚中的宿主保留原先的近身逻辑。成鲸清洁对齐实际皮肤和吸盘前缘。
            var pos=position();
            boolean flank=!clientWhale.isBaby() && clientWhale.roll()==0;
            if (flank) goal=clientWhale.cleaningPoint(pos,getBbHeight());
            else {
                var box=clientWhale.getBoundingBox();
                goal=new Vec3(Math.clamp(pos.x,box.minX,box.maxX),Math.clamp(pos.y,box.minY,box.maxY),
                        Math.clamp(pos.z,box.minZ,box.maxZ));
            }
            if (goal.distanceToSqr(pos)<(flank?.0081:.16)) {
                if (contact++==0 && clientWhale.acceptCleaning() && level() instanceof ServerLevel server)
                    server.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),10,.13,.13,.13,.025);
                if (contact>=45) { pause=240; clientWhale=null; }
            } else contact=0;
        } else contact=0;
        swim(goal,input);
    }

    private void swim(Vec3 goal,Vec3 input) {
        Vec3 delta=goal.subtract(position());
        if (!level().isWaterAt(BlockPos.containing(position().add(delta.normalize().scale(.35)))) || horizontalCollision) {
            super.travel(input);
            return;
        }
        var motion=delta.normalize().scale(Math.min(.16,delta.length()*.3));
        if (contact>0 && clientWhale!=null && !clientWhale.isBaby() && clientWhale.roll()==0) {
            setYRot(clientWhale.cleaningYaw(position()));
            yBodyRot=yHeadRot=getYRot();
        } else if (motion.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));
            yBodyRot=yHeadRot=getYRot();
        }
        setDeltaMovement(motion);
        move(MoverType.SELF,motion);
    }
}
