package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** One locally cohesive sample. The expendable bodies are not separate species or people. */
final class MistFen extends PathfinderMob {
    static final String ID="living_mist_fen",DROP=ID+"_observation";
    static final float WIDTH=1.4375f,LOW=1.875f,HIGH=2.6875f,FLOOR=.75f;
    static final int IDLE=0,WALK=1,CLASH=2,PAUSE=3,LOOSE=4,STOP_AT=32,STRIKE=122,END=132;
    static DeferredHolder<EntityType<?>, EntityType<MistFen>> TYPE;
    private static final EntityDataAccessor<Integer> FRAME=SynchedEntityData.defineId(MistFen.class,EntityDataSerializers.INT);
    private UUID paired;
    private int ticks,rest,loose,moveFor,wait,repair;
    private boolean tried;
    private Vec3 stride=Vec3.ZERO;

    static void register(){
        TYPE=Wildlife.animal(ID,MistFen::new,WIDTH,LOW,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,34).add(Attributes.ARMOR,6).add(Attributes.KNOCKBACK_RESISTANCE,1)
                .add(Attributes.MOVEMENT_SPEED,.16));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    MistFen(EntityType<? extends MistFen> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(FRAME,0);}
    @Override public boolean removeWhenFarAway(double d){return false;}
    @Override public boolean canBeLeashed(){return false;}
    @Override public AABB getBoundingBoxForCulling() {
        return mode()==CLASH?getBoundingBox().inflate(1.8*getScale(),0,1.8*getScale()):getBoundingBox();
    }
    @Override public boolean isPushable(){return false;}
    @Override protected void pushEntities(){}
    int mode(){return entityData.get(FRAME)&7;}
    boolean mask(){return (entityData.get(FRAME)&8)!=0;}
    boolean joined(){return paired!=null;}
    private void pose(boolean tall,int state){entityData.set(FRAME,(tall?8:0)+state);}
    void preview(int form){
        if(!isAddedToLevel())pose(form==0 || form==2,form==3?LOOSE:form==2?CLASH:WALK);
    }
    @Override public EntityDimensions getDefaultDimensions(Pose p) {
        if(mode()==LOOSE)return EntityDimensions.scalable(WIDTH,FLOOR).withEyeHeight(.36f);
        return mask()?EntityDimensions.scalable(WIDTH,HIGH).withEyeHeight(2.34f):super.getDefaultDimensions(p);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==FRAME)refreshDimensions();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FenMask",mask());tag.putInt("FenLoose",mode()==LOOSE?Math.max(1,loose):0);
        tag.putInt("FenRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        tried=true;paired=null;ticks=0;
        loose=Math.clamp(tag.getInt("FenLoose"),0,80);
        rest=Math.clamp(tag.getInt("FenRest"),20,280);
        pose(tag.getBoolean("FenMask"),loose>0?LOOSE:IDLE);
    }
    static boolean habitat(EntityType<MistFen> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)return false;
        return CanopyFanbackGiant.clear(w,type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5),null)
                && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    boolean form(boolean tall){
        if(!isAlive() || joined())return false;
        var box=EntityDimensions.scalable(WIDTH,tall?HIGH:LOW).scale(getScale()).makeBoundingBox(position());
        if(!CanopyFanbackGiant.clear(level(),box,this) || !level().getEntitiesOfClass(LivingEntity.class,box,e->e!=this && e.isAlive()).isEmpty())
            return false;
        tried=true;loose=0;
        pose(tall,IDLE);
        return true;
    }
    private MistFen peer(){
        return paired!=null && level() instanceof ServerLevel w && w.getEntity(paired) instanceof MistFen other?other:null;
    }
    private static boolean valid(MistFen a,MistFen b) {
        return b!=null && a!=b && b.level()==a.level() && a.isAlive() && b.isAlive() && !a.isRemoved() && !b.isRemoved()
                && !a.isNoAi() && !b.isNoAi() && !a.isPassenger() && !b.isPassenger()
                && a.mode()!=LOOSE && b.mode()!=LOOSE && Math.abs(a.getY()-b.getY())<1.5 && a.distanceToSqr(b)<=6*6
                && CanopyFanbackGiant.loaded(a.level(),a.getBoundingBox().minmax(b.getBoundingBox()))
                && a.hasLineOfSight(b) && b.hasLineOfSight(a);
    }
    boolean engage(MistFen b) {
        if (!valid(this,b) || joined() || b.joined() || rest>0 || b.rest>0)return false;
        if (mask()==b.mask() && !form(!mask()) && !b.form(!b.mask()))return false;
        face(b);b.face(this);
        paired=b.getUUID();b.paired=getUUID();
        ticks=b.ticks=0;
        pose(mask(),CLASH);b.pose(b.mask(),CLASH);
        playSound(SoundEvents.PHANTOM_SWOOP,.32f,.62f);
        return true;
    }
    private void face(MistFen b) {
        float yaw=(float)Math.toDegrees(Math.atan2(getX()-b.getX(),b.getZ()-getZ()));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        getNavigation().stop();
        setDeltaMovement(0,getDeltaMovement().y,0);
    }
    private void release(int delay) {
        paired=null;ticks=moveFor=0;rest=delay;
        if(mode()!=LOOSE)pose(mask(),IDLE);
    }
    private void cancel() {
        var other=peer();
        if(other!=null && getUUID().equals(other.paired))other.release(80);
        release(80);
    }
    @Override public void die(DamageSource s) {if(joined())cancel();super.die(s);}
    @Override public boolean hurt(DamageSource source,float amount) {
        if(!super.hurt(source,amount))return false;
        if(!level().isClientSide && isAlive())repair=15;
        return true;
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        var sample=p.getItemInHand(hand);
        if(!sample.is(Wildlife.get(DROP)))return super.mobInteract(p,hand);
        if(!isAlive() || mode()==LOOSE || getHealth()>=getMaxHealth())return InteractionResult.PASS;
        if(!level().isClientSide) {
            heal(6);sample.consume(1,p);
            playSound(SoundEvents.SLIME_SQUISH_SMALL,.31f,.65f);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    boolean step(Vec3 d){
        var next=getBoundingBox().move(d);
        if(!CanopyFanbackGiant.clear(level(),getBoundingBox().minmax(next),this))return false;
        var floor=BlockPos.containing(position().add(d)).below();
        if(!level().getBlockState(floor).isFaceSturdy(level(),floor,Direction.UP)
                || level().dimension()==Cocoon.KEY && (!Cocoon.island(floor.getX(),floor.getZ()) || floor.getY()<66))return false;
        move(MoverType.SELF,d);
        return true;
    }
    private void duel(){
        var b=peer();
        if(!valid(this,b) || !getUUID().equals(b.paired)) {cancel();return;}
        if(getId()>b.getId())return;
        b.ticks=++ticks;
        face(b);b.face(this);
        if (ticks==STOP_AT) {
            pose(mask(),PAUSE);b.pose(b.mask(),PAUSE);
        } else if(ticks==STRIKE) {
            pose(mask(),CLASH);b.pose(b.mask(),CLASH);
        } else if(ticks==END) {
            var loser=getHealth()<b.getHealth() || getHealth()==b.getHealth() && random.nextBoolean()?this:b;
            release(240);b.release(240);
            loser.pose(loser.mask(),LOOSE);loser.loose=80;
            loser.playSound(SoundEvents.SLIME_SQUISH_SMALL,.28f,.79f);
        } else if (ticks<STOP_AT || ticks>STRIKE) {
            var direction=b.position().subtract(position()).multiply(1,0,1).normalize();
            if (distanceToSqr(b)>2.25*2.25) {
                step(direction.scale(.075));b.step(direction.scale(-.075));
            } else if(ticks<10) b.step(direction.yRot(1.57f).scale(.046));
        }
    }
    void advance(){
        if(!isAlive())return;
        if(joined()){duel();return;}
        if(rest>0)rest--;
        if(mode()==LOOSE){
            if (--loose<=0 && !form(!mask()) && !form(mask()))loose=12;
            return;
        }
        if(!tried){tried=true;if(random.nextBoolean())form(true);}
        if(getHealth()<getMaxHealth() && --repair<=0){heal(1);repair=14;}
        if(rest==0 && (tickCount+getId())%15==0) {
            var near=level().getEntitiesOfClass(MistFen.class,getBoundingBox().inflate(5,1,5),
                    m->m!=this && m.isAlive() && !m.joined() && m.mode()!=LOOSE && m.rest==0);
            for(var b:near)if(engage(b))return;
        }
        if(!onGround()){pose(mask(),IDLE);return;}
        if(wait>0){wait--;pose(mask(),IDLE);return;}
        if(moveFor--<=0) {
            if(level().dimension()==Cocoon.KEY && position().horizontalDistanceSqr()>22*22)
                stride=new Vec3(-getX(),0,-getZ()).normalize().yRot(.56f);
            else stride=Vec3.directionFromRotation(0,getYRot()+(random.nextFloat()-.5f)*225);
            moveFor=40+random.nextInt(53);
            wait=12+random.nextInt(26);
            pose(mask(),IDLE);
            return;
        }
        float yaw=(float)Math.toDegrees(Math.atan2(-stride.x,stride.z));
        setYRot(Mth.approachDegrees(getYRot(),yaw,9));setYBodyRot(getYRot());setYHeadRot(getYRot());
        if(step(stride.scale(mask()?.053:.046)))pose(mask(),WALK);
        else {moveFor=0;pose(mask(),IDLE);}
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        advance();
    }
}
