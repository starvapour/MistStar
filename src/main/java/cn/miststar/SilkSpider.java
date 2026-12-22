package cn.miststar;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SilkSpider extends PathfinderMob {
    static final String ID="silk_spider",DROP=ID+"_silk_sample";
    static final float WIDTH=.43f,HEIGHT=.17f;
    static final int FADE=16;
    static DeferredHolder<EntityType<?>, EntityType<SilkSpider>> TYPE;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:moonlight_forest");
    private static final EntityDataAccessor<BlockPos> FIRST=SynchedEntityData.defineId(SilkSpider.class,EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<BlockPos> LAST=SynchedEntityData.defineId(SilkSpider.class,EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> FALL=SynchedEntityData.defineId(SilkSpider.class,EntityDataSerializers.INT);
    private final Set<Integer> touching=new HashSet<>();
    private int delay;
    private int preview=-1;

    static void register(){
        TYPE=Wildlife.animal(ID,SilkSpider::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.22));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SilkSpider(EntityType<? extends SilkSpider> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(FIRST,BlockPos.ZERO);
        b.define(LAST,BlockPos.ZERO);
        b.define(FALL,0);
    }
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.45));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.68,130){
            @Override public boolean canUse(){return !strung() && super.canUse();}
        });
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    static boolean trunk(LevelAccessor w,BlockPos p){
        return w.hasChunkAt(p) && w.getBlockState(p).is(BlockTags.LOGS);
    }
    static boolean habitat(EntityType<SilkSpider> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.getFluidState(p).isEmpty() || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5)))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        return w.getBiome(p).is(FOREST) && w.getBlockState(p.below()).is(BlockTags.DIRT)
                && BlockPos.findClosestMatch(p,3,0,q->trunk(w,q)).isPresent()
                && w.getEntitiesOfClass(SilkSpider.class,new AABB(p).inflate(22),Entity::isAlive).size()<2;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    BlockPos first(){return entityData.get(FIRST);}
    BlockPos last(){return entityData.get(LAST);}
    int falling(){return entityData.get(FALL);}
    boolean strung(){return !first().equals(last());}
    boolean armed(){return strung() && falling()==0;}
    @Override public AABB getBoundingBoxForCulling(){
        return strung()?getBoundingBox().minmax(new AABB(first())).minmax(new AABB(last())):getBoundingBox();
    }
    void preview(int form){preview=form;}
    int stance(float partial){
        if(preview>=0)return preview;
        return walkAnimation.speed(partial)>.025f?1:armed()?2:0;
    }
    record Strand(Vec3 start,Vec3 finish){
        boolean crosses(AABB box){return box.contains(start) || box.contains(finish) || box.clip(start,finish).isPresent();}
        Vec3 point(double t,double fall){
            return start.lerp(finish,t).add(0,-1.8*t*(1-t)*fall,0);
        }
    }
    // 两根丝的锚点分处木面不同侧，判定与渲染共用同一条空间线段
    static Strand strand(BlockPos a,BlockPos b,int index){
        Vec3 dir=b.getCenter().subtract(a.getCenter()).normalize();
        Vec3 side=new Vec3(-dir.z,0,dir.x);
        Vec3 left=a.getCenter().add(dir.scale(.5)),right=b.getCenter().subtract(dir.scale(.5));
        return index==0?new Strand(left.add(side.scale(.29)).add(0,-.24,0),right.add(side.scale(-.20)).add(0,.24,0))
                :new Strand(left.add(side.scale(-.32)).add(0,.38,0),right.add(side.scale(.16)).add(0,-.11,0));
    }
    private void release(int wait){
        entityData.set(FIRST,BlockPos.ZERO);
        entityData.set(LAST,BlockPos.ZERO);
        entityData.set(FALL,0);
        touching.clear();
        delay=wait;
    }
    private void wet(){
        entityData.set(FALL,FADE);
        touching.clear();
        playSound(SoundEvents.GENERIC_SPLASH,.35f,1.6f);
    }
    // 仅在已加载的同行或同列木面之间布丝，不穿过障碍，也不在水中反复织丝
    boolean weave(ServerLevel w){
        var p=blockPosition();
        for(var a:BlockPos.betweenClosed(p.offset(-2,0,-2),p.offset(2,0,2))){
            if(!trunk(w,a))continue;
            var hit=w.clip(new ClipContext(getEyePosition(),a.getCenter(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            if(!hit.getBlockPos().equals(a))continue;
            for(var dir:Direction.Plane.HORIZONTAL){
                for(int gap=1;gap<=6;gap++){
                    var q=a.relative(dir,gap);
                    if(!w.hasChunkAt(q))break;
                    if(gap>=3 && trunk(w,q)){
                        entityData.set(FIRST,a.immutable());
                        entityData.set(LAST,q);
                        getNavigation().stop();
                        return true;
                    }
                    if(!w.getFluidState(q).isEmpty() || !w.getBlockState(q).getCollisionShape(w,q).isEmpty() || LocalWeather.wet(w,q))break;
                }
            }
        }
        return false;
    }
    // 先撤掉失去支撑的线，水和雨在接触当次判定先于伤害生效
    void tend(ServerLevel w){
        var a=first();
        var b=last();
        if(!trunk(w,a) || !trunk(w,b) || a.distToCenterSqr(position())>25){release(80);return;}
        if(falling()>0){
            if(falling()==1)release(360);
            else entityData.set(FALL,falling()-1);
            return;
        }
        var one=strand(a,b,0);
        var two=strand(a,b,1);
        var occupants=w.getEntitiesOfClass(LivingEntity.class,new AABB(a).minmax(new AABB(b)),e->
                e.isAlive() && !e.isSpectator() && !(e instanceof SilkSpider) && !(e instanceof Player player && player.isCreative())
                        && (one.crosses(e.getBoundingBox()) || two.crosses(e.getBoundingBox())));
        boolean sample=(tickCount+getId())%10==0 || occupants.stream().anyMatch(e->!touching.contains(e.getId()));
        for(var p:BlockPos.betweenClosed(a,b)){
            if(p.equals(a) || p.equals(b))continue;
            if(!w.hasChunkAt(p)){release(80);return;}
            if(w.isWaterAt(p) || sample && LocalWeather.wet(w,p)){wet();return;}
            if(!w.getFluidState(p).isEmpty() || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()){release(80);return;}
        }
        if(w.getDifficulty()==Difficulty.PEACEFUL)return;
        // 跨过两根交叉线只算一次，退离后再次进入才会再受伤
        if(occupants.isEmpty()){touching.clear();return;}
        touching.removeIf(id->occupants.stream().noneMatch(e->e.getId()==id));
        for(var victim:occupants)if(touching.add(victim.getId()))victim.hurt(damageSources().thorns(this),4);
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if(strung()){tend(w);return;}
        if(delay>0){delay--;return;}
        if(onGround() && !isInWater() && !isPassenger() && (tickCount+getId())%40==0)weave(w);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(!level().isClientSide)delay=160;
        return true;
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        if(!armed() || !stack.is(Items.POTION) || !stack.getOrDefault(DataComponents.POTION_CONTENTS,PotionContents.EMPTY).is(Potions.WATER))
            return super.mobInteract(player,hand);
        if(!level().isClientSide){
            wet();
            if(!player.isCreative())player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,new ItemStack(Items.GLASS_BOTTLE)));
            Wildlife.award(player,"water_beats_silk");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("WeaveDelay",delay);
        if(!strung())return;
        tag.putLong("FirstLog",first().asLong());
        tag.putLong("LastLog",last().asLong());
        tag.putInt("SilkFall",falling());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        delay=tag.getInt("WeaveDelay");
        if(!tag.contains("FirstLog"))return;
        entityData.set(FIRST,BlockPos.of(tag.getLong("FirstLog")));
        entityData.set(LAST,BlockPos.of(tag.getLong("LastLog")));
        entityData.set(FALL,tag.getInt("SilkFall"));
    }
}
