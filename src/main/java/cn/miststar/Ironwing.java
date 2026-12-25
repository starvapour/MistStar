package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class Ironwing extends PathfinderMob implements Specimen.Animated {
    static final String ID="groundshield_wing_beast",DROP=ID+"_wing_observation";
    static final float WIDTH=1.68f,HEIGHT=1.93f;
    private static final ResourceLocation RIFT=ResourceLocation.parse("miststar:xundi_rift");
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Integer> PLATES=SynchedEntityData.defineId(Ironwing.class,EntityDataSerializers.INT);
    private int wait,retreat,meal,action;
    private Vec3 escape;
    boolean display;
    Ironwing(EntityType<? extends Ironwing> t,Level w){super(t,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(PLATES,0);}
    int poseIndex(){return entityData.get(PLATES);}
    private void pose(int n){entityData.set(PLATES,n);}
    void preview(int form){display=true;pose(form==2?10:form==1?5:0);}
    @Override public void previewTick(int tick){
        display=true;
        int form=(tick/72)%3,target=form==2?10:form==1?5:0;
        pose(poseIndex()+Integer.signum(target-poseIndex()));
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(1.7,.1,1.7);}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.76,110){
            @Override public boolean canUse(){return getTarget()==null && retreat==0 && action==0 && super.canUse();}
            @Override public boolean canContinueToUse(){return getTarget()==null && retreat==0 && action==0 && super.canContinueToUse();}
        });
    }
    static boolean room(LevelReader w,Vec3 p,Entity self,boolean extended){
        double k=self instanceof Ironwing m?m.getScale():1;
        double span=(extended?4.52:WIDTH)*k;
        var box=new AABB(p.x-span/2,p.y,p.z-span/2,p.x+span/2,p.y+HEIGHT*k,p.z+span/2);
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);var hi=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(lo,hi) && !w.isOutsideBuildHeight(hi) && w.getWorldBorder().isWithinBounds(lo)
                && w.getWorldBorder().isWithinBounds(hi) && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static boolean habitat(EntityType<Ironwing> t,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
            || !room(w,Vec3.atBottomCenterOf(p),null,false))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        return w.getDifficulty()!=Difficulty.PEACEFUL && (w.getBiome(p).is(FOREST) || w.getBiome(p).is(RIFT))
                && !w.getBlockState(p.below()).is(BlockTags.LEAVES) && room(w,Vec3.atBottomCenterOf(p),null,true)
                && w.getEntitiesOfClass(Ironwing.class,new AABB(p).inflate(48),Entity::isAlive).isEmpty();
    }
    private Vec3 facing(){return Vec3.directionFromRotation(0,yBodyRot);}
    boolean blocks(Vec3 source){
        if(source==null || poseIndex()<9)return false;
        Vec3 offset=source.subtract(position().add(0,getBbHeight()*.56,0));
        return offset.normalize().dot(facing())>.59;
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        return super.checkSpawnObstruction(w) && room(w,position(),this,false);
    }
    @Override public boolean hurt(DamageSource s,float amount){
        Vec3 src=s.getSourcePosition();
        if(!s.is(DamageTypeTags.BYPASSES_ARMOR) && blocks(src) && (s.getEntity() instanceof LivingEntity ||
                s.is(DamageTypeTags.IS_EXPLOSION) || s.is(DamageTypeTags.IS_PROJECTILE))){
            amount*=.16f;
            if(!level().isClientSide)playSound(SoundEvents.SHIELD_BLOCK,1,.64f);
        }
        if(!super.hurt(s,amount))return false;
        if(!level().isClientSide && isAlive()){
            if(amount>=12 || getHealth()<getMaxHealth()*.33 || hasEffect(MobEffects.POISON)) breakOff(src);
            else if(retreat==0 && s.getEntity() instanceof Player p && hostile(p))setTarget(p);
        }
        return true;
    }
    private void breakOff(Vec3 source){
        escape=source==null?facing().scale(-1):position().subtract(source).multiply(1,0,1).normalize();
        setTarget(null);getNavigation().stop();pose(0);action=0;retreat=160;
    }
    boolean hostile(Player p){
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && !p.getAbilities().flying && !isAlliedTo(p)
                && level().getDifficulty()!=Difficulty.PEACEFUL && canAttack(p);
    }
    boolean prey(Mob m){
        return (m instanceof RockLizard || m.getType()==Wildlife.LEAF.get())
            && m.isAlive() && !m.isBaby() && !m.hasCustomName() && !m.isPersistenceRequired() && !m.isLeashed()
            && !m.isVehicle() && !m.isPassenger() && !m.isNoAi() && m.getTeam()==null && m.getTags().isEmpty()
            && !m.isInWater() && !m.isInvulnerable() && canAttack(m);
    }
    private int bankDefense;
    boolean challengeBank(FootmawDrake drake){
        if(!drake.protectingBank() || getTarget()!=null || bankDefense>0 || retreat>0 || wait>0 || action>0 || hasEffect(MobEffects.POISON)
                || !LureInsect.wild(this) || !LureInsect.wild(drake) || level().getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL
                || !canAttack(drake) || isAlliedTo(drake) || distanceToSqr(drake)>49 || !hasLineOfSight(drake))return false;
        bankDefense=85;setTarget(drake);return true;
    }
    private boolean valid(LivingEntity t){
        return t.level()==level() && t.isAlive() && distanceToSqr(t)<324 && (t instanceof Player p?hostile(p):t instanceof FootmawDrake drake?bankDefense>0 && level().getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL && LureInsect.wild(drake) && (bankDefense%10!=0 || drake.protectingBank()) && !isAlliedTo(drake) && canAttack(drake):t instanceof Mob m && prey(m));
    }
    private boolean clearRay(Vec3 p){
        return level().clip(new ClipContext(getEyePosition(),p,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }
    private boolean poison(AreaEffectCloud cloud){
        var tag=cloud.saveWithoutId(new CompoundTag()).get("potion_contents");
        if(tag==null)return false;
        var contents=PotionContents.CODEC.parse(level().registryAccess().createSerializationContext(NbtOps.INSTANCE),tag).result();
        if(contents.isEmpty())return false;
        for(var effect:contents.get().getAllEffects())if(effect.getEffect()==MobEffects.POISON)return true;
        return false;
    }
    void gust(ServerLevel w){
        Vec3 dir=facing();
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP,.93f,.52f);
        for(int i=0;i<3;i++){
            Vec3 p=position().add(dir.scale(1.1+i*.75)).add(0,.34,0);
            if(!clearRay(p))break;
            w.sendParticles(ParticleTypes.CLOUD,p.x,p.y,p.z,6,.55,.18,.55,.025);
        }
        for(var cloud:w.getEntitiesOfClass(AreaEffectCloud.class,getBoundingBox().inflate(4))){
            Vec3 delta=cloud.position().subtract(position());
            if(delta.lengthSqr()>16 || delta.normalize().dot(dir)<.55 || !clearRay(cloud.position().add(0,.1,0)) || !poison(cloud))continue;
            float r=cloud.getRadius()-1.3f;
            if(r<.5f)cloud.discard();else cloud.setRadius(r);
        }
    }
    private void acquire(ServerLevel w){
        Player p=w.getNearestPlayer(getX(),getY(),getZ(),7,e->e instanceof Player player && hostile(player) && hasLineOfSight(player));
        if(p!=null){setTarget(p);return;}
        if(meal==0)for(var m:w.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(10,3,10),this::prey))
            if(hasLineOfSight(m)){setTarget(m);return;}
        if(wait==0 && !w.getEntitiesOfClass(CrookedTubeGnat.class,getBoundingBox().inflate(6),g->g.isAlive() && !g.isSilent() && hasLineOfSight(g)).isEmpty()){
            playSound(SoundEvents.RAVAGER_AMBIENT,.55f,.8f);wait=72;
        }
    }
    boolean begin(){
        if(!onGround() || !room(level(),position(),this,true))return false;
        getNavigation().stop();
        action=32;pose(1);
        playSound(SoundEvents.RAVAGER_ROAR,.87f,1.15f);
        return true;
    }
    private void hit(LivingEntity target,float damage,double reach){
        var offset=target.position().subtract(position());
        if(valid(target) && offset.length()<reach+target.getBbWidth()/2 && facing().dot(offset.normalize())>.43 && hasLineOfSight(target)){
            target.hurt(damageSources().mobAttack(this),damage);
            if(!target.isAlive() && target instanceof Mob && !(target instanceof FootmawDrake))meal=2000;
        }
    }
    private void fight(ServerLevel w){
        if(bankDefense>0)bankDefense--;
        if(wait>0)wait--;
        if(meal>0)meal--;
        if(retreat==0 && hasEffect(MobEffects.POISON))breakOff(getTarget()==null?null:getTarget().position());
        if(retreat>0){
            if(--retreat%14==0 && escape!=null){
                Vec3 p=position().add(escape.scale(7));getNavigation().moveTo(p.x,p.y,p.z,1.21);
            }
            return;
        }
        var t=getTarget();
        if(t!=null && !valid(t)){setTarget(null);getNavigation().stop();action=0;pose(0);return;}
        if(t==null){
            if(tickCount%17==0)acquire(w);
            return;
        }
        double distance=distanceTo(t);
        if(action>0){
            if(!room(w,position(),this,true)){pose(0);action=0;wait=24;return;}
            int step=33-action--;
            pose(Math.min(10,Math.min(step,33-step)));
            if(step==6)gust(w);
            if(step==11 && room(w,position().add(facing().scale(.62)),this,true)){
                boolean hop=onGround() && room(w,position().add(facing().scale(.62)).add(0,.76,0),this,true);
                setDeltaMovement(facing().scale(hop?.31:.45).add(0,hop?.24:0,0));hasImpulse=true;
            }
            if(step==15)hit(t,9,2.45);
            if(step==26)hit(t,6,2.63);
            if(action==0){pose(0);wait=58;}
            return;
        }
        Vec3 d=t.position().subtract(position());
        float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        if(distance<3.48 && wait==0 && hasLineOfSight(t)){
            if(begin())return;
            if(!(t instanceof FootmawDrake) && distance<1.67+t.getBbWidth()/2){hit(t,5,1.67);wait=28;return;}
        }
        if(tickCount%6==0)getNavigation().moveTo(t,1.14);
    }
    boolean canDive(LivingEntity target){
        return retreat==0 && !hasEffect(MobEffects.POISON) && target instanceof Player p && hostile(p);
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !DiveCombat.travel(this))super.travel(input);
    }
    @Override public void aiStep(){
        super.aiStep();
        if(level() instanceof ServerLevel w && isAlive() && !isNoAi()){
            if(DiveCombat.active(this)){action=0;pose(DiveCombat.stunned(this)?0:5);}
            else {
                if(action==0 && poseIndex()!=0)pose(0);
                fight(w);
            }
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putInt("Rest",meal);tag.putInt("Avoid",retreat);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);meal=Mth.clamp(tag.getInt("Rest"),0,2000);retreat=Mth.clamp(tag.getInt("Avoid"),0,160);
        if(retreat>0)escape=facing().scale(-1);
    }
}
