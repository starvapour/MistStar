package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;

final class Understory extends PathfinderMob implements HarvestAnimal.Target {
    HerdAlarm alarm;
    private int hidingUntil;
    private static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(Understory.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> PUP=SynchedEntityData.defineId(Understory.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> READY=SynchedEntityData.defineId(Understory.class,EntityDataSerializers.BOOLEAN);
    private int seedDelay=600;
    private int delay,remaining;
    private static final class Family implements SpawnGroupData {
        int members;
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,net.minecraft.world.DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,difficulty,reason,group);
        if (!mouse() || reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return result;
        var family=result instanceof Family existing ? existing : new Family();
        if (family.members++%2==1) growIn(24000);
        return family;
    }

    @Override public boolean isBaby() { return entityData.get(PUP); }

    void growIn(int ticks) {
        remaining=ticks;
        entityData.set(PUP,ticks>0);
        getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(ticks>0?.67:1);
        refreshDimensions();
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && remaining>0 && --remaining==0) growIn(0);
    }
    Understory(EntityType<? extends Understory> type,Level world) {
        super(type,world);
        if (gourd()) entityData.set(STATE,4);
    }

    boolean gourd() { return getType()==Wildlife.GOURD.get(); }
    boolean mouse() { return getType()==Wildlife.MOUSE.get(); }
    boolean spider() { return getType()==Wildlife.SPIDER.get(); }
    boolean clam() { return getType()==Wildlife.CLAM.get(); }
    int state() { return entityData.get(STATE); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE,0);
        builder.define(PUP,false);
        builder.define(READY,false);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (mouse()) tag.putInt("PupTicks",remaining);
        if (gourd()) tag.putInt("SeedDelay",seedDelay);
        tag.putInt("Reserve",state());
        tag.putInt("ReserveDelay",delay);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Reserve")) entityData.set(STATE,tag.getInt("Reserve"));
        delay=tag.getInt("ReserveDelay");
        if (gourd() && tag.contains("SeedDelay")) seedDelay=Math.clamp(tag.getInt("SeedDelay"),0,1800);
        if (mouse() && tag.contains("PupTicks")) growIn(tag.getInt("PupTicks"));
    }
    @Override public boolean isPushable() { return !gourd() && !clam() && super.isPushable(); }
    @Override public boolean isPushedByFluid() { return !clam() && !gourd(); }

    static boolean habitat(EntityType<Understory> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos p,RandomSource random) {
        var bed=world.getBlockState(p.below());
        if (type==Wildlife.CLAM.get()) {
            if (!bed.is(BlockTags.DIRT) && !bed.is(BlockTags.SAND) && !bed.is(Blocks.GRAVEL)) return false;
            return BlockPos.findClosestMatch(p,4,1,world::isWaterAt).isPresent();
        }
        if (!bed.is(BlockTags.DIRT)) return false;
        if (type==Wildlife.GOURD.get() && !Habitat.listed(type,world,reason,p)) return false;
        if (type==Wildlife.SPIDER.get())
            return BlockPos.findClosestMatch(p,6,2,q->world.getBlockState(q).is(BlockTags.LOGS)).isPresent();
        return world.getRawBrightness(p,0)>8;
    }

