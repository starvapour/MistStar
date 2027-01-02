package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GoldscaleButterfly extends FlyingMob {
    static final String ID="goldscale_butterfly",DROP=ID+"_wing";
    static final float WIDTH=.875f,HEIGHT=.5f,LIFT=.1f;
    private static final ResourceLocation GLADE=ResourceLocation.parse("miststar:indigo_glade");
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    static DeferredHolder<EntityType<?>, EntityType<GoldscaleButterfly>> TYPE;
    private int panic,turn;
    private Vec3 destination;
    private GoldscaleButterfly ahead;
    private boolean mist,folded;
    boolean folded(){return folded;}
    @Override public void aiStep(){
        super.aiStep();
        if(level().isClientSide)folded=!level().noCollision(this,getBoundingBox().expandTowards(getDeltaMovement().scale(2)).inflate(.18,0,.18));
    }
    static void register(){
        TYPE=Wildlife.animal(ID,GoldscaleButterfly::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.19));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    GoldscaleButterfly(EntityType<? extends GoldscaleButterfly> type,Level level){
        super(type,level);
        setNoGravity(true);
    }
    @Override public int getMaxSpawnClusterSize(){return 5;}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    static boolean habitat(EntityType<GoldscaleButterfly> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.isEmptyBlock(p) || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5)))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        return (w.getBiome(p).is(GLADE) || w.getBiome(p).is(RIVER)) && w.canSeeSky(p) && w.getRawBrightness(p,0)>=7
            && w.getEntitiesOfClass(GoldscaleButterfly.class,new AABB(p).inflate(44),Entity::isAlive).size()<6;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
            || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    boolean startled(){return panic>0;}
    private void scatter(Vec3 from){
        Vec3 away=position().subtract(from).multiply(1,0,1);
        if(away.lengthSqr()<.01)away=Vec3.directionFromRotation(0,getYRot());
        destination=position().add(away.normalize().scale(11)).add(0,4,0);
        ahead=null;panic=55;turn=0;
    }
    @Override public boolean hurt(DamageSource source,float damage){
        if(!super.hurt(source,damage))return false;
        if(level() instanceof ServerLevel w && source.getEntity()!=null){
            Vec3 from=source.getEntity().position();
            scatter(from);
            for(var b:w.getEntitiesOfClass(GoldscaleButterfly.class,getBoundingBox().inflate(8),
                    e->e!=this && e.isAlive() && e.hasLineOfSight(this)))b.scatter(from);
        }
        return true;
    }
    void order(ServerLevel w){
        ahead=null;
        for(var b:w.getEntitiesOfClass(GoldscaleButterfly.class,getBoundingBox().inflate(16),
            e->e.isAlive() && e.getId()<getId() && !e.startled() && e.hasLineOfSight(this))){
            if(ahead==null || b.getId()>ahead.getId())ahead=b;
        }
    }
    GoldscaleButterfly predecessor(){return ahead;}
    private void air(ServerLevel w){
        var p=blockPosition();
        if(DawnFog.time(w.getDayTime())==0 || !DawnFog.exposed(w,p)){mist=false;return;}
        int y=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ());
        int dy=p.getY()-y;
        var sample=p.atY(y+1);
        mist=dy>=0 && dy<=20 && DawnFog.strength(w,sample)>.04f;
        if(!mist || ahead!=null)return;
        if(w.getEntitiesOfClass(GoldscaleButterfly.class,getBoundingBox().inflate(12),
                b->b.isAlive() && !b.startled() && (b==this || b.ahead==this || b.ahead!=null && b.ahead.ahead==this)).size()<3)return;
        for(var viewer:w.players())if(!viewer.isSpectator() && distanceToSqr(viewer)<=28*28 && viewer.hasLineOfSight(this))
            Wildlife.award(viewer,"gilded_procession");
    }
    void glide(Vec3 goal,double speed){
        Vec3 delta=goal.subtract(position());
        if(horizontalCollision || isInWater())delta=delta.add(0,Math.abs(delta.y)+2,0);
        Vec3 v=getDeltaMovement().lerp(delta.normalize().scale(Math.min(speed,delta.length())),.34);
        if(!level().hasChunkAt(BlockPos.containing(position().add(v)))){
            turn=0;ahead=null;v=Vec3.ZERO;
        }
        if(v.horizontalDistanceSqr()>.00001){
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));setYBodyRot(getYRot());setYHeadRot(getYRot());
        }
        setDeltaMovement(v);move(MoverType.SELF,v);
    }
    @Override public void travel(Vec3 input){
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        if(panic>0){panic--;glide(destination,.24);return;}
        int phase=tickCount+getId();
        if(phase%40==0 || tickCount==1)order(w);
        if(phase%66==33)air(w);
        if(mist && phase%66==33 && DawnFog.exposed(w,blockPosition())){
            Vec3 side=Vec3.directionFromRotation(0,getYRot()+90);
            for(int sign:new int[]{-1,1}){
                var p=position().add(side.scale(.37*sign)).add(0,.12,0);
                if(w.hasChunkAt(BlockPos.containing(p)) && w.isEmptyBlock(BlockPos.containing(p)))w.sendParticles(ParticleTypes.CLOUD,p.x,p.y,p.z,0,side.x*sign,-.48,side.z*sign,.045);
            }
        }
        if(ahead!=null && (!ahead.isAlive() || ahead.level()!=w || distanceToSqr(ahead)>324 || phase%5==0 && !hasLineOfSight(ahead)))ahead=null;
        if(ahead!=null){
            Vec3 back=Vec3.directionFromRotation(0,ahead.getYRot()).scale(-1.55);
            glide(ahead.position().add(back).add(0,.12*Math.sin(phase*.11),0),.152);
            return;
        }
        if(--turn<=0 || destination==null || distanceToSqr(destination)<1 || horizontalCollision){
            double a=random.nextDouble()*Math.PI*2;
            int y=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ())+2+random.nextInt(5);
            destination=new Vec3(getX()+Math.cos(a)*12,Math.min(y,w.getMaxBuildHeight()-2),getZ()+Math.sin(a)*12);
            turn=115;
        }
        glide(destination,.116);
    }
}
