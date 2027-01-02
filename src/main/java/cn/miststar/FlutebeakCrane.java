package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class FlutebeakCrane extends FlyingMob implements Specimen.Animated {
    static final String ID="flutebeak_crane",DROP=ID+"_flight_feather";
    static final float WIDTH=.75f,HEIGHT=1.1875f,SPAN=2.5f;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:moonlight_forest");
    private static final ResourceLocation GLADE=ResourceLocation.parse("miststar:indigo_glade");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(FlutebeakCrane.class,EntityDataSerializers.INT);
    static final int STAND=0,SING=1,FLY=2;
    static DeferredHolder<EntityType<?>, EntityType<FlutebeakCrane>> TYPE;
    private static final int[] NOTES={0,7,18,29,40};
    private static final float[] PITCH={.84f,1.00f,1.26f,1.122f,.944f};
    private int quiet=48,phrase,rest=172,alarm,reroute,travelTime;
    private Vec3 course=Vec3.ZERO;
    private BlockPos perch;
    private float open,lastOpen,mouth,lastMouth;
    static void register(){
        TYPE=Wildlife.animal(ID,FlutebeakCrane::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.22));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    FlutebeakCrane(EntityType<? extends FlutebeakCrane> type,Level w){
        super(type,w);setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,STAND);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){
        return EntityDimensions.scalable(WIDTH,HEIGHT).withEyeHeight(mode()==FLY?.68f:1.01f);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==MODE)refreshDimensions();
    }
    int mode(){return entityData.get(MODE);}
    float flight(float partial){return Mth.lerp(partial,lastOpen,open);}
    float song(float partial){return Mth.lerp(partial,lastMouth,mouth);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(MODE,form);
        open=lastOpen=form==FLY?1:0;
        mouth=lastMouth=form==SING?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%3;
        entityData.set(MODE,form);
        lastOpen=open;open=Specimen.approach(open,form==FLY?1:0,.12f);
        lastMouth=mouth;mouth=Specimen.approach(mouth,form==SING?1:0,.12f);
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    @Override public AABB getBoundingBoxForCulling(){return air(position(),getScale());}
    static AABB air(Vec3 at,float scale){
        return EntityDimensions.scalable(SPAN*scale,HEIGHT*scale).makeBoundingBox(at);
    }
    static boolean clear(LevelReader w,AABB box,Entity crane){
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(min) && !w.isOutsideBuildHeight(max)
                && w.getWorldBorder().isWithinBounds(min) && w.getWorldBorder().isWithinBounds(max)
                && w.noCollision(crane,box) && !w.containsAnyLiquid(box);
    }
    static boolean range(Holder<net.minecraft.world.level.biome.Biome> b){return b.is(FOREST) || b.is(GLADE);}
    static boolean habitat(EntityType<FlutebeakCrane> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!clear(w,air(Vec3.atBottomCenterOf(p),1),null))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        if(!range(w.getBiome(p)) || !w.canSeeSky(p))return false;
        int top=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return p.getY()>=top && p.getY()<=top+12 && p.getY()>=w.getSeaLevel()-3
                && w.getEntitiesOfClass(FlutebeakCrane.class,new AABB(p).inflate(40),Entity::isAlive).size()<2;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        return super.checkSpawnObstruction(w) && clear(w,air(position(),getScale()),this);
    }
    static boolean footing(LevelReader w,BlockPos p){
        var floor=p.below();
        return w.hasChunkAt(floor) && w.getFluidState(floor).isEmpty()
                && w.getBlockState(floor).isFaceSturdy(w,floor,Direction.UP);
    }
    private void fly(Vec3 direction,int frightened){
        if(mode()!=FLY)travelTime=0;
        phrase=0;perch=null;
        quiet=56+random.nextInt(60);alarm=frightened;
        entityData.set(MODE,FLY);
        course=direction.multiply(1,0,1).normalize();
        if(course.lengthSqr()<.1)course=Vec3.directionFromRotation(0,getYRot());
        reroute=20+random.nextInt(24);
    }
    private void startle(Vec3 pos){
        fly(position().subtract(pos),42);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isAlive() && !level().isClientSide)startle(source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    void sing(){
        if(mode()!=STAND || alarm>0 || !footing(level(),blockPosition()))return;
        entityData.set(MODE,SING);phrase=0;
    }
    static int note(int tick){
        for(int i=0;i<NOTES.length;i++)if(tick==NOTES[i])return i;
        return -1;
    }
    private void voice(){
        int i=note(phrase++);
        if(i>=0)playSound(SoundEvents.NOTE_BLOCK_FLUTE.value(),.84f,PITCH[i]);
        if(phrase>=53){
            phrase=0;entityData.set(MODE,STAND);quiet=160+random.nextInt(120);
        }
    }
    private void roost(ServerLevel w){
        if(!footing(w,blockPosition()) || Math.abs(getY()-blockPosition().getY())>.005 || isInWater()){
            fly(Vec3.directionFromRotation(0,getYRot()),0);return;
        }
        setDeltaMovement(Vec3.ZERO);
        if((tickCount+getId())%8==0){
            for(Player player:w.getEntitiesOfClass(Player.class,getBoundingBox().inflate(3))){
                if(!player.isSpectator() && !player.isCreative() && player.isSprinting()
                        && distanceToSqr(player)<9 && hasLineOfSight(player)){
                    startle(player.position());return;
                }
            }
        }
        if(mode()==SING){voice();return;}
        if(--rest<=0 && clear(w,air(position(),getScale()),this)){
            fly(Vec3.directionFromRotation(0,getYRot()+random.nextInt(80)-40),0);
        }else if(--quiet<=0)sing();
    }
    private void findPerch(ServerLevel w){
        for(int j=0;j<5;j++){
            var near=blockPosition().offset(random.nextInt(11)-5,0,random.nextInt(11)-5);
            if(!w.hasChunkAt(near))continue;
            var site=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,near);
            if(Math.abs(site.getY()-getY())>12 || !footing(w,site))continue;
            if(clear(w,air(Vec3.atBottomCenterOf(site),getScale()),this)){
                perch=site;return;
            }
        }
    }
    private void glide(ServerLevel w){
        travelTime++;
        if(alarm>0)alarm--;
        if(alarm==0 && travelTime>=96 && perch==null && travelTime%26==0)findPerch(w);
        if(perch!=null && (!footing(w,perch) || !clear(w,air(Vec3.atBottomCenterOf(perch),getScale()),this)))perch=null;
        Vec3 change;
        if(perch!=null){
            var to=Vec3.atBottomCenterOf(perch).subtract(position());
            if(to.lengthSqr()<.009){
                setPos(Vec3.atBottomCenterOf(perch));
                entityData.set(MODE,STAND);
                setDeltaMovement(Vec3.ZERO);
                perch=null;quiet=40+random.nextInt(48);rest=146+random.nextInt(100);
                return;
            }
            change=to.normalize().scale(Math.min(.167,to.length()));
        }else{
            if(--reroute<=0 && alarm==0){
                course=course.yRot((random.nextFloat()-.5f)*1.77f);reroute=34+random.nextInt(46);
            }
            var ahead=BlockPos.containing(position().add(course.scale(3)));
            int floor=w.hasChunkAt(ahead)?w.getHeight(Heightmap.Types.MOTION_BLOCKING,ahead.getX(),ahead.getZ()):getBlockY();
            double lift=floor+3.8+1.35*Math.sin(tickCount*.044)-getY();
            change=course.scale(alarm>0?.31:.178).add(0,Mth.clamp(lift*.12,-.18,.22),0);
        }
        var space=air(position(),getScale());
        if(!clear(w,space.expandTowards(change),this)){
            perch=null;course=course.yRot(1.72f);reroute=18;
            var rise=new Vec3(0,.16,0);
            if(clear(w,space.expandTowards(rise),this))change=rise;
            else if(isInWater() && w.noCollision(this,getBoundingBox().move(rise)))change=rise;
            else if(footing(w,blockPosition()) && Math.abs(getY()-blockPosition().getY())<.005){
                entityData.set(MODE,STAND);rest=60;alarm=0;setDeltaMovement(Vec3.ZERO);return;
            }else change=Vec3.ZERO;
        }
        if(change.horizontalDistanceSqr()>.00001){
            float facing=(float)Math.toDegrees(Math.atan2(-change.x,change.z));
            setYRot(Mth.rotLerp(.48f,getYRot(),facing));setYHeadRot(getYRot());setYBodyRot(getYRot());
        }
        setDeltaMovement(change);
        move(MoverType.SELF,change);
    }
    @Override public void travel(Vec3 input){
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if(!(level() instanceof ServerLevel w) || !isEffectiveAi())return;
        if(mode()==FLY)glide(w);else roost(w);
    }
    @Override public void tick(){
        super.tick();
        lastOpen=open;lastMouth=mouth;
        open=Mth.approach(open,mode()==FLY?1:0,.11f);
        mouth=Mth.approach(mouth,mode()==SING?1:0,.24f);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putBoolean("AirborneCrane",mode()==FLY);
        tag.putInt("FluteRest",Math.max(quiet,20));tag.putInt("PerchTicks",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        if(tag.getBoolean("AirborneCrane"))fly(Vec3.directionFromRotation(0,getYRot()),0);
        quiet=Math.max(20,tag.getInt("FluteRest"));rest=Math.max(40,tag.getInt("PerchTicks"));
    }
}
