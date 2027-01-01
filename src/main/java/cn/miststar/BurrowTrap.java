package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class BurrowTrap extends PathfinderMob implements Specimen.Animated {
    static final String ID="burrow_trap_beast",DROP=ID+"_observation";
    static final float WIDTH=.92f,HEIGHT=.17f;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final ResourceLocation PLAIN=ResourceLocation.parse("miststar:prairie");
    private static final EntityDataAccessor<Boolean> OPEN=SynchedEntityData.defineId(BurrowTrap.class,EntityDataSerializers.BOOLEAN);
    private int ticks,recovery;
    boolean display;
    private LivingEntity victim;
    private float oldGap,gap;
    BurrowTrap(EntityType<? extends BurrowTrap> type,Level level){
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(OPEN,false);
    }
    boolean open(){return entityData.get(OPEN);}
    float gap(float partial){return Mth.lerp(partial,oldGap,gap);}
    void preview(int form){display=true;oldGap=gap=form==1?1:0;}
    @Override public void previewTick(int tick){
        display=true;
        oldGap=gap;gap=Specimen.approach(gap,(tick/72)%2==1?1:0,.12f);
    }
    @Override public boolean isPushable(){return false;}
    @Override public void push(Entity other){}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType fluid){return false;}
    @Override public boolean canBeLeashed(){return false;}
    @Override protected boolean canRide(Entity e){return false;}
    @Override public void move(MoverType type,Vec3 move){setDeltaMovement(Vec3.ZERO);}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    static boolean supported(LevelReader w,BlockPos p){
        return w.hasChunkAt(p) && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                && w.getFluidState(p).isEmpty() && w.noCollision(EntityDimensions.scalable(WIDTH,HEIGHT).makeBoundingBox(Vec3.atBottomCenterOf(p)));
    }
    static boolean habitat(EntityType<BurrowTrap> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!supported(w,p) || !w.getEntitiesOfClass(BurrowTrap.class,new AABB(p).inflate(.3),Entity::isAlive).isEmpty()) return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        var soil=w.getBlockState(p.below());
        return (w.getBiome(p).is(FOREST) || w.getBiome(p).is(PLAIN)) && (soil.is(BlockTags.DIRT) || soil.is(BlockTags.SAND))
                && w.getEntitiesOfClass(BurrowTrap.class,new AABB(p).inflate(24),Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        return supported(w,blockPosition()) && Math.abs(getY()-getBlockY())<.01 && super.checkSpawnObstruction(w);
    }
    boolean eligible(LivingEntity e){
        if(e==this || e.level()!=level() || !e.isAlive() || (!e.onGround() && !(e instanceof MottledPlainVulture bird && bird.eating())) || e.isInvulnerable() || e.isInWater()
                || e.isPassenger() || e.isVehicle() || isAlliedTo(e) || Math.abs(e.getY()-getY())>.085
                || Math.abs(e.getX()-getX())>.39 || Math.abs(e.getZ()-getZ())>.39) return false;
        if(e instanceof Player p) return !p.isCreative() && !p.isSpectator() && !p.getAbilities().flying
                && !p.isShiftKeyDown() && MiststarAggro.allows(this,p) && level().getDifficulty()!=Difficulty.PEACEFUL;
        if(!(e instanceof Mob m) || m.hasCustomName() || m.isPersistenceRequired() || m.isLeashed() || m.isNoAi()
                || m.isBaby() || m.getTeam()!=null || !m.getTags().isEmpty() || m instanceof net.minecraft.world.entity.TamableAnimal) return false;
        var type=m.getType();
        return type==MottledPlainVulture.TYPE.get() || type==Wildlife.MOUSE.get() || type==Wildlife.AUK.get()
                || net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(RUNNER);
    }
    private static final ResourceLocation RUNNER=ResourceLocation.parse("miststar:azure_crown_runner");
    boolean spring(LivingEntity e){
        if(recovery>0 || open() || !eligible(e) || !supported(level(),blockPosition())) return false;
        victim=e;ticks=13;
        entityData.set(OPEN,true);
        playSound(SoundEvents.GRAVEL_BREAK,.64f,.68f);
        if(e instanceof Player) {
            if (DayNightEcology.active(level())) e.hurt(damageSources().mobAttack(this),CombatTiers.damage(this));
            FieldEffects.ambush(e,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,14,1,false,false,true));
            victim=null;
        } else FieldEffects.ambush(e,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,9,2,false,false,true));
        return true;
    }
    void digest(){
        if(recovery>0) recovery--;
        if(!open()) return;
        if(victim!=null && !eligible(victim)) victim=null;
        if(--ticks==7 && victim instanceof Mob m && hasLineOfSight(m)){
            m.hurt(damageSources().mobAttack(this),8);
            victim=null;
        }
        if(ticks<=0){
            victim=null;recovery=34;entityData.set(OPEN,false);
            playSound(SoundEvents.MUD_STEP,.56f,.58f);
        }
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource hit,float amount){
        if(!super.hurt(hit,amount)) return false;
        // 火焰和重击会使咬合中断，闭合的陷兽只短暂缩回地下
        if(isAlive() && isEffectiveAi() && (amount>=4 || hit.is(net.minecraft.tags.DamageTypeTags.IS_FIRE))){
            if(open()) playSound(SoundEvents.MUD_STEP,.56f,.58f);
            victim=null;
            ticks=0;
            recovery=Math.max(recovery,34);
            entityData.set(OPEN,false);
        }
        return true;
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!isAlive()) return;
        if(level() instanceof ServerLevel w){
            if(tickCount%10==1 && (!supported(w,blockPosition()) || Math.abs(getY()-getBlockY())>.01)){
                discard();return;
            }
            if(!isNoAi()){
                digest();
                if(!open() && recovery==0 && (tickCount+getId())%2==0){
                    var prey=AiSearch.first(w,LivingEntity.class,getBoundingBox(),this::eligible);
                    if(prey!=null) spring(prey);
                }
            }
        }
        oldGap=gap;
        gap=Mth.clamp(gap+(open()?.36f:-.095f),0,1);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putInt("Rest",open()?34:recovery);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);recovery=Mth.clamp(tag.getInt("Rest"),0,34);
    }
}