    @Override protected void registerGoals() {
        if (mouse()) {
            goalSelector.addGoal(0,new FloatGoal(this));
            goalSelector.addGoal(1,alarm=new HerdAlarm(this,1.75,7));
            goalSelector.addGoal(1,new PanicGoal(this,1.65));
            goalSelector.addGoal(2,new AvoidEntityGoal<>(this,LivingEntity.class,e->e.getType()!=getType() && e.getBbWidth()>getBbWidth(),7,1.3,1.6,e->true));
            goalSelector.addGoal(3,new Goal() {
                private Understory adult;
                private int next;
                { setFlags(java.util.EnumSet.of(Flag.MOVE)); }
                @Override public boolean canUse() {
                    if (!isBaby() || tickCount<next) return false;
                    next=tickCount+20;
                    adult=null;
                    double best=100;
                    for (var m:level().getEntitiesOfClass(Understory.class,getBoundingBox().inflate(10,3,10),
                            e->e.mouse() && !e.isBaby() && e.isAlive())) {
                        double distance=distanceToSqr(m);
                        if (distance<best) {
                            best=distance;
                            adult=m;
                        }
                    }
                    return adult!=null && best>4;
                }
                @Override public boolean canContinueToUse() {
                    return isBaby() && !getNavigation().isDone() && adult.isAlive() && distanceToSqr(adult)>1 && distanceToSqr(adult)<121;
                }
                @Override public void start() { next=0; }
                @Override public void tick() {
                    if (tickCount>=next) {
                        next=tickCount+10;
                        getNavigation().moveTo(adult,1.15);
                    }
                }
                @Override public void stop() {
                    adult=null;
                    next=tickCount+20;
                    getNavigation().stop();
                }
            });
            goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.85));
        } else if (spider()) {
            goalSelector.addGoal(0,new FloatGoal(this));
            targetSelector.addGoal(1,new HurtByTargetGoal(this));
            goalSelector.addGoal(1,new MeleeAttackGoal(this,1.15,false));
            goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.5,160) {
                @Override public boolean canUse() { return state()==0 && super.canUse(); }
            });
        }
    }

    @Override public int harvestRemaining(net.minecraft.world.phys.Vec3 hit) {
        return gourd() && state()==0?Math.max(1,6*HarvestTempo.MINUTE-delay):0;
    }

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!gourd() || !player.getItemInHand(hand).isEmpty()) return super.mobInteract(player,hand);
        if (state()==0) {
            HarvestAnimal.waiting(player,harvestRemaining(null),"message.miststar.harvest.plant.sap");
            return super.mobInteract(player,hand);
        }
        if (!level().isClientSide) {
            entityData.set(STATE,state()-1);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get("hollow_gourd_sap")));
            Wildlife.award(player,"sugar_rain");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void scatter(ServerLevel w) {
        if (tickCount%20!=0) return;
        var at=Wingseed.launch(this);
        if (!isAlive() || !onGround() || isInWaterOrBubble() || !Wingseed.clear(w,at)) {
            entityData.set(READY,false);
            return;
        }
        boolean cold=Wingseed.flurry(w,BlockPos.containing(at));
        if (cold && seedDelay>400) seedDelay=20;
        if (seedDelay>0) seedDelay-=20;
        if (seedDelay>0) return;
        if (!entityData.get(READY)) {
            entityData.set(READY,true);
            return;
        }
        entityData.set(READY,false);
        seedDelay=Wingseed.release(this,cold)?(cold?320:1800):120;
    }
    boolean primed() { return gourd() && entityData.get(READY); }

    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && isEffectiveAi() && !mouse() && !spider() && !gourd()) {
            hidingUntil=tickCount+(clam()?40:80);
            if (clam()) entityData.set(STATE,1);
            else getNavigation().stop();
        }
        return true;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var world=(ServerLevel)level();
        if (gourd()) {
            scatter(world);
            if (state()<4 && ++delay>=6*HarvestTempo.MINUTE) {
                delay=0;
                entityData.set(STATE,state()+1);
            }
            return;
        }
        if (tickCount%10!=0) return;
        if (clam()) {
            boolean closed=tickCount<hidingUntil || world.getNearestPlayer(this,2)!=null;
            entityData.set(STATE,closed?1:0);
        } else if (mouse()) {
            // 搬走一颗掉落的果实，吃完之前不再拾取
            if (delay>0) {
                delay-=10;
                if (delay==0) entityData.set(STATE,0);
            } else if (!alarm.alert() && getNavigation().isDone()) {
                for (var fruit:world.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(3,1,3),
                        e->e.getItem().is(Wildlife.get("vapor_cloud_fruit_whole")) || !PlanetEcology.nativeWorld(world)
                                && (e.getItem().is(Items.APPLE) || e.getItem().is(Items.SWEET_BERRIES)))) {
                    if (distanceToSqr(fruit)>.5) getNavigation().moveTo(fruit,1);
                    else if (!fruit.hasPickUpDelay() && world.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
                        if (isBaby() && fruit.getItem().is(Wildlife.get("vapor_cloud_fruit_whole"))
                                && fruit.getOwner() instanceof Player owner) Wildlife.award(owner,"little_porter");
                        var rest=fruit.getItem().copy();
                        rest.shrink(1);
                        if (rest.isEmpty()) fruit.discard();
                        else fruit.setItem(rest);
                        delay=200;
                        entityData.set(STATE,1);
                    }
                    break;
                }
            }
        } else if (spider()) {
            // 丝网只迟滞树下的大型野兽，路人和小动物可穿行
            boolean grip=false;
            if (world.isNight() && getTarget()==null && BlockPos.findClosestMatch(blockPosition(),3,1,
                    q->world.getBlockState(q).is(BlockTags.LOGS)).isPresent()) {
                for (var drake:world.getEntitiesOfClass(WhiskerDrake.class,getBoundingBox().inflate(4,1,4),Entity::isAlive)) {
                    if (!drake.weave(this)) continue;
                    getNavigation().stop();
                    getLookControl().setLookAt(drake);
                    entityData.set(STATE,1);
                    return;
                }
                for (var prey:world.getEntitiesOfClass(Animal.class,getBoundingBox().inflate(3,1,3),
                        a->a.getBbWidth()>=1.2f && !a.isVehicle() && !a.hasCustomName())) {
                    if (!hasLineOfSight(prey)) continue;
                    getNavigation().stop();
                    getLookControl().setLookAt(prey);
                    prey.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,24,2,false,false));
                    grip=true;
                    break;
                }
            }
            entityData.set(STATE,grip?1:0);
        } else if (tickCount<hidingUntil) getNavigation().stop();
        else if (tickCount%80==0) {
            // 只朝有土壤支撑且光照更好的位置缓慢蠕行
            var here=blockPosition();
            int light=world.getMaxLocalRawBrightness(here);
            BlockPos best=here;
            for (int n=0;n<10;n++) {
                var q=here.offset(random.nextInt(9)-4,0,random.nextInt(9)-4);
                if (!world.hasChunkAt(q)) continue;
                int value=world.getMaxLocalRawBrightness(q);
                if (value>light && world.getBlockState(q.below()).is(BlockTags.DIRT) && world.isEmptyBlock(q)) {
                    best=q;
                    light=value;
                }
            }
            if (!best.equals(here)) getNavigation().moveTo(best.getX()+.5,best.getY(),best.getZ()+.5,1);
        }
    }
}
