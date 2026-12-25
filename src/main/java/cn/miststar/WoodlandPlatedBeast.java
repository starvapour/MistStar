package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class WoodlandPlatedBeast extends PathfinderMob implements Specimen.Animated {
    static final String ID="woodland_plated_beast",DROP=ID+"_observation";
    static final float WIDTH=2.4375f,HEIGHT=3.875f,TURN=6.625f;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:moonlight_forest");
    private static final ResourceLocation RAIN=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Boolean> LOW=SynchedEntityData.defineId(WoodlandPlatedBeast.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PACK=SynchedEntityData.defineId(WoodlandPlatedBeast.class,EntityDataSerializers.BOOLEAN);
    static DeferredHolder<EntityType<?>, EntityType<WoodlandPlatedBeast>> TYPE;
    private UUID keeper;
    private ItemStack luggage=ItemStack.EMPTY;
    private int kneel,alarm;
    private float bend,previous;
    static void register(){
        TYPE=Wildlife.animal(ID,WoodlandPlatedBeast::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,58).add(Attributes.MOVEMENT_SPEED,.22).add(Attributes.ARMOR,14)
                .add(Attributes.KNOCKBACK_RESISTANCE,.9).add(Attributes.STEP_HEIGHT,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    WoodlandPlatedBeast(EntityType<? extends WoodlandPlatedBeast> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(LOW,false);b.define(PACK,false);
    }
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.1));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.75,120){
            @Override public boolean canUse(){return !loaded() && !lowered() && super.canUse();}
            @Override public boolean canContinueToUse(){return !loaded() && !lowered() && super.canContinueToUse();}
        });
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public AABB getBoundingBoxForCulling(){return room(position(),getScale());}
    @Override protected void playStepSound(BlockPos p,net.minecraft.world.level.block.state.BlockState state){
        playSound(SoundEvents.RAVAGER_STEP,.5f,.76f);
    }
    static boolean range(Holder<Biome> b){return b.is(FOREST) || b.is(RAIN);}
    static AABB room(Vec3 point,float scale){
        return EntityDimensions.scalable(TURN,HEIGHT).scale(scale).makeBoundingBox(point);
    }
    static boolean clear(LevelReader w,Entity beast,AABB box){
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(min) && !w.isOutsideBuildHeight(max)
                && w.getWorldBorder().isWithinBounds(min) && w.getWorldBorder().isWithinBounds(max)
                && w.noCollision(beast,box) && !w.containsAnyLiquid(box);
    }
    static boolean floor(LevelReader w,BlockPos p){
        for(var q:BlockPos.betweenClosed(p.offset(-1,-1,-1),p.offset(1,-1,1)))
            if(!w.hasChunkAt(q) || !w.getBlockState(q).isFaceSturdy(w,q,Direction.UP))return false;
        return true;
    }
    static boolean habitat(EntityType<WoodlandPlatedBeast> t,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r){
        if(why==MobSpawnType.NATURAL || why==MobSpawnType.CHUNK_GENERATION){
            if(!range(w.getBiome(p)) || p.getY()<w.getSeaLevel()-3 || !w.getBlockState(p.below()).is(BlockTags.DIRT)
                    || w.getRawBrightness(p,0)<8 || !w.getEntitiesOfClass(WoodlandPlatedBeast.class,new AABB(p).inflate(48),Entity::isAlive).isEmpty())return false;
        }
        return floor(w,p) && clear(w,null,room(Vec3.atBottomCenterOf(p),1));
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        return super.checkSpawnObstruction(w) && floor(w,blockPosition()) && clear(w,this,room(position(),getScale()));
    }
    // 脚下走原版地面寻路，肩甲和长头必须留出实际转身的上层空间
    @Override public void move(MoverType type,Vec3 delta){
        if(!level().isClientSide && delta.horizontalDistanceSqr()>1e-8){
            var box=room(position(),getScale());
            var upper=new AABB(box.minX,box.minY+1.01*getScale(),box.minZ,box.maxX,box.maxY,box.maxZ);
            if(!clear(level(),this,upper.expandTowards(delta.x,Math.max(0,delta.y),delta.z))){
                getNavigation().stop();
                delta=new Vec3(0,delta.y,0);
            }
        }
        super.move(type,delta);
    }
    boolean loaded(){return entityData.get(PACK);}
    boolean lowered(){return entityData.get(LOW);}
    float bend(float partial){return Mth.lerp(partial,previous,bend);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(LOW,form==1);entityData.set(PACK,form==2);
        previous=bend=form==1?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/76)%2;
        entityData.set(LOW,form==1);
        entityData.set(PACK,false);
        previous=bend;bend=Specimen.approach(bend,form==1?1:0,.1f);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        if(!luggage.isEmpty()){
            tag.put("Luggage",luggage.save(registryAccess()));
            tag.putUUID("Porter",keeper);
        }
        tag.putInt("Lowering",kneel);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        luggage=ItemStack.parseOptional(registryAccess(),tag.getCompound("Luggage"));
        keeper=luggage.isEmpty()?null:tag.getUUID("Porter");
        entityData.set(PACK,!luggage.isEmpty());
        kneel=tag.getInt("Lowering");
        entityData.set(LOW,kneel>0);
    }
    private ItemStack unload(){
        var result=luggage;
        luggage=ItemStack.EMPTY;keeper=null;
        entityData.set(PACK,false);
        return result;
    }
    @Override protected void dropEquipment(){
        super.dropEquipment();
        if(!luggage.isEmpty())spawnAtLocation(unload());
    }
    private void lower(){
        getNavigation().stop();
        kneel=28;
        entityData.set(LOW,true);
    }
    @Override public InteractionResult mobInteract(Player p,InteractionHand hand){
        var stack=p.getItemInHand(hand);
        if(hand!=InteractionHand.MAIN_HAND || !p.isShiftKeyDown() || p.isSpectator())return super.mobInteract(p,hand);
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(!isAlive() || alarm>0 || !onGround() || isInWater())return InteractionResult.FAIL;
        if(loaded()){
            if(!p.getUUID().equals(keeper)){
                p.displayClientMessage(Component.translatable("message.miststar.siege_drake_claimed"),true);
                return InteractionResult.FAIL;
            }
            if(!stack.isEmpty()){
                p.displayClientMessage(Component.translatable("message.miststar.siege_drake_empty"),true);
                return InteractionResult.FAIL;
            }
            lower();
            p.setItemInHand(hand,unload());
        }else{
            if(stack.isEmpty())return InteractionResult.PASS;
            lower();
            keeper=p.getUUID();
            luggage=stack.split(stack.getCount());
            entityData.set(PACK,true);
            Wildlife.award(p,"lighter_steps");
        }
        return InteractionResult.CONSUME;
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        alarm=90;
        kneel=0;entityData.set(LOW,false);
        return true;
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        if(alarm>0){alarm--;return;}
        if(kneel>0){
            if(--kneel==0)entityData.set(LOW,false);
            getNavigation().stop();
            return;
        }
        if(!loaded() || isLeashed() || tickCount%16!=0)return;
        var p=level().getPlayerByUUID(keeper);
        if(p==null || !p.isAlive() || p.isSpectator() || distanceToSqr(p)>32*32 || distanceToSqr(p)<=16){
            getNavigation().stop();
            return;
        }
        getNavigation().moveTo(p,.96);
    }
    @Override public void tick(){
        super.tick();
        previous=bend;
        bend=lowered()?Math.min(1,bend+.075f):Math.max(0,bend-.055f);
    }
}
