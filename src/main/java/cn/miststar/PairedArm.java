package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class PairedArm extends PathfinderMob implements Specimen.Animated,HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return meal; }

    static final String ID="paired_arm_primate",DROP=ID+"_gray_hair";
    static final float WIDTH=.92f,HEIGHT=.932f;
    private static final ResourceLocation WOOD=ResourceLocation.parse("miststar:moonlight_forest");
    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(PairedArm.class,EntityDataSerializers.INT);
    private BlockPos hold,next;
    private Vec3 avoid;
    private int alarm,rest,meal,warning;
    private Player trespasser;
    private float bearing;
    private BlockPos prior;
    PairedArm(EntityType<? extends PairedArm> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(STEP,-3);}
    int motion(){return entityData.get(STEP);}
    private void motion(int value){entityData.set(STEP,value);}
    void preview(int form){motion(form==1?5:form==2?-2:form==3?-3:-1);}
    @Override public void previewTick(int tick){motion(Math.floorMod(tick/2,11));}
    boolean hanging(){return motion()!=-3;}
    @Override public boolean isPushable(){return !hanging();}
    @Override protected void pushEntities(){if(!hanging())super.pushEntities();}
    @Override protected PathNavigation createNavigation(Level w){return new WallClimberNavigation(this,w);}
    @Override public boolean onClimbable(){
        return super.onClimbable() || (!hanging() && horizontalCollision && level().isDay()
                && BlockPos.findClosestMatch(blockPosition(),1,1,q->level().getBlockState(q).is(BlockTags.LOGS)).isPresent());
    }
    @Override public boolean causeFallDamage(float d,float factor,DamageSource s){return super.causeFallDamage(Math.max(0,d-4),factor,s);}
    @Override public int getMaxSpawnClusterSize(){return 7;}
    static Vec3 perch(BlockPos b){return Vec3.atBottomCenterOf(b).add(0,-HEIGHT,0);}
    static boolean grip(LevelReader w,BlockPos b){
        if(!w.hasChunkAt(b) || w.isOutsideBuildHeight(b) || !w.getWorldBorder().isWithinBounds(b))return false;
        var s=w.getBlockState(b);
        return (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) && w.getFluidState(b.below()).isEmpty()
                && w.noCollision(EntityDimensions.scalable(WIDTH,HEIGHT).makeBoundingBox(perch(b)));
    }
    static BlockPos branch(ServerLevelAccessor w,BlockPos p,boolean admin){
        int limit=admin?1:5;
        if(grip(w,p.above()) && w.getEntitiesOfClass(PairedArm.class,new AABB(p).deflate(.07),Entity::isAlive).isEmpty())return p.above();
        for(int dy=1;dy>=-limit;dy--)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            var b=p.offset(x,dy,z);
            if(grip(w,b) && w.getEntitiesOfClass(PairedArm.class,new AABB(b.below()).deflate(.07),Entity::isAlive).isEmpty())return b;
        }
        return null;
    }
    static boolean habitat(EntityType<PairedArm> t,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p))return false;
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
            return w.getBiome(p).is(WOOD) && w.getEntitiesOfClass(PairedArm.class,new AABB(p).inflate(22),Entity::isAlive).size()<7
                    && branch(w,p,false)!=null;
        return true;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
            return w instanceof ServerLevelAccessor server && habitat(Wildlife.PAIRED_ARM.get(),server,reason,blockPosition(),random);
        return super.checkSpawnRules(w,reason);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData group){
        var b=reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION?branch(w,blockPosition(),false):
                grip(w,blockPosition().above())?blockPosition().above():null;
        if(b!=null)attach(b);
        return super.finalizeSpawn(w,d,reason,group);
    }
    private Vec3 gripPoint(BlockPos branch) {
        return Vec3.atBottomCenterOf(branch).add(0,-getBbHeight(),0);
    }
    private boolean naturalScale() {
        return Math.abs(getScale()-(Husbandry.isYoung(this)?Husbandry.SMALL:1))<.001;
    }
    void attach(BlockPos b){
        hold=b.immutable();next=null;motion(-1);setNoGravity(true);getNavigation().stop();
        setPos(gripPoint(hold));setDeltaMovement(Vec3.ZERO);fallDistance=0;
    }
    private void drop(){
        hold=next=null;motion(-3);setNoGravity(false);trespasser=null;warning=0;
    }
    boolean reachable(BlockPos b){
        if(hold==null || hold.distManhattan(b)!=1 || hold.getY()!=b.getY() || !grip(level(),b))return false;
        return level().noCollision(this,getBoundingBox().expandTowards(gripPoint(b).subtract(position())))
                && level().getEntitiesOfClass(PairedArm.class,new AABB(b.below()).deflate(.07),e->e!=this && e.isAlive()).isEmpty() && level().getEntitiesOfClass(PairedArm.class,new AABB(b).inflate(2),e->e!=this && b.equals(e.next)).isEmpty();
    }
    boolean swing(BlockPos b){
        if(!reachable(b) || next!=null)return false;
        Vec3 delta=gripPoint(b).subtract(gripPoint(hold));
        bearing=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        next=b.immutable();motion(0);return true;
    }
    void advance(){
        if(next==null)return;
        if(!grip(level(),hold)){drop();return;}
        if(!grip(level(),next) || !level().noCollision(this,getBoundingBox().expandTowards(gripPoint(next).subtract(position())))){
            if(grip(level(),hold) && level().noCollision(this,getBoundingBox().expandTowards(gripPoint(hold).subtract(position()))))attach(hold);
            else drop();
            return;
        }
        int step=motion()+1;
        setYRot(bearing);setYBodyRot(bearing);setYHeadRot(bearing);
        if(step>10){prior=hold;attach(next);rest=alarm>0?1:random.nextInt(9)+1;return;}
        setPos(gripPoint(hold).lerp(gripPoint(next),step*.1));motion(step);
    }
    private void flee(ServerLevel w,Vec3 from){
        for(var friend:w.getEntitiesOfClass(PairedArm.class,getBoundingBox().inflate(13),Entity::isAlive)){
            friend.alarm=120;friend.avoid=from;friend.warning=0;friend.trespasser=null;friend.rest=0;
            if(friend.motion()==-2)friend.motion(-1);
        }
    }
    @Override public boolean hurt(DamageSource s,float amount){
        if(!super.hurt(s,amount))return false;
        if(level() instanceof ServerLevel w)flee(w,s.getSourcePosition()==null?position():s.getSourcePosition());
        return true;
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        ItemStack stack=p.getItemInHand(hand);
        if (meal>0 && stack.is(Wildlife.get(HollowVine.FRUIT))) HarvestAnimal.waiting(p,meal,"message.miststar.harvest.animal.arm");
        if(stack.is(Wildlife.get(HollowVine.FRUIT)) && !Husbandry.isYoung(this) && meal<=0 && alarm<=0 && level().isDay()){
            if(level() instanceof ServerLevel w){
                stack.consume(1,p);meal=HarvestAnimal.GRAY_HAIR.duration(random);heal(2);
                playSound(SoundEvents.GENERIC_EAT,.58f,1.2f);
                spawnAtLocation(Wildlife.get(DROP));
                flee(w,p.position());
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(p,hand);
    }
    boolean intruder(Player p){
        return p.level()==level() && p.isAlive() && p.getY()>=getY()-1.32 && Math.abs(p.getY()-getY())<1.65
                && !p.isSpectator() && !p.isCreative() && !p.isShiftKeyDown() && !p.isHolding(Wildlife.get(HollowVine.FRUIT)) && !p.isHolding(Husbandry::fruit)
                && level().getDifficulty()!=Difficulty.PEACEFUL && canAttack(p) && hasLineOfSight(p);
    }
    static boolean edible(Mob m){
        return m instanceof GlowdanceInsect && m.removeWhenFarAway(256) && m.isAlive() && !m.hasCustomName() && !m.isPersistenceRequired()
                && !m.isLeashed() && !m.isPassenger() && !m.isVehicle() && !m.isBaby() && !m.isNoAi()
                && m.getTeam()==null && m.getTags().isEmpty() && !m.isInvulnerable();
    }
    private void territory(ServerLevel w){
        if(warning>0){
            if(trespasser==null || !intruder(trespasser) || distanceToSqr(trespasser)>9){warning=0;motion(-1);trespasser=null;return;}
            var d=trespasser.position().subtract(position());
            float a=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
            setYRot(a);setYBodyRot(a);setYHeadRot(a);
            if(--warning==0){
                if(distanceToSqr(trespasser)<2.56)trespasser.hurt(damageSources().mobAttack(this),2);
                flee(w,trespasser.position());
            }
            return;
        }
        if(alarm==0 && tickCount%8==0){
            var p=w.getNearestPlayer(getX(),getY(),getZ(),2.5,e->e instanceof Player u && intruder(u));
            if(p!=null){
                playSound(SoundEvents.PARROT_HURT,.52f,1.37f);
                if(p.getArmorValue()>=12 || p.isBlocking()){flee(w,p.position());return;}
                trespasser=p;warning=16;motion(-2);return;
            }
        }
        if(meal==0 && alarm==0 && tickCount%11==0){
            for(var insect:w.getEntitiesOfClass(GlowdanceInsect.class,getBoundingBox().inflate(.8),PairedArm::edible)){
                if(!hasLineOfSight(insect) || !canAttack(insect) || distanceToSqr(insect)>1.15)continue;
                if(insect.hurt(damageSources().mobAttack(this),3)){meal=600;heal(1);}
                return;
            }
        }
        if(rest>0){rest--;return;}
        BlockPos best=null;double score=Double.NEGATIVE_INFINITY;
        for(var dir:Direction.Plane.HORIZONTAL){
            var q=hold.relative(dir);
            if(!reachable(q))continue;
            double s=random.nextDouble()-(q.equals(prior)?.85:0);
            if(alarm>0 && avoid!=null)s+=gripPoint(q).distanceToSqr(avoid);
            if(s>score){best=q;score=s;}
        }
        if(best!=null)swing(best);else rest=40;
    }
    @Override public void travel(Vec3 input){
        if(hanging() && !isPassenger()){
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        super.travel(input);
    }
    @Override public void aiStep(){
        if(hanging())setDeltaMovement(Vec3.ZERO);
        super.aiStep();
        if(!(level() instanceof ServerLevel w) || isNoAi() || !isAlive())return;
        if(meal>0)meal--;
        if(alarm>0)alarm--;
        if(hold!=null && (!grip(w,hold) || isLeashed() || isPassenger() || !naturalScale())){drop();return;}
        if(hold!=null && next==null && distanceToSqr(gripPoint(hold))>.005){drop();return;}
        if(hold!=null){
            setDeltaMovement(Vec3.ZERO);fallDistance=0;
            if(!w.isDay()){
                if(next!=null)advance();
                warning=0;trespasser=null;if(next==null)motion(-1);return;
            }
            if(next!=null)advance();else territory(w);
        }else if(w.isDay() && !isLeashed() && !isPassenger() && naturalScale()){
            var above=blockPosition().above();
            if(grip(w,above) && distanceToSqr(gripPoint(above))<.58 && w.noCollision(this,getBoundingBox().expandTowards(gripPoint(above).subtract(position())))){attach(above);return;}
            if(tickCount%45==0){
                var b=BlockPos.findClosestMatch(blockPosition(),5,4,q->grip(w,q));
                if(b.isPresent()){
                    var goal=gripPoint(b.get());
                    getNavigation().moveTo(goal.x,goal.y,goal.z,.88);
                }
            }
        }else getNavigation().stop();
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("Meal",meal);t.putInt("Alarm",alarm);
        if(hold!=null)t.putLong("Hold",(next!=null && motion()>=5?next:hold).asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);meal=Mth.clamp(t.getInt("Meal"),0,HarvestAnimal.GRAY_HAIR.max);alarm=Mth.clamp(t.getInt("Alarm"),0,120);
        if(t.contains("Hold")){
            // 属性已从存档恢复，挂回树枝前先按幼体高度更新碰撞箱
            refreshDimensions();
            attach(BlockPos.of(t.getLong("Hold")));
        }else drop();
    }
}
