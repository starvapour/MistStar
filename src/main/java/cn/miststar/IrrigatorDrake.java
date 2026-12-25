package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.food.Foods;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class IrrigatorDrake extends FlyingMob implements Specimen.Animated {
    static final String ID="irrigator_drake",MEAT=ID+"_meat",COOKED="cooked_"+ID;
    static DeferredHolder<EntityType<?>, EntityType<IrrigatorDrake>> TYPE;
    static final float WIDTH=.93f, HEIGHT=.56f;
    static final int FLY=0, DRINK=1, FULL=2, POUR=3, WATCH=4, COVER=5, RUN=6;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(IrrigatorDrake.class,EntityDataSerializers.INT);
    private boolean storm;
    private int age,wait,alarm,rest;
    private BlockPos nursery,water,crop;
    private LivingEntity danger;
    private float pouch,previous;
    static void register() {
        TYPE=Wildlife.animal(ID,IrrigatorDrake::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,7).add(Attributes.MOVEMENT_SPEED,.25));
        Wildlife.item(MEAT,()->new Item(new Item.Properties().food(Foods.RABBIT)));
        Wildlife.item(COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_CHICKEN)));
        Wildlife.item(DrakeNook.BERRY,()->new ItemNameBlockItem(Shore.block(NativeCrops.BERRY),
                new Item.Properties().food(Foods.SWEET_BERRIES)));
    }
    IrrigatorDrake(EntityType<? extends IrrigatorDrake> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,FLY);
    }
    int mode(){return entityData.get(MODE);}
    void mode(int value){entityData.set(MODE,value);}
    float fullness(float partial){return Mth.lerp(partial,previous,pouch);}
    boolean young(){return mode()>=WATCH;}
    void preview(int form) {
        mode(switch(form){case 1->FULL;case 2->POUR;case 3->WATCH;case 4->RUN;case 5->COVER;default->FLY;});
        previous=pouch=form==1?1:form==2?.65f:0;
    }
    @Override public void previewTick(int tick) {
        mode(FLY);
        previous=pouch;
        pouch=Specimen.approach(pouch,(tick/76)%2==1?1:0,.06f);
    }
    void nurse(BlockPos p) {nursery=p.immutable();age=24000;mode(WATCH);setPersistenceRequired();}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==MODE) refreshDimensions();
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return young()?EntityDimensions.scalable(.425f,.21f).withEyeHeight(.145f):super.getDefaultDimensions(pose);
    }
    @Override public int getMaxSpawnClusterSize(){return 3;}
    static boolean habitat(EntityType<IrrigatorDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource random) {
        if (!w.hasChunkAt(pos) || !w.isEmptyBlock(pos)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(pos).is(DrakeNook.ISLES) && pos.getY()>=w.getSeaLevel() && pos.getY()<=w.getSeaLevel()+38
                && w.canSeeSky(pos) && DrakeNook.coast(w,pos)
                && w.getEntitiesOfClass(IrrigatorDrake.class,new AABB(pos).inflate(28),Entity::isAlive).size()<8;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("NurseryTicks",age);
        tag.putBoolean("PouchFull",mode()==FULL);
        if (nursery!=null) tag.putLong("Nook",nursery.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        age=Mth.clamp(tag.getInt("NurseryTicks"),0,24000);
        if (tag.contains("Nook")) nursery=BlockPos.of(tag.getLong("Nook"));
        mode(age>0?WATCH:tag.getBoolean("PouchFull")?FULL:FLY);
        previous=pouch=mode()==FULL?1:0;
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (level() instanceof ServerLevel w && source.getEntity() instanceof LivingEntity enemy && !(enemy instanceof IrrigatorDrake)) {
            danger=enemy;alarm=90;mode(young()?RUN:FLY);wait=0;
            if (young()) {
                int n=0;
                for (var adult:w.getEntitiesOfClass(IrrigatorDrake.class,getBoundingBox().inflate(12),e->e.isAlive() && !e.young())) {
                    adult.nursery=nursery;
                    adult.alarm=80;adult.danger=enemy;
                    if (++n>=4) break;
                }
            }
            playSound(SoundEvents.PARROT_HURT,.45f,1.52f);
        }
        return true;
    }
    int warnRaptor(ServerLevel w,LongneckRaptor bird) {
        if(!young() || hasCustomName() || nursery==null || !w.hasChunkAt(nursery)
                || !w.getBlockState(nursery).is(Shore.block(DrakeNook.CACHE))
                || bird.distanceToSqr(nursery.getCenter())>=36 || !hasLineOfSight(bird))return 0;
        danger=bird;alarm=90;mode(RUN);
        int count=0;
        for(var adult:w.getEntitiesOfClass(IrrigatorDrake.class,getBoundingBox().inflate(12),
                e->LongneckRaptor.wild(e) && e.hasLineOfSight(bird))) {
            adult.nursery=nursery;
            adult.danger=bird;adult.alarm=80;
            if(++count==4)break;
        }
        return count;
    }

    private void step(Vec3 v) {
        if (v.horizontalDistanceSqr()>.000001) {
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            setYBodyRot(getYRot());setYHeadRot(getYRot());
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
    private void brood(ServerLevel w) {
        if (age>1) age--;
        if (age==1 && w.noCollision(this,TYPE.get().getDimensions().makeBoundingBox(position()))) {
            age=0;
            mode(FLY);return;
        }
        Vec3 shelter=nursery==null?position():Vec3.atBottomCenterOf(nursery.east());
        if (alarm>0) {
            alarm--;
            mode(alarm>60?RUN:COVER);
        } else mode(distanceToSqr(shelter)>.25?RUN:WATCH);
        Vec3 shift=shelter.subtract(position()).multiply(1,0,1);
        if (mode()==RUN && alarm>60 && danger!=null && danger.level()==w)
            shift=position().subtract(danger.position()).multiply(1,0,1);
        Vec3 walk=mode()==RUN?shift.normalize().scale(.054):Vec3.ZERO;
        var bed=BlockPos.containing(position().add(walk.scale(5)).add(0,-.14,0));
        if (!w.hasChunkAt(bed) || !w.getBlockState(bed).isFaceSturdy(w,bed,Direction.UP)) walk=Vec3.ZERO;
        step(walk.add(0,Math.max(-.28,getDeltaMovement().y-.06),0));
    }
    private void seek(ServerLevel w) {
        var here=blockPosition();
        if (water==null || !w.hasChunkAt(water) || !w.getFluidState(water).is(FluidTags.WATER))
            water=BlockPos.findClosestMatch(here.atY(w.getSeaLevel()-1),14,0,q->w.hasChunkAt(q)
                    && w.getFluidState(q).is(FluidTags.WATER) && w.isEmptyBlock(q.above())).map(BlockPos::immutable).orElse(null);
        if (nursery!=null && (!w.hasChunkAt(nursery) || !w.getBlockState(nursery).is(Shore.block(DrakeNook.CACHE)))) nursery=null;
        if (nursery==null)
            nursery=BlockPos.findClosestMatch(here,9,5,q->w.hasChunkAt(q) && w.getBlockState(q).is(Shore.block(DrakeNook.CACHE))).map(BlockPos::immutable).orElse(null);
        if (crop==null || !w.hasChunkAt(crop) || !w.getBlockState(crop).is(Shore.block(CliffSeedling.ID)))
            crop=BlockPos.findClosestMatch(here,8,5,q->w.hasChunkAt(q) && w.getBlockState(q).is(Shore.block(CliffSeedling.ID))).map(BlockPos::immutable).orElse(null);
    }
    private void glide(Vec3 dest,double speed) {
        var dir=dest.subtract(position());
        if (horizontalCollision || isInWater()) dir=dir.add(0,Math.abs(dir.y)+3,0);
        step(getDeltaMovement().lerp(dir.normalize().scale(Math.min(speed,dir.length())),.34));
    }
    boolean pour(ServerLevel w,BlockPos p) {
        if (!w.hasChunkAt(p) || distanceToSqr(p.getCenter())>5) return false;
        var state=w.getBlockState(p);
        if (!state.is(Shore.block(CliffSeedling.ID))) return false;
        Vec3 to=p.getCenter();
        var origin=position().add(Vec3.directionFromRotation(0,getYRot()).scale(.18)).add(0,.18,0);
        if (w.clip(new ClipContext(origin,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) return false;
        for(int i=1;i<9;i++) {
            double a=i/9.;
            var at=origin.lerp(to,a).add(0,.28*a*(1-a),0);
            w.sendParticles(ParticleTypes.SPLASH,at.x,at.y,at.z,2,.016,.005,.016,.001);
        }
        return true;
    }
    private void fly(ServerLevel w) {
        if (rest>0) rest--;
        if (nursery!=null && !w.hasChunkAt(nursery)) nursery=null;
        if (alarm<=0) danger=null;
        if (alarm>0 && danger!=null && danger.isAlive() && danger.level()==w) {
            if(danger instanceof LongneckRaptor && (nursery==null || danger.distanceToSqr(nursery.getCenter())>=36
                    || !LongneckRaptor.shore(w,danger.blockPosition()) || !LongneckRaptor.shore(w,blockPosition()))) {
                danger=null;alarm=0;step(Vec3.ZERO);return;
            }
            alarm--;
            if (nursery!=null && danger.distanceToSqr(nursery.getCenter())<36 && !(danger instanceof Player player
                    && (player.isCreative() || player.isSpectator() || w.getDifficulty()==Difficulty.PEACEFUL))) {
                glide(danger.getEyePosition(),.32);
                if (alarm%20==0 && distanceToSqr(danger)<1.5 && hasLineOfSight(danger) && !isAlliedTo(danger))
                    danger.hurt(damageSources().mobAttack(this),1);
            } else glide(position().add(position().subtract(danger.position()).normalize().scale(4)).add(0,1,0),.33);
            return;
        }
        if ((tickCount+getId())%100==0) seek(w);
        if ((tickCount+getId())%20==0) storm=LocalWeather.at(w,blockPosition()).thunder();
        if (storm && nursery!=null) {
            glide(nursery.getCenter().add(0,.1,1.5),.15);return;
        }
        if (mode()==DRINK) {
            if (water==null || !w.hasChunkAt(water) || !w.getFluidState(water).is(FluidTags.WATER)
                    || distanceToSqr(Vec3.atBottomCenterOf(water.above()))>.35) {mode(FLY);return;}
            step(Vec3.ZERO);
            if (--wait<=0) mode(FULL);
            return;
        }
        if (mode()==POUR) {
            step(Vec3.ZERO);
            if (crop==null || !w.hasChunkAt(crop) || !pour(w,crop)) {mode(FULL);return;}
            if (--wait<=0) {
                if (nursery!=null && w.hasChunksAt(nursery.offset(-1,0,-1),nursery.offset(1,1,1)) && nursery.distSqr(crop)<256 && DrakeNook.shelter(w,nursery)
                        && w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
                    var stock=w.getBlockState(nursery);
                    if (stock.is(Shore.block(DrakeNook.CACHE))) w.setBlockAndUpdate(nursery,stock.setValue(DrakeNook.STOCK,true));
                }
                rest=900;mode(FLY);
            }
            return;
        }
        if (mode()==FULL && crop!=null && w.hasChunkAt(crop)) {
            var state=w.getBlockState(crop);
            if (state.is(Shore.block(CliffSeedling.ID))) {
                var target=crop.relative(state.getValue(CliffSeedling.FACE)).getCenter().add(0,.31,0);
                glide(target,.113);
                if (distanceToSqr(target)<.22) {
                    var delta=crop.getCenter().subtract(position());
                    setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
                    setYBodyRot(getYRot());setYHeadRot(getYRot());
                    mode(POUR);wait=17;
                }
                return;
            }
            crop=null;
        }
        if (mode()==FLY && rest==0 && water!=null && w.hasChunkAt(water)) {
            Vec3 target=Vec3.atBottomCenterOf(water.above()).add(0,.05,0);
            glide(target,.23);
            if (distanceToSqr(target)<.092 && w.getFluidState(water).is(FluidTags.WATER)) {mode(DRINK);wait=17;}
            return;
        }
        double a=(tickCount+getId()*17)*.034;
        Vec3 anchor=nursery!=null?nursery.getCenter():position().add(0,Mth.clamp(w.getSeaLevel()+5-getY(),-2,2),0);
        glide(anchor.add(4*Math.cos(a),1+Math.sin(a*.61),4*Math.sin(a)),.162);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        if (young()) brood(w); else fly(w);
    }
    @Override public void aiStep() {
        super.aiStep();
        previous=pouch;
        pouch=Mth.clamp(pouch+((mode()==FULL || mode()==DRINK)?.063f:-.063f),0,1);
    }
}
