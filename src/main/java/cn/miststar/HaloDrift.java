package cn.miststar;

import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class HaloDrift extends FlyingMob implements Specimen.Animated {
    static final String ID="xiankong_halo",DROP=ID+"_grains";
    static final int CLOUD=0,SCATTER=1,RING=2,LIMIT=1200;
    static final float WIDTH=.884f,HEIGHT=.776f;
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:xiankong_mountain");
    static DeferredHolder<EntityType<?>, EntityType<HaloDrift>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(HaloDrift.class,EntityDataSerializers.INT);
    private int away,fear,turn,invitation,linger;
    private BlockPos tree;
    private Vec3 drift=Vec3.ZERO;
    private UUID guest;
    private InteractionHand hand;
    private float scatter,lastScatter,ring,lastRing;
    static void register(){
        TYPE=Wildlife.animal(ID,HaloDrift::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.22));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    HaloDrift(EntityType<? extends HaloDrift> type,Level level){
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(MODE,CLOUD);}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override protected void pushEntities(){}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<48*48;}
    int mode(){return entityData.get(MODE);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(MODE,form);
        lastRing=ring=form==RING?1:0;
        lastScatter=scatter=form==SCATTER?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%3;
        entityData.set(MODE,form);
        lastRing=ring;ring=Specimen.approach(ring,form==RING?1:0,.1f);
        lastScatter=scatter;scatter=Specimen.approach(scatter,form==SCATTER?1:0,.1f);
    }
    @Override public void tick(){
        super.tick();
        lastScatter=scatter;lastRing=ring;
        scatter=Mth.clamp(scatter+(mode()==SCATTER?.22f:-.065f),0,1);
        ring=Mth.clamp(ring+(mode()==RING?.095f:-.12f),0,1);
    }
    float open(float t){return Mth.lerp(t,lastScatter,scatter);}
    float curl(float t){return Mth.lerp(t,lastRing,ring);}
    static boolean habitat(EntityType<HaloDrift> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng){
        if(!ShimmerMoteColony.air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        if(!w.getBiome(p).is(HOME))return false;
        int h=p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ());
        return h>=0 && h<=7 && w.getEntitiesOfClass(HaloDrift.class,new AABB(p).inflate(24),Entity::isAlive).size()<2;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    // 聚到尚存的轮枝外围，不占用旧时代的贴枝陈列形态。
    static void beckon(ServerLevel w,BlockPos p){
        if(!w.getBiome(p).is(HOME) || !w.getBlockState(p).is(Shore.block("starphantom_tree_whorl")))return;
        for(var h:w.getEntitiesOfClass(HaloDrift.class,new AABB(p).inflate(13,8,13),Entity::isAlive)){
            if(h.tree==null || h.distanceToSqr(Vec3.atCenterOf(p))<=h.distanceToSqr(Vec3.atCenterOf(h.tree))){
                h.tree=p.immutable();h.linger=145;
            }
        }
    }
    boolean circling(BlockPos p){return linger>0 && p.equals(tree);}
    // 只让无主、未跟随雳震的瞬影虫选取视野里的游群，沿用原有冲刺碰撞。
    static Vec3 chase(SkyLife bug,Vec3 previous){
        if(!bug.young() || !bug.level().getBiome(bug.blockPosition()).is(HOME))return previous;
        return bug.level().getEntitiesOfClass(HaloDrift.class,bug.getBoundingBox().inflate(4),
                a->a.isAlive() && a.fear==0 && a.guest==null && bug.distanceToSqr(a)<=16 && bug.hasLineOfSight(a))
                .stream().min(Comparator.comparingDouble(h->bug.distanceToSqr(h))).map(HaloDrift::position).orElse(previous);
    }
    boolean crossed(SkyLife bug){
        if(!bug.young() || !bug.isAlive() || !bug.hasLineOfSight(this))return false;
        double y=bug.getBbHeight()*.5;
        var start=new Vec3(bug.xo,bug.yo+y,bug.zo);
        var end=bug.position().add(0,y,0);
        double d=start.distanceToSqr(end);
        if(d<.003 || d>3)return false;
        var b=getBoundingBox().inflate(-.09);
        return b.contains(end) || b.clip(start,end).isPresent();
    }
    private void disperse(Vec3 source){
        guest=null;invitation=0;
        fear=50;
        entityData.set(MODE,SCATTER);
        var v=position().subtract(source);
        if(v.lengthSqr()<.01)v=Vec3.directionFromRotation(-10,random.nextFloat()*360);
        drift=v.normalize().scale(.065);
        turn=18;
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(level() instanceof ServerLevel && isAlive())disperse(source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    private boolean visible(Player p,InteractionHand h){
        return p!=null && p.isAlive() && !p.isSpectator() && !p.isUnderWater() && p.level()==level()
                && distanceToSqr(p)<=20.25 && p.getItemInHand(h).isEmpty() && p.hasLineOfSight(this);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand h){
        if(!isAlive() || isNoAi() || !visible(p,h) || guest!=null || away>=LIMIT-100)return super.mobInteract(p,h);
        if(!level().isClientSide){
            guest=p.getUUID();hand=h;invitation=100;
            fear=0;turn=0;
            entityData.set(MODE,CLOUD);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    Vec3 fingertip(Player p){
        double side=(p.getMainArm()==HumanoidArm.RIGHT)==(hand==InteractionHand.MAIN_HAND)?.24:-.24;
        var right=Vec3.directionFromRotation(0,p.getYRot()+90);
        return p.getEyePosition().add(p.getLookAngle().scale(.76)).add(right.scale(side)).add(0,-.30-getBbHeight()*.5,0);
    }
    private Vec3 guide(Player p){
        if(--invitation<=0 || !visible(p,hand)){
            guest=null;turn=0;entityData.set(MODE,CLOUD);return Vec3.ZERO;
        }
        var diff=fingertip(p).subtract(position());
        if(diff.lengthSqr()<.018){
            if(mode()!=RING)Wildlife.award(p,"ring_on_a_finger");
            entityData.set(MODE,RING);
        }else if(diff.lengthSqr()>.15)entityData.set(MODE,CLOUD);
        return diff.scale(Math.min(.42,.125/Math.max(.001,diff.length())));
    }
    private Vec3 wander(ServerLevel w){
        if(--turn<=0){
            turn=23+random.nextInt(21);
            int floor=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,getBlockX(),getBlockZ());
            var dir=Vec3.directionFromRotation(0,random.nextFloat()*360);
            double rise=Mth.clamp((floor+1+random.nextDouble()*3-getY())*.017,-.03,.03);
            drift=dir.scale(.033).add(0,rise,0);
            if(tree!=null && fear==0){
                var c=Vec3.atCenterOf(tree);
                var out=position().subtract(c).multiply(1,0,1).normalize();
                var goal=c.add(out.scale(4.1)).add(-out.z*1.6,-1.3,out.x*1.6);
                drift=goal.subtract(position()).normalize().scale(.046);
            }
        }
        return drift;
    }
    @Override public void travel(Vec3 input){
        setDeltaMovement(Vec3.ZERO);
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w) || !isAlive())return;
        boolean home=w.getBiome(blockPosition()).is(HOME);
        if(home)away=0;
        else if(++away>=LIMIT){discard();return;}
        if(isPassenger()){guest=null;entityData.set(MODE,away>=LIMIT-100?SCATTER:CLOUD);return;}
        if(tree!=null && (--linger<=0 || !home || !w.hasChunkAt(tree)
                || !w.getBlockState(tree).is(Shore.block("starphantom_tree_whorl")))){tree=null;turn=0;}
        if(fear>0 && --fear==0)entityData.set(MODE,CLOUD);
        if(away>=LIMIT-100){
            guest=null;entityData.set(MODE,SCATTER);
        }else if(fear==0){
            if(guest==null && mode()==SCATTER)entityData.set(MODE,CLOUD);
            for(var bug:w.getEntitiesOfClass(SkyLife.class,getBoundingBox().inflate(1.7),SkyLife::young)){
                if(crossed(bug)){disperse(bug.position());break;}
            }
        }
        var step=guest==null?wander(w):guide(w.getPlayerByUUID(guest));
        if(step.lengthSqr()<.000001)return;
        var box=getBoundingBox().expandTowards(step);
        var next=BlockPos.containing(position().add(step));
        if(!ShimmerMoteColony.air(w,box,this) || home && !w.getBiome(next).is(HOME)){
            turn=0;return;
        }
        move(MoverType.SELF,step);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("Away",away);t.putInt("Flee",fear);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        away=Mth.clamp(t.getInt("Away"),0,LIMIT);
        fear=Mth.clamp(t.getInt("Flee"),0,50);
        guest=null;invitation=0;tree=null;linger=0;turn=0;
        entityData.set(MODE,fear>0 || away>=LIMIT-100?SCATTER:CLOUD);
    }
}
