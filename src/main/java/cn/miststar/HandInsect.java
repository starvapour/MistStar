package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class HandInsect extends PathfinderMob {
    static final String ID="skeletal_hand_insect",DROP=ID+"_adhesion_trace";
    static final float WIDTH=.36f,HEIGHT=.118f;
    private static final EntityDimensions CLASP=EntityDimensions.scalable(.222f,.319f).withEyeHeight(.17f);
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private static final TagKey<Item> CARRION=TagKey.create(Registries.ITEM,ResourceLocation.parse("miststar:frostblood_food"));
    private static final EntityDataAccessor<Integer> POSE=SynchedEntityData.defineId(HandInsect.class,EntityDataSerializers.INT);
    private BlockPos nest;
    private int panic,stun,full,grip,search,returning;
    private Player caught;
    private Vec3 flee;
    HandInsect(EntityType<? extends HandInsect> t,Level w){super(t,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(POSE,0);}
    int posture(){return entityData.get(POSE);}
    void preview(int form){entityData.set(POSE,form);}
    @Override protected EntityDimensions getDefaultDimensions(Pose p){return posture()==1?CLASP:super.getDefaultDimensions(p);}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> k){super.onSyncedDataUpdated(k);if(k==POSE)refreshDimensions();}
    @Override protected NarrowNavigation createNavigation(Level w){return new NarrowNavigation(this,w);}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.8,78){
            @Override public boolean canUse(){return mobile() && getNavigation().isDone() && super.canUse();}
            @Override public boolean canContinueToUse(){return mobile() && super.canContinueToUse();}
        });
    }
    private boolean mobile(){return posture()==0 && panic==0 && returning==0;}
    boolean canPulse(){return stun==0 && panic==0 && returning==0;}
    @Override public boolean isPushable(){return posture()!=1;}
    @Override protected void pushEntities(){if(posture()!=1)super.pushEntities();}
    @Override public boolean removeWhenFarAway(double distance){return returning==0 && caught==null;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public float getPickRadius(){return .075f;}
    static boolean habitat(EntityType<HandInsect> t,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.getWorldBorder().isWithinBounds(p) || !w.getFluidState(p).isEmpty())return false;
        var floor=w.getBlockState(p.below());
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION){
            if(!w.getBiome(p).is(ISLES) || !(floor.is(BlockTags.DIRT) || floor.is(BlockTags.SAND) || floor.is(BlockTags.BASE_STONE_OVERWORLD)
                    || floor.is(Blocks.GRAVEL)) || !w.getEntitiesOfClass(HandInsect.class,new AABB(p).inflate(21),Entity::isAlive).isEmpty())return false;
        }
        return floor.isFaceSturdy(w,p.below(),Direction.UP) && w.noCollision(t.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)));
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return super.checkSpawnRules(w,reason);
        return w instanceof ServerLevelAccessor a && habitat(Wildlife.HAND_INSECT.get(),a,reason,blockPosition(),random);
    }
    static int shine(ItemStack stack){
        if(stack.is(Items.IRON_INGOT) || stack.is(Items.GOLD_INGOT) || stack.is(Items.COPPER_INGOT)
                || stack.is(Items.IRON_NUGGET) || stack.is(Items.GOLD_NUGGET) || stack.is(Items.CHAIN))return 9;
        if(stack.is(Items.IRON_LEGGINGS) || stack.is(Items.GOLDEN_LEGGINGS) || stack.is(Items.CHAINMAIL_LEGGINGS)
                || stack.is(Items.IRON_BOOTS) || stack.is(Items.GOLDEN_BOOTS) || stack.is(Items.CHAINMAIL_BOOTS)
                || stack.is(Items.IRON_SWORD) || stack.is(Items.GOLDEN_SWORD) || stack.is(Items.SHEARS))return 6;
        return 0;
    }
    static int glare(Player p){
        int hand=Math.max(shine(p.getMainHandItem()),shine(p.getOffhandItem()));
        return Math.max(hand,Math.max(shine(p.getItemBySlot(EquipmentSlot.LEGS)),shine(p.getItemBySlot(EquipmentSlot.FEET))));
    }
    private boolean eligible(Player p){
        return p.level()==level() && MiststarAggro.allows(this,p) && p.isAlive() && !p.isCreative() && !p.isSpectator() && !p.isPassenger()
                && !p.isInWater() && !p.isSwimming() && !p.isFallFlying() && !p.isSleeping() && level().getDifficulty()!=Difficulty.PEACEFUL;
    }
    static Vec3 leg(Player p){
        var forward=Vec3.directionFromRotation(0,p.yBodyRot);
        return p.position().add(forward.scale(.16)).add(.116*forward.z,.157,-.116*forward.x);
    }
    private boolean canGrip(Player p){
        Vec3 at=leg(p);
        return eligible(p) && Math.abs(getScale()-1)<.001 && Math.abs(p.getScale()-1)<.001 && !isLeashed()
                && !isPassenger() && !isVehicle() && level().noCollision(this,CLASP.makeBoundingBox(at))
                && level().noCollision(this,getBoundingBox().expandTowards(at.subtract(position())));
    }
    boolean clasp(Player p){
        if(!mobile() || glare(p)==0 || distanceToSqr(p)>.82 || !canGrip(p) || !hasLineOfSight(p))return false;
        if(!level().getEntitiesOfClass(HandInsect.class,p.getBoundingBox(),e->e.caught==p).isEmpty())return false;
        getNavigation().stop();
        caught=p;grip=54;preview(1);pin(p);
        playSound(SoundEvents.SLIME_SQUISH_SMALL,.43f,.83f);
        return true;
    }
    private void pin(Player p){
        setPos(leg(p));setYRot(p.yBodyRot+180);setYBodyRot(p.yBodyRot+180);setYHeadRot(p.yBodyRot+180);
        fallDistance=0;setDeltaMovement(Vec3.ZERO);
    }
    private void retreat(Vec3 threat){
        caught=null;grip=0;panic=92;preview(stun>0?2:0);
        getNavigation().stop();
        var diff=position().subtract(threat).multiply(1,0,1);
        if(diff.lengthSqr()<.001)diff=Vec3.directionFromRotation(0,getYRot()+180);
        flee=position().add(diff.normalize().scale(4));
    }
    void shock(Vec3 from){
        stun=36;retreat(from);setDeltaMovement(Vec3.ZERO);
        if(level() instanceof ServerLevel w)w.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getY()+.058,getZ(),10,.09,.051,.09,.028);
        playSound(SoundEvents.TRIDENT_THUNDER.value(),.1f,1.9f);
    }
    @Override public boolean hurt(DamageSource src,float damage){
        if(!super.hurt(src,damage))return false;
        if(!level().isClientSide){
            var from=src.getSourcePosition()==null?position():src.getSourcePosition();
            if(src.is(DamageTypes.LIGHTNING_BOLT))shock(from);else retreat(from);
        }
        return true;
    }
    @Override public void travel(Vec3 input){
        if(posture()==1){setDeltaMovement(Vec3.ZERO);return;}
        super.travel(posture()==2?Vec3.ZERO:input);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        var stack=p.getItemInHand(hand);
        if (ThunderRation.charge(stack) && posture()==1) {
            if (p.isSpectator()) return InteractionResult.FAIL;
            if (!level().isClientSide) {
                if (caught==null || !caught.isAlive()) return InteractionResult.PASS;
                ThunderRation.useCharge(stack,p,hand);
                shock(p.position());
                Wildlife.award(p,"pocket_charge");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(stack.is(Shore.block(Thunderwood.ID+"_planks").asItem()) && posture()!=2){
            if(!level().isClientSide){
                boolean saved=posture()==1;
                stack.consume(1,p);shock(p.position());
                if(saved)Wildlife.award(p,"loosen_the_grip");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(stack.is(CARRION) && mobile() && full==0){
            if(!level().isClientSide){stack.consume(1,p);eatCarrion();}
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(p,hand);
    }
    private void eatCarrion(){
        full=560;heal(1);playSound(SoundEvents.GENERIC_EAT,.25f,1.45f);
    }
    private boolean loose(ItemEntity e){
        if(!e.isAlive() || e.hasPickUpDelay() || e.getOwner()!=null || !e.onGround() || e.isInWater() || e.hasCustomName()
                || e.getItem().has(DataComponents.CUSTOM_NAME) || !hasLineOfSight(e))return false;
        boolean treasure=shine(e.getItem())==9 && getMainHandItem().isEmpty()
                && (nest==null || e.distanceToSqr(Vec3.atBottomCenterOf(nest))>1.6);
        if(!treasure && (full>0 || !e.getItem().is(CARRION)))return false;
        var saved=e.saveWithoutId(new CompoundTag());
        return !saved.hasUUID("Owner") && !saved.hasUUID("Thrower");
    }
    // 用装备槽暂存一件，保留组件并在死亡时返还
    private void collect(ItemEntity e){
        if(distanceToSqr(e)>.42){getNavigation().moveTo(e,1.3);return;}
        var stack=e.getItem().copy();
        if(shine(stack)==9){
            if(nest==null)nest=blockPosition();
            setItemSlot(EquipmentSlot.MAINHAND,stack.split(1));
            setDropChance(EquipmentSlot.MAINHAND,2f);
            returning=181;
        }else {stack.shrink(1);eatCarrion();}
        take(e,1);
        if(stack.isEmpty())e.discard();else e.setItem(stack);
    }
    private boolean metalBlock(BlockPos p){
        if(!level().hasChunkAt(p))return false;
        var block=level().getBlockState(p);
        return block.is(Blocks.IRON_BLOCK) || block.is(Blocks.GOLD_BLOCK) || block.is(Blocks.COPPER_BLOCK);
    }
    // 大件金属旁选巢位，无主散件优先于玩家身上的反光
    void forage(ServerLevel w){
        if(nest==null)nest=blockPosition();
        if(tickCount%60<12){
            var metal=BlockPos.findClosestMatch(blockPosition(),4,1,this::metalBlock);
            if(metal.isPresent()){
                var b=metal.get();
                for(var d:Direction.Plane.HORIZONTAL){
                    var room=b.relative(d);
                    if(habitat(Wildlife.HAND_INSECT.get(),w,MobSpawnType.COMMAND,room,random)){
                        nest=room;
                        break;
                    }
                }
            }
        }
        if(w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            var item=w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(7,1.5,7),this::loose).stream()
                    .min(Comparator.comparingDouble(e->distanceToSqr(e)-shine(e.getItem())*5)).orElse(null);
            if(item!=null){collect(item);return;}
        }
        Player best=null;double score=Double.NEGATIVE_INFINITY;
        for(var p:w.getEntitiesOfClass(Player.class,getBoundingBox().inflate(9,3,9),this::eligible)){
            int glint=glare(p);
            if(glint==0 || distanceToSqr(p)>glint*glint || !hasLineOfSight(p))continue;
            double rank=glint*glint-distanceToSqr(p);
            if(rank>score){best=p;score=rank;}
        }
        if(best!=null){
            if(!clasp(best))getNavigation().moveTo(best,1.64);
        }else if(nest.distSqr(blockPosition())<256 && level().hasChunkAt(nest)){
            boolean metal=false;
            for(var dir:Direction.Plane.HORIZONTAL)if(metalBlock(nest.relative(dir)))metal=true;
            if(!metal)return;
            if(distanceToSqr(Vec3.atBottomCenterOf(nest))>2.25)getNavigation().moveTo(nest.getX()+.5,nest.getY(),nest.getZ()+.5,.8);
        }
    }
    private void stash(){
        if(getMainHandItem().isEmpty()){returning=0;return;}
        if(--returning<=0 || nest==null || distanceToSqr(Vec3.atBottomCenterOf(nest))<.94){
            if(spawnAtLocation(getMainHandItem().copy())!=null)setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            returning=getMainHandItem().isEmpty()?0:20;
            getNavigation().stop();
        }else if(returning%12==0 && level().hasChunkAt(nest))getNavigation().moveTo(nest.getX()+.5,nest.getY(),nest.getZ()+.5,1.25);
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!(level() instanceof ServerLevel w) || isNoAi() || !isAlive())return;
        if(full>0)full--;
        if(stun>0){
            getNavigation().stop();
            if(--stun==0)preview(0);
            return;
        }
        if(tickCount%6==0){
            var cat=w.getEntitiesOfClass(Wildlife.Night.class,getBoundingBox().inflate(5),c->c.isAlive() && hasLineOfSight(c))
                    .stream().min(Comparator.comparingDouble(c->distanceToSqr(c))).orElse(null);
            if(cat!=null){
                retreat(cat.position());
                getNavigation().moveTo(flee.x,flee.y,flee.z,1.53);
                if(distanceToSqr(cat)<.65 && !cat.isInSittingPose() && !hasCustomName() && !isLeashed()
                        && w.getDifficulty()!=Difficulty.PEACEFUL)hurt(w.damageSources().mobAttack(cat),2);
            }
        }
        if(panic>0){
            if(--panic%12==7 && flee!=null)getNavigation().moveTo(flee.x,flee.y,flee.z,1.53);
            return;
        }
        // 扣附使用独立实体，不改变玩家装备与运动
        if(caught!=null){
            if(--grip<=0 || caught.level()!=level() || distanceToSqr(caught)>2.25 || !canGrip(caught) || glare(caught)==0){retreat(caught.position());return;}
            pin(caught);
            if(grip%6==0)w.sendParticles(ParticleTypes.ITEM_SLIME,getX(),getY()+.14,getZ(),1,.025,.05,.026,0);
        }else if(returning>0)stash();
        else if(--search<=0 && !isInWater() && !isPassenger() && !isLeashed()){search=12;forage(w);}
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        if(nest!=null)t.putLong("HandNest",nest.asLong());
        t.putInt("Carrying",returning);t.putInt("Fed",full);t.putInt("Shocked",stun);t.putInt("Startled",panic);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        if(t.contains("HandNest"))nest=BlockPos.of(t.getLong("HandNest"));
        returning=t.getInt("Carrying");full=t.getInt("Fed");stun=t.getInt("Shocked");panic=t.getInt("Startled");
        caught=null;preview(stun>0?2:0);
    }
}
