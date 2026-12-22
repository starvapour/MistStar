package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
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

final class RosebandKit extends PathfinderMob {
    static final String ID="roseband_kit",DROP=ID+"_observation";
    static final int WATCH=0,HOP=1,BEG=2;
    static final float WIDTH=.933f,HEIGHT=.444f;
    static DeferredHolder<EntityType<?>, EntityType<RosebandKit>> TYPE;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(RosebandKit.class,EntityDataSerializers.INT);
    private int quiet,alarm,jump,rivalry;
    private float hop,oldHop;
    static void register(){
        TYPE=Wildlife.animal(ID,RosebandKit::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.228).add(Attributes.STEP_HEIGHT,.52));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    RosebandKit(EntityType<? extends RosebandKit> t,Level w){super(t,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(MODE,WATCH);}
    @Override protected NarrowNavigation createNavigation(Level w){return new NarrowNavigation(this,w);}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    int mode(){return entityData.get(MODE);}
    void preview(int form){if(!isAddedToLevel())entityData.set(MODE,form);}
    float wag(float t){return Mth.cos((tickCount+t)*(mode()==BEG?.25f:.105f));}
    float tilt(float t){return (mode()==WATCH?.34f:mode()==HOP?.09f:.12f)*Mth.sin((tickCount+t)*.084f);}
    float lift(float t){
        if(!isAddedToLevel() && mode()==HOP)return .5f-.5f*Mth.cos((tickCount+t)*.32f);
        return Mth.lerp(t,oldHop,hop);
    }
    float reach(float t){return mode()==BEG?1:lift(t);}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.68,114){
            @Override public boolean canUse(){return alarm==0 && mode()==WATCH && getNavigation().isDone() && super.canUse();}
            @Override public boolean canContinueToUse(){return alarm==0 && mode()==WATCH && super.canContinueToUse();}
        });
    }
    static boolean habitat(EntityType<RosebandKit> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.getWorldBorder().isWithinBounds(p) || !w.getFluidState(p).isEmpty())return false;
        var bed=w.getBlockState(p.below());
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION){
            if(!w.getBiome(p).is(FOREST) || !bed.is(BlockTags.DIRT)
                    || !w.getEntitiesOfClass(RosebandKit.class,new AABB(p).inflate(36),Entity::isAlive).isEmpty())return false;
            if(BlockPos.findClosestMatch(p.above(2),6,3,q->w.hasChunkAt(q)
                    && (w.getBlockState(q).is(BlockTags.LOGS) || w.getBlockState(q).is(BlockTags.LEAVES))).isEmpty())return false;
        }
        return bed.isFaceSturdy(w,p.below(),Direction.UP) && w.noCollision(type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)));
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    private boolean active(){
        return isAlive() && !isNoAi() && quiet==0 && alarm==0 && !isInWater() && !isPassenger() && !isLeashed()
                && level().getDifficulty()!=Difficulty.PEACEFUL;
    }
    boolean affected(Player p){
        return active() && p.level()==level() && p.isAlive() && p.hurtTime==0 && !p.isCreative() && !p.isSpectator()
                && !p.isUnderWater() && distanceToSqr(p)<=16 && p.hasLineOfSight(this);
    }
    private void leave(Vec3 from,int ticks){
        var dir=position().subtract(from).multiply(1,0,1);
        if(dir.lengthSqr()<.001)dir=Vec3.directionFromRotation(0,getYRot()+180);
        var to=position().add(dir.normalize().scale(5));
        alarm=ticks;entityData.set(MODE,WATCH);
        getNavigation().moveTo(to.x,to.y,to.z,1.35);
    }
    @Override public boolean hurt(DamageSource src,float amount){
        if(src.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) && src.getDirectEntity() instanceof Player p && affected(p)){
            if(p instanceof ServerPlayer server)server.displayClientMessage(Component.translatable("message.miststar.roseband_hesitation"),true);
            return false;
        }
        if(!super.hurt(src,amount))return false;
        if(level() instanceof ServerLevel){
            if(!isAlive() && src.getDirectEntity() instanceof MountainBristle.Ball b && !b.adult()
                    && b.getOwner() instanceof ServerPlayer shooter && distanceToSqr(shooter)>16)
                Wildlife.award(shooter,"beyond_the_scent");
            else if(isAlive())leave(src.getSourcePosition()==null?position():src.getSourcePosition(),110);
        }
        return true;
    }
    private static boolean water(ItemStack stack){
        return stack.is(Items.POTION) && ItemStack.isSameItemSameComponents(stack,PotionContents.createItemStack(Items.POTION,Potions.WATER));
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        var stack=p.getItemInHand(hand);boolean drink=water(stack);
        if(quiet>0 || alarm>0 || !isAlive() || !drink && (!stack.has(DataComponents.FOOD) || stack.getMaxStackSize()<=1))
            return super.mobInteract(p,hand);
        if(level() instanceof ServerLevel w){
            if(drink)p.setItemInHand(hand,ItemUtils.createFilledResult(stack,p,new ItemStack(Items.GLASS_BOTTLE)));
            else stack.consume(1,p);
            playSound(drink?SoundEvents.GENERIC_DRINK:SoundEvents.GENERIC_EAT,.65f,1.34f);
            w.sendParticles(ParticleTypes.HAPPY_VILLAGER,getX(),getY()+.27,getZ(),3,.09,.06,.09,.01);
            quiet=480;leave(p.position(),86);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    boolean drawn(Mob m){
        if(!active() || m==this || m instanceof RosebandKit || !LureInsect.wild(m)
                || m instanceof Understory u && !u.mouse() || m.isInWater() || m.getBbWidth()>2.5
                || m.level()!=level() || m.getTarget()!=null && m.getTarget()!=this)return false;
        return distanceToSqr(m)<=(m instanceof Wildlife.Night?144:36) && hasLineOfSight(m);
    }
    void entice(ServerLevel w){
        if(!active())return;
        var candidates=w.getEntitiesOfClass(PathfinderMob.class,getBoundingBox().inflate(12,4,12),this::drawn);
        candidates.sort(Comparator.comparingDouble(m->distanceToSqr(m)));
        PathfinderMob first=null;int count=0;
        for(var mob:candidates){
            if(++count>6)break;
            if(mob.getTarget()==this)mob.setTarget(null);
            mob.getLookControl().setLookAt(this);
            if(distanceToSqr(mob)>2.1){mob.getNavigation().moveTo(this,1.11);continue;}
            mob.getNavigation().stop();
            if(first==null){first=mob;continue;}
            if(rivalry>0 || mob.distanceToSqr(first)>3.7 || !mob.hasLineOfSight(first) || mob.isAlliedTo(first))continue;
            rivalry=55;
            mob.swing(InteractionHand.MAIN_HAND);
            first.hurt(w.damageSources().mobAttack(mob),1);
            if(first.isAlive())mob.hurt(w.damageSources().mobAttack(first),1);
        }
    }
    boolean approach(Player p){
        if(!affected(p))return false;
        getLookControl().setLookAt(p);
        var dir=p.position().subtract(position()).multiply(1,0,1);
        if(dir.lengthSqr()<1.05){getNavigation().stop();entityData.set(MODE,BEG);return true;}
        if(!onGround() || jump>0 || Math.abs(getY()-p.getY())>.84)return false;
        var step=dir.normalize().scale(.14);
        var box=getBoundingBox().expandTowards(step.scale(5)).expandTowards(0,.38,0);
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        if(!level().hasChunksAt(lo,hi) || !level().getWorldBorder().isWithinBounds(lo)
                || !level().getWorldBorder().isWithinBounds(hi) || !level().noCollision(this,box)
                || level().containsAnyLiquid(box))return false;
        var landing=BlockPos.containing(position().add(step.scale(5))).below();
        if(!level().getBlockState(landing).isFaceSturdy(level(),landing,Direction.UP))return false;
        float yaw=(float)Math.toDegrees(Math.atan2(-step.x,step.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        getNavigation().stop();jump=12;entityData.set(MODE,HOP);
        setDeltaMovement(step.x,.184,step.z);
        return true;
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!isAlive())return;
        if(level() instanceof ServerLevel w && !isNoAi()){
            if(quiet>0)quiet--;
            if(alarm>0)alarm--;
            if(rivalry>0)rivalry--;
            if(jump>0)jump--;
            if(mode()==HOP && onGround() && jump<10)entityData.set(MODE,WATCH);
            if(tickCount%15==0)entice(w);
            if(tickCount%6==0 && active()){
                var p=w.getEntitiesOfClass(Player.class,getBoundingBox().inflate(4),this::affected).stream()
                        .min(Comparator.comparingDouble(e->distanceToSqr(e))).orElse(null);
                if((p==null || !approach(p)) && mode()==BEG)entityData.set(MODE,WATCH);
            }else if(mode()==BEG && !active())entityData.set(MODE,WATCH);
        }
        oldHop=hop;
        hop=Mth.clamp(hop+(mode()==HOP && !onGround()?.4f:-.4f),0,1);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("Satisfied",quiet);t.putInt("Fright",alarm);t.putInt("Contest",rivalry);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);quiet=t.getInt("Satisfied");alarm=t.getInt("Fright");rivalry=t.getInt("Contest");
    }
}
