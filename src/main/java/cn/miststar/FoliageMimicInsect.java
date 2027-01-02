package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class FoliageMimicInsect extends FlyingMob implements Specimen.Animated {
    static final String ID="foliage_mimic_insect",DROP=ID+"_mimetic_wing";
    static final int LEAF=0,SWARM=1,ESCAPE=2,RETURN=3;
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(FoliageMimicInsect.class,EntityDataSerializers.INT);
    static DeferredHolder<EntityType<?>, EntityType<FoliageMimicInsect>> TYPE;
    private BlockPos home;
    private LivingEntity victim;
    private int timer,quiet,blocked;
    private Vec3 away;
    private float last,spread;
    static void register(){
        TYPE=Wildlife.animal(ID,FoliageMimicInsect::new,.50f,.25f,()->Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.25));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    FoliageMimicInsect(EntityType<? extends FoliageMimicInsect> type,Level w){
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,LEAF);
    }
    int mode(){return entityData.get(MODE);}
    private void mode(int m){entityData.set(MODE,m);}
    void preview(int form){mode(form==0?LEAF:SWARM);last=spread=form==0?0:1;}
    @Override public void previewTick(int tick){
        int form=(tick/72)%2;
        mode(form==0?LEAF:SWARM);
        last=spread;spread=Specimen.approach(spread,form==0?0:1,.12f);
    }
    float spread(float partial){return Mth.lerp(partial,last,spread);}
    @Override public void aiStep(){
        super.aiStep();last=spread;
        spread=Mth.clamp(spread+(mode()==LEAF?-.16f:.19f),0,1);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        if(home!=null)t.putLong("LeafRest",home.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        home=t.contains("LeafRest")?BlockPos.of(t.getLong("LeafRest")):null;
        if(home==null || distanceToSqr(Vec3.atBottomCenterOf(home))>.05)mode(RETURN);
    }
    static boolean branch(LevelReader w,BlockPos p){
        return w.hasChunkAt(p) && w.isEmptyBlock(p) && w.getBlockState(p.below()).is(Shore.block(GlassThread.LOG));
    }
    static boolean habitat(EntityType<FoliageMimicInsect> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.isEmptyBlock(p))return false;
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION || w.getBiome(p).is(ISLES) && branch(w,p);
    }
    // One scheduled visit per naturally generated vine, never a polling tick on every log.
    static int seed(ServerLevel w,BlockPos vine){
        if(!w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !w.getBiome(vine).is(ISLES)
                || !w.getBlockState(vine).is(Shore.block(GlassThread.ID)))return 0;
        int room=6-w.getEntitiesOfClass(FoliageMimicInsect.class,new AABB(vine).inflate(12),Entity::isAlive).size();
        if(room<=0)return 0;
        int count=0;
        for(var p:BlockPos.betweenClosed(vine.offset(-2,3,-3),vine.offset(6,7,3))){
            if(!branch(w,p) || !w.getEntitiesOfClass(FoliageMimicInsect.class,new AABB(p),Entity::isAlive).isEmpty())continue;
            var insect=TYPE.get().create(w);
            if(insect==null)break;
            insect.home=p.immutable();
            insect.moveTo(Vec3.atBottomCenterOf(p),w.getRandom().nextFloat()*360,0);
            if(w.noCollision(insect) && w.addFreshEntity(insect) && ++count>=Math.min(4,room))break;
        }
        return count;
    }
    static boolean noisy(LivingEntity e){
        return e.isSprinting() || e.fallDistance>1.35f || e.getDeltaMovement().horizontalDistanceSqr()>.08;
    }
    private boolean allowed(LivingEntity e){
        if(e==null || e instanceof FoliageMimicInsect || !e.isAlive() || e.level()!=level() || e.isSpectator() || isAlliedTo(e))return false;
        if(e instanceof Player p)return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL;
        return e instanceof Mob mob && !mob.hasCustomName() && !mob.isLeashed() && !mob.isPersistenceRequired()
            && !mob.isBaby() && !mob.isPassenger() && !(mob instanceof TamableAnimal)
            && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }
    void alarm(ServerLevel w,LivingEntity enemy){
        if(!allowed(enemy) || mode()==ESCAPE)return;
        int count=0;
        for(var member:w.getEntitiesOfClass(FoliageMimicInsect.class,getBoundingBox().inflate(10),
                e->e.isAlive() && e.mode()!=ESCAPE && e.allowed(enemy) && e.hasLineOfSight(enemy))){
            member.victim=enemy;member.timer=110;member.mode(SWARM);
            if(++count>=6)break;
        }
        if(count>0)playSound(SoundEvents.GRASS_BREAK,.57f,1.35f);
    }
    private void evade(Vec3 fire){
        Vec3 dir=position().subtract(fire).multiply(1,0,1);
        if(dir.lengthSqr()<.001)dir=Vec3.directionFromRotation(0,getYRot());
        away=dir.normalize();victim=null;mode(ESCAPE);timer=65;quiet=140;
    }
    @Override public boolean hurt(DamageSource source,float damage){
        if(!super.hurt(source,damage))return false;
        if(level() instanceof ServerLevel w){
            if(isOnFire())evade(position());
            else if(source.getEntity() instanceof LivingEntity enemy)alarm(w,enemy);
        }
        return true;
    }
    private void moveToPoint(Vec3 dest,double speed){
        Vec3 delta=dest.subtract(position());
        if(horizontalCollision || isInWater())delta=delta.add(0,Math.abs(delta.y)+1,0);
        Vec3 v=delta.normalize().scale(Math.min(speed,delta.length()));
        if(!level().hasChunkAt(BlockPos.containing(position().add(v))))v=Vec3.ZERO;
        if(v.horizontalDistanceSqr()>.00001){
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));setYBodyRot(getYRot());setYHeadRot(getYRot());
        }
        setDeltaMovement(v);move(MoverType.SELF,v);
    }
    private void calm(){
        mode(RETURN);victim=null;quiet=80;timer=0;
    }
    private boolean perch(ServerLevel w,BlockPos p){
        return w.hasChunkAt(p) && w.isEmptyBlock(p) && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        if(quiet>0)quiet--;
        int phase=tickCount+getId();
        var here=blockPosition();
        if(mode()!=ESCAPE && (phase%32==0 || isOnFire())){
            var flame=BlockPos.findClosestMatch(here,3,2,p->w.hasChunkAt(p) && w.getBlockState(p).is(BlockTags.FIRE));
            if(flame.isPresent() || isOnFire())evade(flame.orElse(here).getCenter());
        }
        if(mode()==ESCAPE){
            moveToPoint(position().add(away).add(0,timer>45?1.6:-.14,0),.22);
            if(--timer<=0)calm();
            return;
        }
        if(mode()==SWARM){
            if(--timer<=0 || !allowed(victim) || distanceToSqr(victim)>225 || !hasLineOfSight(victim)
                    || home!=null && distanceToSqr(home.getCenter())>324){calm();return;}
            Vec3 aim=victim.getBoundingBox().getCenter();
            if(timer>103){setDeltaMovement(Vec3.ZERO);return;}
            moveToPoint(aim,.28);
            if(phase%18==0 && getBoundingBox().inflate(.42).intersects(victim.getBoundingBox()) && hasLineOfSight(victim))
                victim.hurt(w.damageSources().mobAttack(this),2);
            return;
        }
        if(home!=null && !perch(w,home))home=null;
        if(home==null && (tickCount<=1 || phase%40==0)){
            // 搜的是栖点下方的支撑枝，向下平移一格才能覆盖跨区段的最低一层
            var log=Shore.block(GlassThread.LOG);
            if(AiSearch.sections(w,here.below(),8,6,s->s.is(log))!=0)
                home=BlockPos.findClosestMatch(here,8,6,p->branch(w,p)).map(BlockPos::immutable).orElse(null);
            if(home==null){
                var support=new BlockPos.MutableBlockPos();
                for(var p:BlockPos.withinManhattan(here,3,4,3)){
                    if(!w.hasChunkAt(p) || !w.isEmptyBlock(p))continue;
                    support.setWithOffset(p,Direction.DOWN);
                    if(w.getBlockState(support).isFaceSturdy(w,support,Direction.UP)){
                        home=p.immutable();
                        break;
                    }
                }
            }
        }
        if(home==null){
            mode(RETURN);moveToPoint(position().add(0,getY()<w.getMinBuildHeight()+2?.08:-.06,0),.08);return;
        }
        Vec3 anchor=Vec3.atBottomCenterOf(home);
        if(distanceToSqr(anchor)>.0001){
            mode(RETURN);
            if(horizontalCollision || verticalCollision){
                if(++blocked>16){blocked=0;home=null;return;}
            }else blocked=0;
            moveToPoint(anchor,.16);return;
        }
        mode(LEAF);setDeltaMovement(Vec3.ZERO);
        if(phase%10==0 && quiet==0){
            for(var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(5),this::allowed)){
                if(!hasLineOfSight(e))continue;
                if(noisy(e)){alarm(w,e);return;}
                if(phase%40==0 && e instanceof ServerPlayer player && player.isShiftKeyDown() && distanceToSqr(player)<9 && branch(w,home))
                    Wildlife.award(player,"still_leaf");
            }
        }
    }
}
