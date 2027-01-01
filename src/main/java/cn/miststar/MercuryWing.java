package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class MercuryWing extends FlyingMob implements Specimen.Animated {
    static final String ID="mercury_wing_butterfly",DROP=ID+"_observation";
    static final int FLIGHT=0,FOLDED=1,DANCE=2;
    static final float WIDTH=.39f,HEIGHT=.188f;
    static DeferredHolder<EntityType<?>, EntityType<MercuryWing>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(MercuryWing.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BLUR=SynchedEntityData.defineId(MercuryWing.class,EntityDataSerializers.INT);
    private Vec3 origin,danceCenter;
    private BlockPos perch;
    private UUID observer;
    private int elapsed,still,rest;
    private int evade;
    private Vec3 flight;
    private boolean collected;
    private float fold,oldFold;
    static void register(){
        TYPE=Wildlife.animal(ID,MercuryWing::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.23));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    MercuryWing(EntityType<? extends MercuryWing> type,Level level){
        super(type,level);noPhysics=true;setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,FLIGHT);b.define(BLUR,0);
    }
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType fluid){return false;}
    @Override protected boolean isAffectedByFluids(){return false;}
    @Override protected void doWaterSplashEffect(){}
    @Override public boolean isInWall(){return false;}
    @Override public boolean isPickable(){return entityData.get(BLUR)<4 && super.isPickable();}
    @Override public boolean isPushable(){return false;}
    @Override public boolean canBeLeashed(){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean isOnFire(){return false;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<48*48;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    static boolean habitat(EntityType<MercuryWing> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng){
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)return false;
        var box=type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p));
        return !w.isOutsideBuildHeight(p) && w.hasChunkAt(p) && w.getWorldBorder().isWithinBounds(p)
                && w.noCollision(box) && w.getFluidState(p).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    int mode(){return entityData.get(MODE);}
    float close(float t){return Mth.lerp(t,oldFold,fold);}
    float opacity(){return Math.max(0,1-entityData.get(BLUR)*.25f);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(MODE,form);oldFold=fold=form==FOLDED?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/76)%2;
        entityData.set(MODE,form);
        oldFold=fold;fold=Specimen.approach(fold,form==FOLDED?1:0,.11f);
    }
    @Override public void tick(){
        setAirSupply(getMaxAirSupply());
        super.tick();
        oldFold=fold;fold=Mth.clamp(fold+(mode()==FOLDED?.085f:-.13f),0,1);
    }
    // 调查器读出轨迹后短时环舞。银点只出现在这段动作与同名图鉴姿态。
    boolean signal(ServerPlayer player){
        if(!isAlive() || isNoAi() || isPassenger() || rest>0 || mode()==DANCE || opacity()<1
                || player.level()!=level() || !player.isAlive() || player.isSpectator()
                || !player.isHolding(Miststar.PDA.get()) || distanceToSqr(player)>256 || !player.hasLineOfSight(this))return false;
        observer=player.getUUID();danceCenter=position();perch=null;
        elapsed=still=0;entityData.set(MODE,DANCE);return true;
    }
    private boolean clear(ServerLevel w,Vec3 pos){
        var box=getBoundingBox().move(pos.subtract(position()));
        var a=BlockPos.containing(box.minX,box.minY,box.minZ);
        var b=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(a,b) && !w.isOutsideBuildHeight(a) && !w.isOutsideBuildHeight(b)
                && w.getWorldBorder().isWithinBounds(a) && w.getWorldBorder().isWithinBounds(b)
                && (w.dimension()!=Cocoon.KEY || Cocoon.island(a.getX(),a.getZ()) && Cocoon.island(b.getX(),b.getZ())
                     && pos.y>=Cocoon.surface(Mth.floor(pos.x),Mth.floor(pos.z)));
    }
    boolean flyTo(ServerLevel w,Vec3 target){
        var diff=target.subtract(position());
        var step=diff.scale(Math.min(1,.104/Math.max(.001,diff.length())));
        if(!clear(w,position().add(step)))return false;
        if(step.horizontalDistanceSqr()>.00001){
            float heading=(float)Math.toDegrees(Math.atan2(-step.x,step.z));
            setYRot(heading);setYBodyRot(heading);setYHeadRot(heading);
        }
        // 仅移动本体，不触碰途经方块，也不使用传送或跳跃。
        move(MoverType.SELF,step);
        return true;
    }
    private void endDance(ServerLevel w){
        var p=observer==null?null:w.getPlayerByUUID(observer);
        if(p instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()
                && distanceToSqr(player)<=256 && player.hasLineOfSight(this)){
            Wildlife.award(player,"reflection_without_you");
            if(!collected && !player.isCreative() && w.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)
                    && w.noCollision(this,getBoundingBox()) && !w.containsAnyLiquid(getBoundingBox())
                    && spawnAtLocation(Wildlife.get(DROP))!=null)collected=true;
        }
        observer=null;elapsed=0;rest=240;entityData.set(MODE,FLIGHT);
        entityData.set(BLUR,1);
    }
    private void dance(ServerLevel w){
        double a=elapsed*Math.PI/20;
        var goal=danceCenter.add(Math.sin(a)*.52,.35*(1-Math.cos(a)),Math.sin(2*a)*.24);
        flyTo(w,goal);
        if(++elapsed>80)endDance(w);
    }
    private void seekPerch(ServerLevel w){
        var p=blockPosition();
        for(int i=1;i<=4;i++){
            var q=p.below(i);
            if(w.isOutsideBuildHeight(q))break;
            if(!w.getBlockState(q).isFaceSturdy(w,q,Direction.UP))continue;
            var above=Vec3.atBottomCenterOf(q.above());
            if(clear(w,above) && w.isEmptyBlock(q.above()))perch=q;
            break;
        }
    }
    private void wander(ServerLevel w){
        if(++elapsed%220==145)seekPerch(w);
        if(perch!=null){
            if(!w.hasChunkAt(perch) || !w.getBlockState(perch).isFaceSturdy(w,perch,Direction.UP) || !w.isEmptyBlock(perch.above())){
                perch=null;still=0;entityData.set(MODE,FLIGHT);
            }else{
                var spot=Vec3.atBottomCenterOf(perch.above());
                if(!flyTo(w,spot)){perch=null;still=0;entityData.set(MODE,FLIGHT);return;}
                if(distanceToSqr(spot)<.0001){
                    entityData.set(MODE,FOLDED);
                    if(++still>=44){still=0;perch=null;entityData.set(MODE,FLIGHT);}
                }
                return;
            }
        }
        if(origin==null || distanceToSqr(origin)>36)origin=position();
        double a=(elapsed+getId()*7)*.028;
        var target=origin.add(1.2*Math.sin(a),1.03+.5*Math.sin(a*1.4),.67*Math.sin(2*a));
        if(!flyTo(w,target))origin=position();
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isAlive() && isEffectiveAi()){
            var from=source.getSourcePosition();
            flight=(from==null?getLookAngle():position().subtract(from)).multiply(1,0,1).normalize().scale(3).add(0,1,0);
            observer=null;perch=null;elapsed=still=0;evade=24;rest=Math.max(60,rest);
            entityData.set(MODE,FLIGHT);
        }
        return true;
    }

    @Override public void travel(Vec3 input){
        setDeltaMovement(Vec3.ZERO);
        if(!isEffectiveAi() || !isAlive() || isPassenger() || !(level() instanceof ServerLevel w))return;
        if(rest>0)rest--;
        if(evade>0){
            evade--;
            entityData.set(BLUR,Math.min(3,evade/3));
            if(!flyTo(w,position().add(flight)))flight=flight.yRot(Mth.HALF_PI);
            if(evade==0)origin=position();
            return;
        }
        if(mode()==DANCE){dance(w);return;}
        if(entityData.get(BLUR)>0){
            int t=rest>=232?241-rest:0;
            entityData.set(BLUR,Math.max(0,Math.min(t,10-t)));
        }
        wander(w);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putBoolean("Recorded",collected);t.putInt("Pause",rest);
        if(origin!=null){t.putDouble("OriginX",origin.x);t.putDouble("OriginY",origin.y);t.putDouble("OriginZ",origin.z);}
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);collected=t.getBoolean("Recorded");rest=Mth.clamp(t.getInt("Pause"),0,240);
        if(t.contains("OriginY"))origin=new Vec3(t.getDouble("OriginX"),t.getDouble("OriginY"),t.getDouble("OriginZ"));
        observer=null;perch=null;elapsed=still=0;entityData.set(MODE,FLIGHT);entityData.set(BLUR,0);
    }
}
