package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.registries.DeferredHolder;

final class WhiskerDrake extends PathfinderMob implements Specimen.Animated {
    static final String ID="starlit_whisker_drake",DROP=ID+"_observation";
    static final float WIDTH=1.92f, HEIGHT=2.48f;
    static DeferredHolder<EntityType<?>, EntityType<WhiskerDrake>> TYPE;
    static final int WALK=0,REST=1,STRAIN=2;
    private static final EntityDataAccessor<Integer> FORM=SynchedEntityData.defineId(WhiskerDrake.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BOUND=SynchedEntityData.defineId(WhiskerDrake.class,EntityDataSerializers.BOOLEAN);
    private static final BlockParticleOption WEB=new BlockParticleOption(ParticleTypes.BLOCK,Blocks.COBWEB.defaultBlockState());
    private final Limb[] parts=new Limb[4];
    private int trapped,fear,cry,quiet;
    private float rest,oldRest,effort,oldEffort;

    static void register(){
        TYPE=Wildlife.animal(ID,WhiskerDrake::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,52).add(Attributes.MOVEMENT_SPEED,.174)
                .add(Attributes.STEP_HEIGHT,1).add(Attributes.KNOCKBACK_RESISTANCE,.77));
        Wildlife.item(DROP,()->new GlowInkSacItem(new Item.Properties()));
    }
    WhiskerDrake(EntityType<? extends WhiskerDrake> type,Level w){
        super(type,w);
        for(int i=0;i<parts.length;i++)parts[i]=new Limb(this,i);
        setId(ENTITY_COUNTER.getAndAdd(parts.length+1)+1);
    }
    @Override public void setId(int id){
        super.setId(id);
        if(parts!=null)for(int i=0;i<parts.length;i++)if(parts[i]!=null)parts[i].setId(id+i+1);
    }
    @Override public boolean isMultipartEntity(){return true;}
    @Override public Limb[] getParts(){return parts;}
    static final class Limb extends PartEntity<WhiskerDrake>{
        final int index;
        Limb(WhiskerDrake host,int n){super(host);index=n;refreshDimensions();}
        @Override protected void defineSynchedData(SynchedEntityData.Builder b){}
        @Override protected void addAdditionalSaveData(CompoundTag tag){}
        @Override protected void readAdditionalSaveData(CompoundTag tag){}
        @Override public EntityDimensions getDimensions(Pose p){
            float k=getParent()==null?1:getParent().getScale();
            return EntityDimensions.scalable(switch(index){case 0->1.18f;case 1->1.07f;case 2->.76f;default->.52f;}*k,
                    switch(index){case 0->.92f;case 1->1.05f;case 2->.72f;default->.42f;}*k);
        }
        @Override public boolean isPickable(){return getParent().isAlive();}
        @Override public boolean is(Entity other){return other==this || other==getParent();}
        @Override public boolean hurt(DamageSource src,float amount){return getParent().hurt(src,amount);}
        @Override public InteractionResult interact(Player player,InteractionHand hand){return getParent().interact(player,hand);}
    }
    private float partScale=1;
    void align(){
        float k=getScale();var facing=Vec3.directionFromRotation(0,yBodyRot);
        for(var part:parts){
            if(k!=partScale)part.refreshDimensions();
            double axial=switch(part.index){case 0->2.10+.14*effort;case 1->1.29;case 2->-1.63;default->-2.63;};
            double base=switch(part.index){case 0->1.31+.17*effort-.54*rest;case 1->1.08-.4*rest;case 2->1.04-.37*rest;default->1.18-.37*rest;};
            part.xo=part.getX();part.yo=part.getY();part.zo=part.getZ();
            part.setPos(position().add(facing.scale(axial*k)).add(0,base*k,0));
        }
        partScale=k;
    }
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(2.5*getScale(),.05,2.5*getScale());}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(FORM,WALK);b.define(BOUND,false);
    }
    int mode(){return entityData.get(FORM);}
    boolean bound(){return entityData.get(BOUND);}
    float rest(float t){return Mth.lerp(t,oldRest,rest);}
    float effort(float t){return Mth.lerp(t,oldEffort,effort);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(FORM,form);
        oldRest=rest=form==REST?1:0;
        oldEffort=effort=form==STRAIN?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/80)%2;
        entityData.set(FORM,form);
        oldRest=rest;rest=Specimen.approach(rest,form==REST?1:0,.09f);
        oldEffort=effort=0;
    }
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.75,115){
            @Override public boolean canUse(){return !bound() && mode()==WALK && fear<=0 && super.canUse();}
            @Override public boolean canContinueToUse(){return !bound() && mode()==WALK && fear<=0 && super.canContinueToUse();}
        });
    }
    // Body, forward sweep of the muzzle and tapering tail. Include room for waking and straining.
    static AABB space(Vec3 pos,float yaw,float scale){
        double r=WIDTH*.5*scale;
        var f=Vec3.directionFromRotation(0,yaw);
        double x=r*Math.abs(f.z),z=r*Math.abs(f.x);
        return new AABB(pos.x-x,pos.y,pos.z-z,pos.x+x,pos.y+HEIGHT*scale,pos.z+z)
                .expandTowards(f.scale(3.04*scale)).expandTowards(f.scale(-3.39*scale));
    }
    static boolean clear(LevelReader w,AABB box,Entity self){
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return w.hasChunksAt(lo,hi) && !w.isOutsideBuildHeight(hi) && w.getWorldBorder().isWithinBounds(lo)
                && w.getWorldBorder().isWithinBounds(hi) && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static boolean habitat(EntityType<WhiskerDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP))return false;
        if((reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                && (!PlanetEcology.nativeWorld(w.getLevel())
                || !w.getEntitiesOfClass(WhiskerDrake.class,new AABB(p).inflate(72),Entity::isAlive).isEmpty()))return false;
        for(var d:Direction.Plane.HORIZONTAL)if(clear(w,space(Vec3.atBottomCenterOf(p),d.toYRot(),1),null))return true;
        return false;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        if(!super.checkSpawnObstruction(w) || !w.getBlockState(blockPosition().below()).isFaceSturdy(w,blockPosition().below(),Direction.UP))return false;
        for(var d:Direction.Plane.HORIZONTAL)if(clear(w,space(position(),d.toYRot(),getScale()),this)){
            orient(d.toYRot());yBodyRotO=yBodyRot;align();return true;
        }
        return false;
    }
    private void orient(float angle){setYRot(angle);setYHeadRot(angle);setYBodyRot(angle);}
    @Override public void move(MoverType kind,Vec3 delta){
        if(kind==MoverType.SELF && delta.horizontalDistanceSqr()>.00001 && level() instanceof ServerLevel w && !isInWater()){
            var next=position().add(delta.x,0,delta.z);
            if(bound() || mode()==REST || !clear(w,space(next,yBodyRot,getScale()),this)
                    && (w.noCollision(this,getBoundingBox().move(delta.x,0,delta.z))
                    || !clear(w,space(next.add(0,1,0),yBodyRot,getScale()),this))){
                getNavigation().stop();delta=new Vec3(0,delta.y,0);
            }
        }
        super.move(kind,delta);
    }
    private boolean canopy(){
        var tree=Shore.block("starphantom_tree_log");
        var crown=Shore.block("starphantom_tree_whorl");
        return BlockPos.findClosestMatch(blockPosition().above(2),5,3,p->{
            if(!level().hasChunkAt(p))return false;
            var s=level().getBlockState(p);
            return s.is(tree) || s.is(crown);
        }).isPresent();
    }
    boolean weave(Understory spider){
        if(!spider.spider() || !spider.isAlive() || spider.getTarget()!=null || spider.level()!=level() || !level().isNight()
                || level().getDifficulty()==Difficulty.PEACEFUL || mode()!=REST || hasCustomName() || isLeashed()
                || isPassenger() || isVehicle() || isInWater() || distanceToSqr(spider)>24 || !spider.hasLineOfSight(this))return false;
        if(!bound()){
            trapped=1;entityData.set(BOUND,true);quiet=0;
            getNavigation().stop();
        }
        return true;
    }
    private void release(){
        trapped=0;cry=0;fear=180;entityData.set(BOUND,false);entityData.set(FORM,WALK);
        if(level() instanceof ServerLevel w)w.sendParticles(ParticleTypes.SMOKE,getX(),getY()+1,getZ(),13,.83,.4,.83,.012);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        if(bound() && (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE))){
            if(!level().isClientSide){
                if(stack.is(Items.FIRE_CHARGE))stack.consume(1,player);
                else stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                release();
                playSound(SoundEvents.FLINTANDSTEEL_USE,.75f,1.15f);
                Wildlife.award(player,"free_the_stars");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player,hand);
    }
    @Override public boolean hurt(DamageSource src,float damage){
        if(!super.hurt(src,damage))return false;
        if(!level().isClientSide && isAlive()){
            if(bound() && src.is(DamageTypeTags.IS_FIRE))release();
            if(!bound()){
                fear=160;entityData.set(FORM,WALK);
                var from=src.getSourcePosition();
                if(from!=null){
                    var away=position().add(position().subtract(from).multiply(1,0,1).normalize().scale(6));
                    getNavigation().moveTo(away.x,away.y,away.z,1.3);
                }
            }
        }
        return true;
    }
    private void roar(ServerLevel w){
        cry=16;quiet=175;
        playSound(SoundEvents.RAVAGER_ROAR,1.4f,.67f);
        for(var mob:w.getEntitiesOfClass(PathfinderMob.class,getBoundingBox().inflate(8,3,8),
                e->e.isAlive() && !e.isNoAi() && e.getBbWidth()<=.73 && e.onGround() && !e.isLeashed()
                    && !e.hasCustomName() && !e.isVehicle() && !e.isPassenger() && !e.isPersistenceRequired()
                    && !(e instanceof TamableAnimal) && !(e instanceof Understory u && u.spider()) && hasLineOfSight(e))){
            var p=mob.position().add(mob.position().subtract(position()).multiply(1,0,1).normalize().scale(4));
            mob.getNavigation().moveTo(p.x,p.y,p.z,1.32);
        }
    }
    void updateRest(ServerLevel w){
        if(fear<=0 && onGround() && w.isNight() && !isPassenger() && !isVehicle() && !isInWater() && !isOnFire() && canopy()){
            getNavigation().stop();entityData.set(FORM,REST);
        }else if(mode()==REST)entityData.set(FORM,WALK);
    }
    private void web(ServerLevel w){
        getNavigation().stop();
        if(tickCount%14==0){
            var f=Vec3.directionFromRotation(0,yBodyRot);
            double side=(tickCount/14)%2==0?1.05:-1.05;
            var at=position().add(f.scale((random.nextFloat()-.5)*3.5)).add(f.z*side,1.18,-f.x*side);
            w.sendParticles(WEB,at.x,at.y,at.z,4,.2,.36,.2,.013);
        }
        if(++trapped>48000 && trapped%200==0 && w.getDifficulty()!=Difficulty.PEACEFUL && !hasCustomName())
            hurt(w.damageSources().starve(),2);
        if(mode()==REST)return;
        if(quiet>0)quiet--;
        if(rest<.05f && quiet<=0)roar(w);
        if(cry>0){
            if(--cry==8)playSound(SoundEvents.WOOD_HIT,.94f,.6f);
            entityData.set(FORM,cry>0?STRAIN:WALK);
        }
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!isAlive())return;
        if(level() instanceof ServerLevel w && !isNoAi()){
            if(fear>0)fear--;
            if(tickCount%60==0 || mode()==REST && !w.isNight())updateRest(w);
            if(bound())web(w);
            if(yBodyRotO!=yBodyRot && !clear(w,space(position(),yBodyRot,getScale()),this)
                    && clear(w,space(position(),yBodyRotO,getScale()),this))orient(yBodyRotO);
        }
        oldRest=rest;oldEffort=effort;
        rest=Mth.clamp(rest+(mode()==REST?.04f:-.07f),0,1);
        effort=Mth.clamp(effort+(mode()==STRAIN?.15f:-.12f),0,1);
        align();
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        t.putInt("SilkEnclosure",trapped);t.putInt("Startled",fear);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        trapped=t.getInt("SilkEnclosure");fear=t.getInt("Startled");entityData.set(BOUND,trapped>0);
    }
}
