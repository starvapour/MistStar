package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class AstralEyestalk extends PathfinderMob implements Specimen.Animated {
    static final String ID="astral_eyestalk",DROP=ID+"_mirror_scale";
    static final float WIDTH=.6875f,HEIGHT=.625f;
    static DeferredHolder<EntityType<?>, EntityType<AstralEyestalk>> TYPE;
    static final int CRAWL=0,UNFURL=1,FOCUS=2;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(AstralEyestalk.class,EntityDataSerializers.INT);
    private int phase,cooldown,seek;
    private boolean clearSky;
    private float open,lastOpen,aim,lastAim;

    static void register(){
        TYPE=Wildlife.animal(ID,AstralEyestalk::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,7).add(Attributes.MOVEMENT_SPEED,.143));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    AstralEyestalk(EntityType<? extends AstralEyestalk> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,CRAWL);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){
        return EntityDimensions.scalable(WIDTH,HEIGHT).withEyeHeight(mode()==FOCUS?.45f:mode()==UNFURL?.37f:.19f);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==MODE)refreshDimensions();
    }
    int mode(){return entityData.get(MODE);}
    int cooldown(){return cooldown;}
    float open(float partial){return Mth.lerp(partial,lastOpen,open);}
    float aim(float partial){return Mth.lerp(partial,lastAim,aim);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(MODE,form);
        open=lastOpen=form==CRAWL?0:1;
        aim=lastAim=form==FOCUS?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%3;
        entityData.set(MODE,form);
        lastOpen=open;open=Specimen.approach(open,form==CRAWL?0:1,.12f);
        lastAim=aim;aim=Specimen.approach(aim,form==FOCUS?1:0,.12f);
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(.34*getScale(),.03,.34*getScale());}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.72));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.72,95){
            @Override public boolean canUse(){return mode()==CRAWL && seek==0 && super.canUse();}
            @Override public boolean canContinueToUse(){return mode()==CRAWL && seek==0 && super.canContinueToUse();}
        });
    }
    static AABB room(Vec3 base,float yaw,float scale){
        var dir=Vec3.directionFromRotation(0,yaw);
        return EntityDimensions.scalable(WIDTH*scale,HEIGHT*scale).makeBoundingBox(base)
                .expandTowards(dir.scale(.17*scale)).expandTowards(dir.scale(-.302*scale));
    }
    private static boolean clear(LevelReader w,AABB box,Entity self){
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(min) && !w.isOutsideBuildHeight(max)
                && w.getWorldBorder().isWithinBounds(min) && w.getWorldBorder().isWithinBounds(max)
                && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static boolean range(Holder<Biome> b){return b.is(Ghostface.HOME);}
    static boolean habitat(EntityType<AstralEyestalk> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP))return false;
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION){
            if(p.getY()<w.getSeaLevel()-3 || !range(w.getBiome(p)) || !w.getBlockState(p.below()).is(BlockTags.DIRT)
                    || w.getEntitiesOfClass(AstralEyestalk.class,new AABB(p).inflate(36),Entity::isAlive).size()>=2)return false;
        }
        for(var d:Direction.Plane.HORIZONTAL)
            if(clear(w,room(Vec3.atBottomCenterOf(p),d.toYRot(),1),null))return true;
        return false;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        var b=blockPosition().below();
        if(!super.checkSpawnObstruction(w) || !w.getBlockState(b).isFaceSturdy(w,b,Direction.UP))return false;
        for(var d:Direction.Plane.HORIZONTAL){
            if(!clear(w,room(position(),d.toYRot(),getScale()),this))continue;
            setYRot(d.toYRot());setYBodyRot(getYRot());setYHeadRot(getYRot());yBodyRotO=yBodyRot;
            return true;
        }
        return false;
    }
    @Override public void move(MoverType kind,Vec3 delta){
        if(kind==MoverType.SELF && level() instanceof ServerLevel w && onGround() && !isInWater() && delta.horizontalDistanceSqr()>.00001){
            var box=room(position().add(delta.x,0,delta.z),yBodyRot,getScale());
            if(!clear(w,box,this) && (w.noCollision(this,getBoundingBox().move(delta.x,0,delta.z)) || !clear(w,box.move(0,1,0),this))){
                getNavigation().stop();seek=0;delta=new Vec3(0,delta.y,0);
            }
        }
        super.move(kind,delta);
    }
    private void retreat(int delay){
        entityData.set(MODE,CRAWL);phase=0;seek=0;clearSky=false;
        cooldown=Math.max(cooldown,delay);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isAlive() && level() instanceof ServerLevel){
            getNavigation().stop();retreat(180);
        }
        return true;
    }
    static boolean unobstructed(ServerLevel w,BlockPos p){
        return w.dimensionType().hasSkyLight() && w.canSeeSky(p) && RainbowDrake.openAbove(w,p)
                && !LocalWeather.obscured(w,p);
    }
    private void seekOpening(ServerLevel w){
        if(seek>0 || !getNavigation().isDone() || (tickCount+getId())%100!=0)return;
        var pos=BlockPos.findClosestMatch(blockPosition(),5,0,q->w.hasChunkAt(q) && w.canSeeSky(q)
                && w.getBlockState(q.below()).isFaceSturdy(w,q.below(),Direction.UP)
                && clear(w,room(Vec3.atBottomCenterOf(q),yBodyRot,getScale()),this) && unobstructed(w,q));
        if(pos.isPresent()){
            var p=pos.get();
            if(getNavigation().moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,.88))seek=90;
        }
    }
    void observe(boolean visible){
        if(cooldown>0){cooldown--;return;}
        if(!visible){
            if(mode()!=CRAWL)retreat(45);
            return;
        }
        if(mode()==CRAWL){
            seek=0;getNavigation().stop();
            entityData.set(MODE,UNFURL);phase=0;
        }
        phase++;
        if(phase==5 || phase==9 || phase==16 || phase==23 || phase==31 || phase==64)
            playSound(SoundEvents.TRIPWIRE_CLICK_ON,.19f,1.6f+(phase%5)*.05f);
        if(phase==23)entityData.set(MODE,FOCUS);
        if(phase>=117)retreat(220+random.nextInt(181));
    }
    private void animate(){
        lastOpen=open;lastAim=aim;
        if(mode()==CRAWL){
            aim=Math.max(0,aim-.16f);
            if(aim==0)open=Math.max(0,open-.11f);
        }else{
            open=Math.min(1,open+.06667f);
            if(mode()==FOCUS && open>=1)aim=Math.min(1,aim+.10f);
        }
    }
    @Override public void tick(){
        super.tick();
        if(level() instanceof ServerLevel w && isAlive() && !isNoAi()){
            if(seek>0)seek--;
            boolean night=w.isNight() && onGround() && !isInWater() && !Transit.lunar(w);
            if(!night || cooldown>0)clearSky=false;
            else if((tickCount+getId())%5==0){
                clearSky=unobstructed(w,blockPosition());
                if(!clearSky && !w.canSeeSky(blockPosition()) && mode()==CRAWL)seekOpening(w);
            }
            observe(night && clearSky);
        }
        animate();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putInt("StargazerRest",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);retreat(Mth.clamp(tag.getInt("StargazerRest"),0,400));
    }
}
