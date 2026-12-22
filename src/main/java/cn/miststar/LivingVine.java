package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class LivingVine extends PathfinderMob {
    static final String ID="living_vine_octopod",DROP=ID+"_scale_sample",FOLIO=ID+"_branch_swing_folio";
    static final float WIDTH=.92f,HEIGHT=.33f,HIGH=.9f;
    static final int GROUND=0,FLAT=1,CLIMB=2,HANG=3;
    private static final ResourceLocation RAIN=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDimensions TALL=EntityDimensions.scalable(WIDTH,HIGH).withEyeHeight(.58f);
    private static final EntityDimensions LOW=EntityDimensions.scalable(.6f,.218f).withEyeHeight(.128f);
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(LivingVine.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(LivingVine.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Direction> FACE=SynchedEntityData.defineId(LivingVine.class,EntityDataSerializers.DIRECTION);
    private BlockPos branch,goal,last;
    private int rest,escape,glide;
    LivingVine(EntityType<? extends LivingVine> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(MODE,GROUND);b.define(STEP,0);b.define(FACE,Direction.SOUTH);
    }
    int mode(){return entityData.get(MODE);}
    int step(){return entityData.get(STEP);}
    Direction face(){return entityData.get(FACE);}
    void preview(int form){
        entityData.set(MODE,form);
        entityData.set(STEP,form==HANG?6:0);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){
        return mode()==FLAT?LOW:mode()>=CLIMB?TALL:super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==MODE)refreshDimensions();
    }
    @Override protected NarrowNavigation createNavigation(Level w){return new NarrowNavigation(this,w);}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.45));
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.9,54){
            @Override public boolean canUse(){return mode()==GROUND && super.canUse();}
            @Override public boolean canContinueToUse(){return mode()==GROUND && super.canContinueToUse();}
        });
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean isPushable(){return mode()<CLIMB;}
    @Override protected void pushEntities(){if(mode()<CLIMB)super.pushEntities();}
    @Override public boolean causeFallDamage(float d,float factor,DamageSource src){
        return super.causeFallDamage(Math.max(0,d-4),factor,src);
    }
    static Vec3 perch(BlockPos b){return Vec3.atBottomCenterOf(b).add(0,-HIGH,0);}
    static boolean grip(LevelReader w,BlockPos b){
        if(!w.hasChunkAt(b) || w.isOutsideBuildHeight(b) || !w.getWorldBorder().isWithinBounds(b))return false;
        var wood=w.getBlockState(b);
        return (wood.is(BlockTags.LOGS) || wood.is(BlockTags.LEAVES)) && wood.isCollisionShapeFullBlock(w,b)
                && w.getFluidState(b.below()).isEmpty() && w.noCollision(TALL.makeBoundingBox(perch(b)));
    }
    static boolean habitat(EntityType<LivingVine> t,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.getFluidState(p).isEmpty() || !w.getWorldBorder().isWithinBounds(p))return false;
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION){
            if(!w.getBiome(p).is(RAIN) || w.getEntitiesOfClass(LivingVine.class,new AABB(p).inflate(20),Entity::isAlive).size()>=3)return false;
            var floor=w.getBlockState(p.below());
            if(!floor.is(BlockTags.DIRT) && !floor.is(BlockTags.BASE_STONE_OVERWORLD) && !floor.is(BlockTags.LEAVES)
                    && !floor.is(BlockTags.LOGS) && !grip(w,p.above()))return false;
        }
        return grip(w,p.above()) || w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                && w.noCollision(EntityDimensions.scalable(WIDTH,HEIGHT).makeBoundingBox(Vec3.atBottomCenterOf(p)));
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return super.checkSpawnRules(w,reason);
        return w instanceof ServerLevelAccessor level && habitat(Wildlife.LIVING_VINE.get(),level,reason,blockPosition(),random);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData group){
        if(grip(w,blockPosition().above()))hang(blockPosition().above());
        return super.finalizeSpawn(w,d,reason,group);
    }
    private void cling(int posture,Direction dir){
        getNavigation().stop();
        entityData.set(FACE,dir);entityData.set(MODE,posture);entityData.set(STEP,0);
        fallDistance=0;setDeltaMovement(Vec3.ZERO);
    }
    void hang(BlockPos b){
        branch=b.immutable();goal=null;
        cling(HANG,face());setPos(perch(b));
        rest=5+random.nextInt(12);
    }
    void release(){
        branch=goal=null;
        entityData.set(MODE,GROUND);entityData.set(STEP,0);
        rest=16;
    }
    private boolean free(BlockPos b){
        return grip(level(),b) && level().noCollision(this,getBoundingBox().expandTowards(perch(b).subtract(position())))
                && level().getEntitiesOfClass(LivingVine.class,new AABB(b).inflate(2),v->v!=this && v.isAlive()
                && (b.equals(v.goal) || b.equals(v.branch) || v.getBoundingBox().intersects(new AABB(b.below())))).isEmpty();
    }
    boolean swing(Direction dir){
        if(branch==null || goal!=null || !dir.getAxis().isHorizontal())return false;
        var b=branch.relative(dir);
        if(!free(b))return false;
        entityData.set(FACE,dir);goal=b;
        return true;
    }
    void advance(){
        // 换枝期间按实际当前位置检查余程，断枝或受阻就松手
        if(branch==null || !grip(level(),branch) || !position().closerThan(perch(branch)
                .add(Vec3.atLowerCornerOf(face().getNormal()).scale(step()/12.)),.02)){
            release();return;
        }
        if(goal!=null){
            if(!free(goal)){release();return;}
            int next=step()+1;
            setPos(perch(branch).lerp(perch(goal),next/12.));
            entityData.set(STEP,next);
            if(next==12){last=branch;hang(goal);}
            return;
        }
        if(rest>0){rest--;return;}
        int offset=random.nextInt(4);
        for(int i=0;i<4;i++){
            var d=Direction.from2DDataValue((offset+i)%4);
            if(!branch.relative(d).equals(last) && swing(d))return;
        }
        if(last!=null){last=null;rest=8;}
        else if(random.nextInt(4)==0)release();
        else rest=30;
    }
    private boolean wall(Direction dir){
        var p=BlockPos.containing(position().add(0,.42,0).add(Vec3.atLowerCornerOf(dir.getNormal()).scale(.465)));
        if(!level().hasChunkAt(p) || !level().getWorldBorder().isWithinBounds(p))return false;
        var s=level().getBlockState(p);
        return (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.LOGS))
                && s.isCollisionShapeFullBlock(level(),p);
    }
    boolean climb(Direction dir){
        if(!wall(dir) || !level().noCollision(this,TALL.makeBoundingBox(position())))return false;
        cling(CLIMB,dir);return true;
    }
    private boolean seekWall(){
        // 普通寻路会停在树干前，最后一小段用碰撞移动贴面
        for(var dir:Direction.Plane.HORIZONTAL){
            var p=blockPosition().relative(dir);
            if(!level().hasChunkAt(p))continue;
            var s=level().getBlockState(p);
            if((!s.is(BlockTags.BASE_STONE_OVERWORLD) && !s.is(BlockTags.LOGS)) || !s.isCollisionShapeFullBlock(level(),p))continue;
            if(!level().noCollision(this,TALL.makeBoundingBox(position())))continue;
            var toward=Vec3.atLowerCornerOf(dir.getNormal());
            double gap=p.getCenter().subtract(position()).dot(toward)-.5-getBbWidth()*.5;
            if(gap<0 || gap>.18)continue;
            move(MoverType.SELF,toward.scale(gap));
            if(climb(dir))return true;
        }
        return false;
    }
    private boolean reachBranch(){
        var b=blockPosition().above();
        if(!position().closerThan(perch(b),.57) || !free(b))return false;
        if(!level().noCollision(this,TALL.makeBoundingBox(position()).expandTowards(perch(b).subtract(position()))))return false;
        hang(b);return true;
    }
    boolean enterGap(Direction dir){
        // 仅在常态受阻、低姿扫掠可过且下方有支撑时收折
        var shift=Vec3.atLowerCornerOf(dir.getNormal()).scale(.5);
        var low=LOW.makeBoundingBox(position());
        if(level().noCollision(this,getBoundingBox().expandTowards(shift))
                || !level().noCollision(this,low.expandTowards(shift))
                || level().noCollision(this,low.move(shift).move(0,-.05,0)))return false;
        cling(FLAT,dir);glide=12;
        return true;
    }
    void emerge(){
        var box=EntityDimensions.scalable(WIDTH,HEIGHT).scale(getScale()).makeBoundingBox(position());
        if(level().noCollision(this,box))release();
    }
    @Override public void travel(Vec3 input){
        if(mode()>=CLIMB && !isPassenger()){
            setDeltaMovement(Vec3.ZERO);fallDistance=0;return;
        }
        if(mode()==FLAT && glide>0 && !isPassenger()){
            var step=Vec3.atLowerCornerOf(face().getNormal()).scale(.09);
            setDeltaMovement(step.x,getDeltaMovement().y,step.z);
            super.travel(Vec3.ZERO);return;
        }
        super.travel(input);
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!(level() instanceof ServerLevel) || !isAlive() || isNoAi())return;
        if(escape>0)escape--;
        boolean bound=isPassenger() || isVehicle() || isLeashed() || Math.abs(getScale()-1)>.001 || isInWater();
        if(mode()==FLAT){
            if(bound || horizontalCollision)glide=0;
            if(glide>0)glide--;
            if(glide==0){
                emerge();
                if(mode()==FLAT && !bound){
                    if(horizontalCollision)entityData.set(FACE,face().getOpposite());
                    glide=8;
                }
            }
            return;
        }
        if(bound || escape>0){if(mode()>=CLIMB)release();return;}
        if(mode()==HANG){advance();return;}
        if(mode()==CLIMB){
            if(reachBranch())return;
            if(!wall(face()) || !level().noCollision(this,getBoundingBox().expandTowards(0,.085,0))){release();return;}
            move(MoverType.SELF,new Vec3(0,.085,0));
            return;
        }
        if(rest>0){rest--;return;}
        if(reachBranch())return;
        if(horizontalCollision && onGround()){
            var dir=getDirection();
            if(!enterGap(dir))climb(dir);
        }else if(tickCount%10==0 && onGround()){
            if(seekWall() || tickCount%50!=0)return;
            // 只向附近已加载的树干或露岩靠近，不扫整片树冠
            BlockPos.findClosestMatch(blockPosition(),4,0,q->level().hasChunkAt(q)
                    && (level().getBlockState(q).is(BlockTags.LOGS) || level().getBlockState(q).is(BlockTags.BASE_STONE_OVERWORLD)))
                    .ifPresent(q->getNavigation().moveTo(q.getX()+.5,q.getY(),q.getZ()+.5,.9));
        }
    }
    @Override public boolean hurt(DamageSource s,float amount){
        if(!super.hurt(s,amount))return false;
        if(!level().isClientSide){
            if(mode()>=CLIMB)release();
            escape=80;
        }
        return true;
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        var stack=p.getItemInHand(hand);
        if(mode()!=HANG || !stack.is(Items.PAPER))return super.mobInteract(p,hand);
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(branch==null || !grip(level(),branch) || goal!=null && !grip(level(),goal))return InteractionResult.PASS;
        stack.consume(1,p);
        p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(FOLIO)));
        if(p instanceof ServerPlayer player && step()>0 && step()<12)Wildlife.award(player,"vine_in_motion");
        return InteractionResult.CONSUME;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("VinePose",mode());
        tag.putInt("VineFace",face().get2DDataValue());
        tag.putInt("VineEscape",escape);
        if(branch!=null){
            tag.putLong("VineAnchor",branch.asLong());
            if(goal!=null)tag.putInt("VineTransfer",step());
        }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        var dir=Direction.from2DDataValue(tag.getInt("VineFace"));
        escape=tag.getInt("VineEscape");
        if(tag.contains("VineAnchor")){
            branch=BlockPos.of(tag.getLong("VineAnchor"));
            cling(HANG,dir);
            if(tag.contains("VineTransfer")){
                goal=branch.relative(dir);
                entityData.set(STEP,tag.getInt("VineTransfer"));
            }
        }else if(tag.getInt("VinePose")==FLAT || tag.getInt("VinePose")==CLIMB){
            cling(tag.getInt("VinePose"),dir);glide=8;
        }
    }
}
