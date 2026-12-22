package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

// The core tracks the midpoint, not the skull. Never load chunks on behalf of a distant segment.
final class CanopyFanbackGiant extends FlyingMob implements FlyingAnimal {
    static final String ID="canopy_fanback_giant",DROP=ID+"_observation";
    static final float RADIUS=5.4375f,HEIGHT=9.875f,HALF=160.4375f;
    static DeferredHolder<EntityType<?>, EntityType<CanopyFanbackGiant>> TYPE;
    private static final EntityDataAccessor<Byte> MOTION=SynchedEntityData.defineId(CanopyFanbackGiant.class,EntityDataSerializers.BYTE);
    private final Section[] sections=new Section[54];
    private float tuck,oldTuck,jaw,oldJaw,stride,oldStride;
    private int alarm,chew,lift,glide,obstruction=-1;
    int focus;
    static void register(){
        TYPE=Wildlife.animal(ID,CanopyFanbackGiant::new,4.375f,6.625f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,320).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof CanopyFanbackGiant giant){
                if(!allowed(event.getSpawnType()) || !room(giant.level(),giant.position(),giant))event.setSpawnCancelled(true);
                else giant.align();
            }
        });
    }
    CanopyFanbackGiant(EntityType<? extends CanopyFanbackGiant> type,Level w){
        super(type,w);
        setNoGravity(true);
        for(int i=0;i<sections.length;i++)sections[i]=new Section(this,i);
        setId(ENTITY_COUNTER.getAndAdd(sections.length+1)+1);
    }
    @Override public void setId(int id){
        super.setId(id);
        if(sections!=null)for(int i=0;i<sections.length;i++)if(sections[i]!=null)sections[i].setId(id+i+1);
    }
    @Override public boolean isMultipartEntity(){return true;}
    @Override public Section[] getParts(){return sections;}
    static final class Section extends PartEntity<CanopyFanbackGiant>{
        final int index;
        Section(CanopyFanbackGiant owner,int index){super(owner);this.index=index;refreshDimensions();}
        @Override protected void defineSynchedData(SynchedEntityData.Builder b){}
        @Override protected void addAdditionalSaveData(CompoundTag t){}
        @Override protected void readAdditionalSaveData(CompoundTag t){}
        @Override public EntityDimensions getDimensions(Pose p){
            return index==53?EntityDimensions.scalable(2.375f,2.25f):EntityDimensions.scalable(5.9375f,index==0?7.1875f:5f);
        }
        @Override public boolean isPickable(){return getParent().isAlive();}
        @Override public boolean is(Entity other){return this==other || getParent()==other;}
        @Override public boolean hurt(DamageSource source,float amount){return getParent().hurt(source,amount);}
    }
    void align(){
        for(var p:sections){
            double dz=p.index==0?-157:p.index==53?158.86:-151+(p.index-1)*6;
            double dy=p.index==0?1.52:p.index==53?2.93:1.54;
            p.xo=p.getX();p.yo=p.getY();p.zo=p.getZ();
            p.setPos(getX(),getY()+dy,getZ()+dz);
            if(p.index<53)p.setBoundingBox(p.getDimensions(Pose.STANDING).makeBoundingBox(p.position()).inflate(0,0,.0625));
        }
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(MOTION,(byte)0);}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType fluid){return false;}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public boolean isFlying(){return (entityData.get(MOTION)&1)!=0;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<320*320;}
    @Override public AABB getBoundingBoxForCulling(){return volume(position());}
    static AABB volume(Vec3 base){
        return new AABB(base.x-RADIUS,base.y,base.z-HALF,base.x+RADIUS,base.y+HEIGHT,base.z+HALF);
    }
    static boolean loaded(LevelReader w,AABB box){
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return !w.isOutsideBuildHeight(lo) && !w.isOutsideBuildHeight(hi) && w.getWorldBorder().isWithinBounds(lo)
                && w.getWorldBorder().isWithinBounds(hi) && w.hasChunksAt(lo.offset(-1,0,-1),hi.offset(1,0,1));
    }
    static boolean clear(LevelReader w,AABB box,Entity self){
        return loaded(w,box) && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static boolean room(LevelReader w,Vec3 base,Entity self){
        var box=volume(base);
        return clear(w,box,self) && w instanceof Level world && world.getEntitiesOfClass(CanopyFanbackGiant.class,box.inflate(RADIUS,HEIGHT,HALF),
                e->e!=self && e.isAlive() && volume(e.position()).intersects(box)).isEmpty();
    }
    static boolean allowed(MobSpawnType why){
        return why==MobSpawnType.COMMAND || why==MobSpawnType.SPAWN_EGG || why==MobSpawnType.DISPENSER;
    }
    static boolean habitat(EntityType<CanopyFanbackGiant> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r){
        return allowed(why) && room(w,Vec3.atBottomCenterOf(p),null);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return room(w,position(),this);}
    void preview(int form){
        if(!isAddedToLevel()){
            focus=form;
            if(form==2)oldTuck=tuck=1;
        }
    }
    float fold(float f){return Mth.lerp(f,oldTuck,tuck);}
    float bite(float f){return focus==1?.5f+.5f*Mth.sin((tickCount+f)*.12f):Mth.lerp(f,oldJaw,jaw);}
    float step(float f){return Mth.lerp(f,oldStride,stride);}
    @Override public void tick(){
        super.tick();
        align();
        oldTuck=tuck;oldJaw=jaw;oldStride=stride;
        tuck=Mth.approach(tuck,isFlying()?1:0,.1f);
        jaw=Mth.approach(jaw,(entityData.get(MOTION)&2)!=0?1:0,.08f);
        stride=Mth.approach(stride,(entityData.get(MOTION)&4)!=0?1:0,.15f);
    }
    @Override public boolean hurt(DamageSource damage,float amount){
        if(!super.hurt(damage,amount))return false;
        alarm=70;
        chew=0;
        return true;
    }
    // Only the newly swept slab needs voxel checks. Keep a staggered recheck of the interior.
    static AABB slab(AABB box,double dy,double dz){
        if(dy>0)return new AABB(box.minX,box.maxY,box.minZ,box.maxX,box.maxY+dy,box.maxZ);
        if(dy<0)return new AABB(box.minX,box.minY+dy,box.minZ,box.maxX,box.minY,box.maxZ);
        return new AABB(box.minX,box.minY,box.minZ+dz,box.maxX,box.maxY,box.minZ);
    }
    boolean advance(double dy,double dz){
        var old=volume(position());
        if(!loaded(level(),old.move(0,dy,dz)) || !clear(level(),slab(old,dy,dz),this))return false;
        move(MoverType.SELF,new Vec3(0,dy,dz));
        return true;
    }
    private boolean browse(ServerLevel w){
        var p=blockPosition().north(161).above(4);
        for(int y=-2;y<=2;y++){
            var q=p.above(y);
            if(w.hasChunkAt(q) && w.getBlockState(q).is(BlockTags.LEAVES))return true;
        }
        return false;
    }
    private void wind(ServerLevel w){
        for(int i=0;i<4;i++){
            var p=sections[1+(tickCount/4+13*i)%52];
            if(w.hasChunkAt(p.blockPosition()))
                w.sendParticles(ParticleTypes.CLOUD,p.getX()+(i%2==0?-4:4),p.getY()+.8,p.getZ(),3,.55,.16,.65,.055);
        }
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if(tickCount%4!=0)return;
        var box=volume(position());
        if(!loaded(w,box)){entityData.set(MOTION,(byte)(isFlying()?1:0));return;}
        boolean flying=isFlying();
        int slice=obstruction>=0?obstruction:(tickCount/4)%32;
        double start=box.minZ+slice*10;
        if(!clear(w,new AABB(box.minX,box.minY,start,box.maxX,box.maxY,slice==31?box.maxZ:start+10),this)){
            obstruction=slice;
            entityData.set(MOTION,(byte)(flying?1:0));
            return;
        }
        obstruction=-1;
        if(tickCount%20==0 || tickCount==4){
            flying=clear(w,slab(box,-.0625,0),this);
            if(!flying && chew==0 && alarm==0 && browse(w))chew=28;
            if(!flying && chew==0 && (alarm>0 || tickCount%720==0)){
                lift=12;glide=24;
            }
        }
        if(alarm>0)alarm=Math.max(0,alarm-4);
        if(chew>0)chew=Math.max(0,chew-4);
        boolean moved=false;
        if(lift>0){
            if(advance(.25,0)){lift--;flying=true;}else{lift=glide=0;}
        }else if(flying && glide==0){
            if(advance(-.25,0)){if(tickCount%12==0)wind(w);}
            else {
                flying=false;
                var head=sections[0];
                if(w.hasChunkAt(head.blockPosition()))w.playSound(null,head.getX(),head.getY(),head.getZ(),
                        SoundEvents.RAVAGER_ROAR,SoundSource.NEUTRAL,1.25f,.68f);
            }
        }else if(chew==0){
            if(glide>0)glide--;
            moved=advance(0,alarm>0?-.56:flying?-.48:-.23);
        }
        entityData.set(MOTION,(byte)((flying?1:0)|(chew>0?2:0)|(moved&&!flying?4:0)));
    }
}
