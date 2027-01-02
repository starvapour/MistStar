package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class ShoalSandfish extends AbstractSchoolingFish {
    static final String ID="shoal_sandfish", DROP=ID+"_fine_scales", BUCKET=ID+"_bucket";
    static DeferredHolder<EntityType<?>, EntityType<ShoalSandfish>> TYPE;
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    static final byte SWIM=0, BURIED=1, RISE=2, FLEE=3;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(ShoalSandfish.class,EntityDataSerializers.BYTE);
    private Vec3 away=Vec3.ZERO;
    private int escape;

    static void register() {
        TYPE=Wildlife.animal(ID,ShoalSandfish::new,.17f,.075f,AbstractFish::createAttributes);
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    ShoalSandfish(EntityType<? extends ShoalSandfish> type,Level level) { super(type,level); }
    @Override public int getMaxSchoolSize() { return 7; }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }
    @Override public ItemStack getBucketItemStack() { return new ItemStack(Wildlife.get(BUCKET)); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,SWIM);
    }
    byte mode() { return entityData.get(MODE); }
    static boolean habitat(EntityType<ShoalSandfish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(p).is(ISLES) && w.getBlockState(p.below()).is(BlockTags.SAND) && w.isWaterAt(p.above())
                && w.canSeeSkyFromBelowWater(p) && w.getEntitiesOfClass(ShoalSandfish.class,new AABB(p).inflate(20),Entity::isAlive).size()<14;
    }
    private void erupt(ServerLevel w,Vec3 source) {
        if (mode()==BURIED) {
            var bed=w.getBlockState(blockPosition().below());
            if (bed.is(BlockTags.SAND)) w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bed),getX(),getY()+.1,getZ(),16,.24,.09,.24,.065);
        }
        away=position().subtract(source).multiply(1,0,1).normalize();
        if (away.lengthSqr()<.01) away=Vec3.directionFromRotation(0,random.nextFloat()*360);
        escape=32;
        entityData.set(MODE,RISE);
        w.sendParticles(ParticleTypes.BUBBLE,getX(),getY()+.05,getZ(),6,.09,.08,.09,.05);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!(level() instanceof ServerLevel w) || !isInWater() || escape>0) return true;
        var origin=source.getSourcePosition()==null?position():source.getSourcePosition();
        boolean buried=mode()==BURIED;
        erupt(w,origin);
        var peers=w.getEntitiesOfClass(ShoalSandfish.class,getBoundingBox().inflate(6),
                f->f!=this && f.isAlive() && f.isInWater() && f.escape==0 && hasLineOfSight(f));
        boolean shoal=buried && peers.stream().anyMatch(f->f.mode()==BURIED);
        for (var fish:peers) fish.erupt(w,origin);
        if (shoal) {
            // 只卷起沙床附近的潮鲎，限制同一瞬间多群受击的叠加
            for (var crab:w.getEntitiesOfClass(TidalHorseshoe.class,getBoundingBox().inflate(2,1,2),
                    e->e.isAlive() && e.isInWater() && hasLineOfSight(e))) {
                var v=crab.getDeltaMovement();
                if (v.y<.32) crab.setDeltaMovement(v.x,.32,v.z);
            }
            for (var player:w.players()) if (distanceToSqr(player)<=64 && player.hasLineOfSight(this)) Wildlife.award(player,"sand_rush");
        }
        return true;
    }
    private boolean water(BlockPos pos) {
        return level().hasChunkAt(pos) && level().isWaterAt(pos) && level().getBlockState(pos).getCollisionShape(level(),pos).isEmpty();
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) {
            if (!level().isClientSide) entityData.set(MODE,SWIM);
            super.travel(input);
            return;
        }
        if (escape>0) {
            boolean rising=escape>24 && water(BlockPos.containing(position().add(0,.33,0)));
            entityData.set(MODE,rising?RISE:FLEE);
            if (horizontalCollision || !water(BlockPos.containing(position().add(away.scale(.35))))) away=away.yRot(1.65f);
            Vec3 v=away.scale(rising?.08:.15).add(0,rising?.23:0,0);
            if (!water(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
            setDeltaMovement(v);
            move(MoverType.SELF,v);
            setYRot((float)Math.toDegrees(Math.atan2(-away.x,away.z)));
            yHeadRot=yBodyRot=getYRot();
            escape--;
            return;
        }
        // 碰撞留在沙面上，只有模型浅埋，避免穿地和窒息
        var p=blockPosition();
        if (level().getBlockState(p.below()).is(BlockTags.SAND) && water(p)) {
            double gap=getY()-p.getY();
            entityData.set(MODE,gap<.002?BURIED:SWIM);
            setDeltaMovement(Vec3.ZERO);
            if (gap>0) move(MoverType.SELF,new Vec3(0,-Math.min(.08,gap),0));
            return;
        }
        entityData.set(MODE,SWIM);
        if (water(p.below()) && level().getBlockState(p.below(2)).is(BlockTags.SAND)) {
            setDeltaMovement(0,-.08,0);
            move(MoverType.SELF,getDeltaMovement());
            return;
        }
        super.travel(input);
    }
}
