package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;

final class FruitMimicBug extends PathfinderMob implements HarvestAnimal.Target {
    @Override public int harvestRemaining(net.minecraft.world.phys.Vec3 hit) { return isBaby()?0:brood; }

    static final String ID="fruit_mimic_bug", MEAT=ID+"_meat";
    static final String COOKED="cooked_fruit_mimic_bug";
    private static final EntityDataAccessor<Boolean> MELON=SynchedEntityData.defineId(FruitMimicBug.class,EntityDataSerializers.BOOLEAN);
    boolean melonForm(){return entityData.get(MELON);}
    void melon(){
        entityData.set(HOLLOW,false);
        entityData.set(LARVA,false);
        entityData.set(MELON,true);
        refreshDimensions();
    }
    void previewMimic(int form){
        if(isAddedToLevel())return;
        if(form==1 || form==2)hollow();
        else if(form==3)larva(true);
        else if(form==4 || form==5)melon();
        if(form==2 || form==5)reveal(50);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){
        return melonForm()?EntityDimensions.scalable(.39f,.28125f):super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==MELON)refreshDimensions();
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData data){
        var result=super.finalizeSpawn(w,d,reason,data);
        if(reason==MobSpawnType.NATURAL && random.nextInt(24)==0 && PlanetEcology.nativeWorld(level())
                && w.getBlockState(blockPosition().below()).is(BlockTags.DIRT)){
            for(var dir:Direction.Plane.HORIZONTAL){
                var q=blockPosition().relative(dir);
                if(w.hasChunkAt(q) && w.getBlockState(q).getBlock() instanceof NativeMeadow.Grass){
                    melon();
                    break;
                }
            }
        }
        return result;
    }
    static int adminMimic(ServerPlayer p,BlockPos b,boolean larva){
        var w=p.serverLevel();
        if(!w.hasChunkAt(b) || w.isOutsideBuildHeight(b) || !w.getWorldBorder().isWithinBounds(b)
                || !w.mayInteract(p,b) || !w.getFluidState(b).isEmpty())return AdminFeather.fail(p,ID+"_fail");
        var bug=Wildlife.FRUIT_BUG.get().create(w);
        if(bug==null)return 0;
        if(larva)bug.larva(true);else bug.melon();
        bug.moveTo(b,p.getYRot(),0);
        if(!w.noCollision(bug) || !w.addFreshEntity(bug))return AdminFeather.fail(p,ID+"_fail");
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("specimen.miststar.fruit_mimic_bug."+(larva?3:4)),true);
        return 1;
    }
    private static final EntityDataAccessor<Boolean> OPEN=SynchedEntityData.defineId(FruitMimicBug.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LARVA=SynchedEntityData.defineId(FruitMimicBug.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> HOLLOW=SynchedEntityData.defineId(FruitMimicBug.class,EntityDataSerializers.BOOLEAN);
    boolean fromHollow() { return entityData.get(HOLLOW); }
    void hollow() {
        entityData.set(MELON,false);
        entityData.set(HOLLOW,true);
        entityData.set(LARVA,false);
        getAttribute(Attributes.SCALE).setBaseValue(.65);
        refreshDimensions();
    }
    private int alarm,brood;
    private float previous,opening;

    FruitMimicBug(EntityType<? extends FruitMimicBug> type,Level world) { super(type,world); }

    static boolean habitat(EntityType<FruitMimicBug> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos pos,RandomSource random) {
        var bed=world.getBlockState(pos.below());
        return (bed.is(BlockTags.DIRT) || bed.is(BlockTags.LEAVES)) && world.getFluidState(pos).isEmpty();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MELON,false);
        b.define(OPEN,false);
        b.define(HOLLOW,false);
        b.define(LARVA,false);
    }

    @Override public boolean isBaby() { return entityData.get(LARVA); }

    private void larva(boolean young) {
        entityData.set(MELON,false);
        entityData.set(LARVA,young);
        getAttribute(Attributes.SCALE).setBaseValue(young?.6:1);
        refreshDimensions();
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("YellowMelon",melonForm());
        tag.putBoolean("HollowFruit",fromHollow());
        tag.putBoolean("Larva",isBaby());
        tag.putInt("BroodRecovery",brood);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        brood=tag.getInt("BroodRecovery");
        entityData.set(HOLLOW,false);
        entityData.set(MELON,false);
        if (tag.getBoolean("YellowMelon")){melon();return;}
        if (tag.getBoolean("HollowFruit")) hollow();
        else if (tag.contains("Larva")) larva(tag.getBoolean("Larva"));
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.25));
    }

    void reveal(int ticks) {
        alarm=ticks;
        entityData.set(OPEN,true);
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if (isBaby()) {
            if (held.is(Wildlife.get(HollowVine.FRUIT))) {
                if (!level().noCollision(this,getType().getDimensions().scale(.65f).makeBoundingBox(position()))) return InteractionResult.FAIL;
                if (player instanceof ServerPlayer sp) {
                    held.consume(1,sp);
                    hollow();
                    brood=HarvestAnimal.FRUIT_EGGS.duration(random);
                    reveal(50);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (!held.is(Shore.block(ReactiveFlora.FRUIT).asItem())) return super.mobInteract(player,hand);
            if (player instanceof ServerPlayer sp) {
                if(!level().noCollision(this,getType().getDimensions().makeBoundingBox(position())))return InteractionResult.FAIL;
                held.consume(1,player);
                larva(false);
                brood=HarvestAnimal.FRUIT_EGGS.duration(random);
                reveal(50);
                Wildlife.award(sp,"under_rind");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!held.isEmpty()) return super.mobInteract(player,hand);
        if (player.isShiftKeyDown() && player.mayBuild()) {
            if (brood>0) {
                HarvestAnimal.waiting(player,brood,"message.miststar.harvest.animal.fruit");
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            for (var dir:Direction.Plane.HORIZONTAL) {
                var pos=blockPosition().relative(dir);
                var fruit=level().getBlockState(pos);
                if (!fruit.is(Shore.block(ReactiveFlora.FRUIT)) || fruit.getValue(ReactiveFlora.HIDDEN)
                        || fruit.getValue(ReactiveFlora.POPS)==100 || !level().mayInteract(player,pos)) continue;
                if (level() instanceof ServerLevel server) {
                    if (!server.setBlockAndUpdate(pos,fruit.setValue(ReactiveFlora.HIDDEN,true))) return InteractionResult.FAIL;
                    brood=HarvestAnimal.FRUIT_EGGS.duration(random);
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,pos.getX()+.5,pos.getY()+.8,pos.getZ()+.5,3,.1,.1,.1,0);
                    reveal(50);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (player instanceof ServerPlayer sp)
                sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.miststar.fruit_no_eggs"),true);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player instanceof ServerPlayer sp) {
            reveal(50);
            if(melonForm())Wildlife.award(sp,"sweet_surprise");
            Wildlife.award(sp,"false_fruit");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (isBaby()) return;
        if (hurtTime>0) reveal(50);
        if (alarm>0) {
            if (--alarm==0) entityData.set(OPEN,false);
            return;
        }
        // 只在伪装静止时伏击近身的小型鸣鸟
        if ((tickCount+getId())%10!=0 || !onGround() || !getNavigation().isDone()) return;
        for (var bird:level().getEntitiesOfClass(Drifter.class,getBoundingBox().inflate(.6),
                e->e.getType()==Wildlife.SONGBIRD.get() && e.isAlive())) {
            if (!hasLineOfSight(bird)) continue;
            lookAt(bird,180,90);
            reveal(24);
            doHurtTarget(bird);
            break;
        }
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && brood>0) brood--;
        if (level().isClientSide) {
            previous=opening;
            opening=net.minecraft.util.Mth.approach(opening,entityData.get(OPEN)?1f:0f,.14f);
        }
    }

    float opening(float partial) { return net.minecraft.util.Mth.lerp(partial,previous,opening); }
    boolean displayed() { return entityData.get(OPEN); }

    static void emerge(ServerLevel world,BlockPos pos,boolean young) {
        var bug=Wildlife.FRUIT_BUG.get().create(world);
        if (bug==null) return;
        bug.moveTo(pos,world.random.nextFloat()*360,0);
        if (young) bug.larva(true);
        else bug.reveal(50);
        world.addFreshEntity(bug);
    }
}
