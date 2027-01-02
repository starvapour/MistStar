package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Darkeye extends PathfinderMob {
    static final String ID="darkeye_vault_runner",DROP=ID+"_flare_powder";
    static final float WIDTH=.9375f,HEIGHT=.53f;
    private static final ResourceLocation HOME=ResourceLocation.parse("miststar:tianhuang_barrens");
    private static final EntityDataAccessor<Integer> FRAME=SynchedEntityData.defineId(Darkeye.class,EntityDataSerializers.INT);
    private static final Vec3 MOUTH=DarkeyePose.outlet();
    static DeferredHolder<EntityType<?>, EntityType<Darkeye>> TYPE;
    private int delay,preview=-1;
    private Vec3 retreat;
    private float heading;

    static void register(){
        TYPE=Wildlife.animal(ID,Darkeye::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.29));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Darkeye(EntityType<? extends Darkeye> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(FRAME,DarkeyePose.REST);
    }
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.81,100){
            @Override public boolean canUse(){return frame()==DarkeyePose.AWAKE && delay<=200 && super.canUse();}
        });
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    static boolean rock(LevelAccessor w,BlockPos p){
        var b=w.getBlockState(p);
        return b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Blocks.SANDSTONE) || b.is(Blocks.RED_SANDSTONE)
                || b.is(Blocks.TERRACOTTA) || b.is(Blocks.TUFF);
    }
    static boolean shelter(ServerLevelAccessor w,BlockPos p){
        if(w.canSeeSky(p) || w.getMaxLocalRawBrightness(p)>6 || !rock(w,p.below()))return false;
        for(int y=1;y<=7;y++)if(rock(w,p.above(y)))return true;
        return false;
    }
    static boolean habitat(EntityType<Darkeye> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.getFluidState(p).isEmpty() || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5)))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        return w.getBiome(p).is(HOME) && shelter(w,p)
                && w.getEntitiesOfClass(Darkeye.class,new AABB(p).inflate(24),Entity::isAlive).size()<2;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    int frame(){return entityData.get(FRAME);}
    private int previewFrame=-1;
    void previewFrame(int frame){previewFrame=frame;}
    void preview(int form){preview=form;}
    int pose(float partial){
        if(previewFrame>=0)return previewFrame;
        int f=frame();
        if(preview>=0)f=switch(preview){
            case 1->DarkeyePose.RUN;
            case 2->DarkeyePose.AWAKE+1+Math.floorMod(tickCount/2,DarkeyePose.FIRE-DarkeyePose.AWAKE-1);
            case 3->DarkeyePose.RAISE+7;
            default->DarkeyePose.REST;
        };
        if(f==DarkeyePose.REST)return Math.floorMod(tickCount/6,6);
        if(f==DarkeyePose.RUN || f==DarkeyePose.AWAKE && walkAnimation.speed(partial)>.02f)
            return DarkeyePose.RUN+Math.floorMod(tickCount,12);
        return f;
    }
    static boolean burning(int frame){return frame>=DarkeyePose.FIRE && frame<DarkeyePose.LOWER;}
    private void faceAway(){
        setYRot(heading);
        setYBodyRot(heading);
        setYHeadRot(heading);
    }
    Vec3 nozzle(){
        // 模型前方是负 Z，尾端局部坐标按渲染器同一角度转回世界
        return position().add(MOUTH.scale(getScale()).yRot((float)Math.toRadians(180-heading)));
    }
    private void flee(){
        entityData.set(FRAME,DarkeyePose.AWAKE);
        delay=300;
        if(retreat!=null)getNavigation().moveTo(retreat.x,retreat.y,retreat.z,1.25);
    }
    boolean alarm(LivingEntity threat){
        if(delay>0 || frame()>DarkeyePose.AWAKE || !threat.isAlive() || threat.isSpectator()
                || threat instanceof Player p && p.isCreative() || !hasLineOfSight(threat))return false;
        Vec3 away=position().subtract(threat.position()).multiply(1,0,1);
        if(away.lengthSqr()<.001)away=Vec3.directionFromRotation(0,getYRot());
        heading=(float)Math.toDegrees(Math.atan2(-away.x,away.z));
        retreat=position().add(away.normalize().scale(7));
        if(!onGround() || isInWater() || isPassenger() || level().getDifficulty()==Difficulty.PEACEFUL){
            flee();return false;
        }
        getNavigation().stop();
        entityData.set(FRAME,DarkeyePose.AWAKE+1);
        return true;
    }
    static int dazzle(int light,boolean nightVision){
        if(light>10 && !nightVision)return 0;
        return nightVision?62:light<=6?44:20;
    }
    private static boolean wet(ServerLevel w,BlockPos p){
        return !w.hasChunkAt(p) || !w.getFluidState(p).isEmpty() || LocalWeather.wet(w,p);
    }
    boolean open(Vec3 a,Vec3 b){
        return level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    // 喷剂和眼睛之间有遮挡就不起效，接触灼伤与视线判定分开
    boolean burst(ServerLevel w){
        var outlet=nozzle();
        var hit=BlockPos.containing(outlet);
        if(isInWater() || wet(w,hit) || w.getDifficulty()==Difficulty.PEACEFUL || !open(position().add(0,.17*getScale(),0),outlet))return false;
        var jet=Vec3.directionFromRotation(0,heading+180).scale(.67).add(0,.19,0);
        var tip=outlet.add(jet);
        if(wet(w,BlockPos.containing(tip)) || !open(outlet,tip))tip=outlet;
        var plume=new AABB(outlet,tip).inflate(.25);
        playSound(SoundEvents.FIRECHARGE_USE,.77f,1.49f);
        for(int i=0;i<6;i++){
            Vec3 q=outlet.lerp(tip,i*.2);
            w.sendParticles(ParticleTypes.SMALL_FLAME,q.x,q.y,q.z,1,.025,.035,.025,.006);
        }
        for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(outlet,outlet).inflate(5),e->
                e!=this && e.isAlive() && !e.isSpectator() && !(e instanceof Player p && p.isCreative()))){
            Vec3 eye=e.getEyePosition();
            if(e.getBoundingBox().intersects(plume) && !e.isInWater() && open(outlet,e.getBoundingBox().getCenter())
                    && (e.getBoundingBox().inflate(.25).contains(outlet) || e.getBoundingBox().inflate(.25).clip(outlet,tip).isPresent()))
                e.hurt(damageSources().onFire(),3);
            var delta=outlet.subtract(eye);
            if(delta.lengthSqr()>25 || !open(outlet,eye))continue;
            double facing=e.getLookAngle().dot(delta.normalize());
            int light=w.getMaxLocalRawBrightness(BlockPos.containing(eye));
            if(facing<-.35 && e instanceof Player p && light<=6)Wildlife.award(p,"turn_away");
            if(facing<.4)continue;
            int duration=dazzle(light,e.hasEffect(MobEffects.NIGHT_VISION));
            if(duration>0)e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,duration,0,false,false,true),this);
        }
        return true;
    }
    void act(ServerLevel w){
        int f=frame();
        if(f>DarkeyePose.AWAKE){
            if(isInWater() || isPassenger() || !onGround()){flee();return;}
            if(f>=DarkeyePose.ROLL)faceAway();
            if(f==DarkeyePose.FRAMES-1){flee();return;}
            int next=f+1;
            if(next==DarkeyePose.FIRE && !burst(w))next=DarkeyePose.LOWER;
            entityData.set(FRAME,next);
            return;
        }
        if(delay>0){
            delay--;
            if(delay>200 && delay%20==0 && getNavigation().isDone() && retreat!=null)
                getNavigation().moveTo(retreat.x,retreat.y,retreat.z,1.25);
            if(delay==0)retreat=null;
            return;
        }
        if((tickCount+getId())%6!=0)return;
        if(!onGround() || isInWater() || isPassenger()){
            entityData.set(FRAME,DarkeyePose.AWAKE);
            return;
        }
        if(shelter(w,blockPosition())){
            getNavigation().stop();
            entityData.set(FRAME,DarkeyePose.REST);
        }else entityData.set(FRAME,DarkeyePose.AWAKE);
        for(var p:w.players()){
            if(p.distanceToSqr(this)>(p.isShiftKeyDown()?1.2:6.25) || p.isSpectator() || p.isCreative())continue;
            if(MiststarAggro.allows(this,p) && alarm(p) || delay>0)return;
        }
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        act((ServerLevel)level());
    }
    @Override public boolean hurt(DamageSource damage,float value){
        if(!super.hurt(damage,value))return false;
        if(isAlive() && !level().isClientSide && damage.getEntity() instanceof LivingEntity e)alarm(e);
        return true;
    }
    @Override protected SoundEvent getHurtSound(DamageSource damage){return SoundEvents.FOX_HURT;}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("FlareDelay",frame()>DarkeyePose.AWAKE?300:delay);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        delay=tag.getInt("FlareDelay");
        if(delay>0)entityData.set(FRAME,DarkeyePose.AWAKE);
    }
}
