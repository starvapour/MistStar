package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class PulseBeast extends PathfinderMob implements Specimen.Animated {
    static final String ID="pulse_beast",DROP=ID+"_spine";
    static final float WIDTH=.875f,HEIGHT=.875f;
    static DeferredHolder<EntityType<?>, EntityType<PulseBeast>> TYPE;
    static final int WALK=0,HOWL=1,STOMP=2,FALL=3,SPENT=4;
    private static final ResourceLocation PLAINS=ResourceLocation.parse("miststar:prairie");
    private static final ResourceLocation WOODS=ResourceLocation.parse("miststar:moonlight_forest");
    private static final EntityDataAccessor<Integer> POSE_ID=SynchedEntityData.defineId(PulseBeast.class,EntityDataSerializers.INT);
    private int ticks,cooldown,second;
    private boolean defense;
    private float raised,lastRaised,down,lastDown;
    static void register(){
        TYPE=Wildlife.animal(ID,PulseBeast::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.225));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    PulseBeast(EntityType<? extends PulseBeast> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(POSE_ID,WALK);
    }
    int mode(){return entityData.get(POSE_ID);}
    int cooldown(){return cooldown;}
    int window(){return second;}
    float raised(float partial){return Mth.lerp(partial,lastRaised,raised);}
    float down(float partial){return Mth.lerp(partial,lastDown,down);}
    void preview(int form){
        raised=lastRaised=form==1?1:0;
        down=lastDown=form==2?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%3;
        lastRaised=raised;raised=Specimen.approach(raised,form==1?1:0,.12f);
        lastDown=down;down=Specimen.approach(down,form==2?1:0,.12f);
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(.38*getScale(),.05,.38*getScale());}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.54){
            @Override public boolean canUse(){return mode()==WALK && !LureInsect.frenzied(PulseBeast.this) && super.canUse();}
            @Override public boolean canContinueToUse(){return mode()==WALK && !LureInsect.frenzied(PulseBeast.this) && super.canContinueToUse();}
        });
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.86){
            @Override public boolean canUse(){return mode()==WALK && !LureInsect.frenzied(PulseBeast.this) && super.canUse();}
            @Override public boolean canContinueToUse(){return mode()==WALK && !LureInsect.frenzied(PulseBeast.this) && super.canContinueToUse();}
        });
    }
    static boolean lakeside(LevelReader w,BlockPos p){
        return BlockPos.findClosestMatch(p,7,2,b->w.hasChunkAt(b) && w.isWaterAt(b)
                && w.getFluidState(b.above()).isEmpty() && w.getBlockState(b.above()).isAir()).isPresent();
    }
    static boolean habitat(EntityType<PulseBeast> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                || !w.getFluidState(p).isEmpty() || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5)))return false;
        boolean space=false;
        for(var d:Direction.Plane.HORIZONTAL){
            if(clear(w,room(Vec3.atBottomCenterOf(p),d.toYRot(),1),null)){space=true;break;}
        }
        if(!space)return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        var biome=w.getBiome(p);
        return p.getY()>=w.getSeaLevel()-3 && w.getBlockState(p.below()).is(BlockTags.DIRT)
                && (biome.is(PLAINS) || biome.is(WOODS) && lakeside(w,p))
                && w.getEntitiesOfClass(PulseBeast.class,new AABB(p).inflate(36),Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    private static AABB room(Vec3 base,float yaw,float scale){
        var dir=Vec3.directionFromRotation(0,yaw);
        return EntityDimensions.scalable(WIDTH*scale,HEIGHT*scale).makeBoundingBox(base)
                .expandTowards(dir.scale(.38*scale)).expandTowards(dir.scale(-.26*scale));
    }
    AABB room(Vec3 base,float yaw){return room(base,yaw,getScale());}
    private static boolean clear(LevelReader w,AABB box,Entity self){
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(max) && w.getWorldBorder().isWithinBounds(min)
                && w.getWorldBorder().isWithinBounds(max) && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        if(!super.checkSpawnObstruction(w))return false;
        for(var d:Direction.Plane.HORIZONTAL){
            var box=room(position(),d.toYRot());
            if(!clear(w,box,this))continue;
            setYRot(d.toYRot());setYBodyRot(getYRot());setYHeadRot(getYRot());yBodyRotO=yBodyRot;
            return true;
        }
        return false;
    }
    @Override public void move(MoverType kind,Vec3 delta){
        if(kind==MoverType.SELF && level() instanceof ServerLevel w && delta.horizontalDistanceSqr()>.0001){
            var box=room(position().add(delta.x,0,delta.z),yBodyRot);
            if(!w.noCollision(this,box) && (w.noCollision(this,getBoundingBox().move(delta.x,0,delta.z)) || !w.noCollision(this,box.move(0,1,0)))){
                getNavigation().stop();delta=new Vec3(0,delta.y,0);
            }
        }
        super.move(kind,delta);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isAlive() && level() instanceof ServerLevel && source.getEntity() instanceof LivingEntity attacker
                && !(attacker instanceof Player p && (p.isCreative() || p.isSpectator())) && !isAlliedTo(attacker)
                && mode()==WALK && cooldown==0)defense=true;
        return true;
    }
    private void state(int mode,int duration){
        entityData.set(POSE_ID,mode);ticks=duration;
        if(mode!=WALK)getNavigation().stop();
    }
    // 同一距离在上方与侧面同样受影响，遮挡不阻断全向电磁脉冲
    void emit(ServerLevel w){
        if(w.getDifficulty()==Difficulty.PEACEFUL)return;
        for(var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(10),q->q!=this && q.isAlive() && !q.isSpectator())){
            if(distanceToSqr(e)>100 || e instanceof Player p && p.isCreative() || isAlliedTo(e))continue;
            if(!(e instanceof Player) && !(e instanceof Mob))continue;
            int duration=e instanceof AzureRunner?64:27;
            e.addEffect(new MobEffectInstance(MobEffects.CONFUSION,duration+47,0,false,false,true));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,duration,3,false,false,true));
            if(e instanceof Mob m)m.getNavigation().stop();
        }
    }
    void act(ServerLevel w){
        if(cooldown>0)cooldown--;
        if(second>0)second--;
        if(w.getDifficulty()==Difficulty.PEACEFUL || isInWater()){
            if(mode()!=WALK)state(WALK,0);
            defense=false;second=0;return;
        }
        if(mode()==WALK){
            if(!onGround())return;
            if(cooldown==0 && (defense || (tickCount+getId())%4==0 && LureInsect.frenzied(this))){
                defense=false;
                state(HOWL,11);
                playSound(SoundEvents.FOX_SCREECH,.84f,.72f);
            }else if(second>0 && getHealth()<=getMaxHealth()*.5f && LureInsect.frenzied(this)){
                state(FALL,7);
                second=0;
            }
            return;
        }
        getNavigation().stop();
        if(--ticks>0)return;
        switch(mode()){
            case HOWL->state(STOMP,3);
            case STOMP->{
                if(onGround()){
                    playSound(SoundEvents.HORSE_STEP,.76f,.71f);
                    emit(w);
                    cooldown=440;second=82;
                }
                state(WALK,0);
            }
            case FALL->{
                if(onGround() && LureInsect.frenzied(this)){
                    emit(w);cooldown=440;state(SPENT,24);
                }
                else state(WALK,0);
            }
            default->state(WALK,0);
        }
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!isAlive())return;
        if(level() instanceof ServerLevel w && !isNoAi())act(w);
        lastRaised=raised;lastDown=down;
        raised=Mth.clamp(raised+(mode()==HOWL?.13f:-.34f),0,1);
        down=Mth.clamp(down+(mode()==FALL || mode()==SPENT?.17f:-.11f),0,1);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("PulseCooldown",cooldown);tag.putInt("Aftershock",second);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        cooldown=tag.getInt("PulseCooldown");second=tag.getInt("Aftershock");
        state(WALK,0);defense=false;
    }
}
