package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
public final class LivingFlyingDisc extends FlyingMob {
    static final String ID="living_flying_disc",DROP=ID+"_membrane";
    static final float WIDTH=.8125f,HEIGHT=.3125f,LIFT=.17f;
    static DeferredHolder<EntityType<?>, EntityType<LivingFlyingDisc>> TYPE;
    private Vec3 course=Vec3.ZERO;
    private int turn,brake,escape;
    private boolean whistling;

    static void register(){
        TYPE=Wildlife.animal(ID,LivingFlyingDisc::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.35));
        Wildlife.item(DROP,Membrane::new);
    }
    LivingFlyingDisc(EntityType<? extends LivingFlyingDisc> type,Level w){
        super(type,w);
        setNoGravity(true);
    }
    @Override public boolean removeWhenFarAway(double distance){return true;}
    @Override public int getMaxSpawnClusterSize(){return 3;}

    static boolean habitat(EntityType<LivingFlyingDisc> t,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || w.isOutsideBuildHeight(p) || !w.isEmptyBlock(p)
                || !w.noCollision(t.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5)))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        int above=p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return PlanetEcology.nativeWorld(w.getLevel()) && above>=6 && above<=24 && w.canSeeSky(p)
                && w.getEntitiesOfClass(LivingFlyingDisc.class,new AABB(p).inflate(72),Entity::isAlive).size()<3;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @SubscribeEvent public static void passage(PlayerTickEvent.Post event){
        var player=event.getEntity();
        if(!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%420!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.random.nextInt(4)!=0 || !w.canSeeSky(player.blockPosition()))return;
        if(!w.getEntitiesOfClass(LivingFlyingDisc.class,player.getBoundingBox().inflate(80),Entity::isAlive).isEmpty())return;
        float yaw=w.random.nextFloat()*360;
        Vec3 axis=Vec3.directionFromRotation(0,yaw);
        Vec3 start=player.position().subtract(axis.scale(33));
        var heading=Vec3.directionFromRotation(0,yaw+w.random.nextFloat()*42-21);
        int count=2+w.random.nextInt(2);
        for(int i=0;i<count;i++){
            var spot=BlockPos.containing(start.subtract(axis.scale(i*3)));
            if(!w.hasChunkAt(spot) || !w.getWorldBorder().isWithinBounds(spot))continue;
            var p=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,spot).above(7+w.random.nextInt(5));
            if(!habitat(TYPE.get(),w,MobSpawnType.NATURAL,p,w.random)
                    || w.hasNearbyAlivePlayer(p.getX()+.5,p.getY(),p.getZ()+.5,24))continue;
            var disc=TYPE.get().create(w);
            disc.moveTo(Vec3.atBottomCenterOf(p));
            disc.course=heading;
            disc.turn=145;
            w.addFreshEntity(disc);
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putDouble("CourseX",course.x);
        tag.putDouble("CourseZ",course.z);
        tag.putInt("Turn",turn);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        course=new Vec3(tag.getDouble("CourseX"),0,tag.getDouble("CourseZ")).normalize();
        turn=tag.getInt("Turn");
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        var from=source.getSourcePosition();
        if(from!=null)breakAway(position().subtract(from));
        return true;
    }
    void breakAway(Vec3 away){
        var v=away.multiply(1,0,1);
        if(v.lengthSqr()>.01)course=v.normalize();
        escape=26;
        turn=76;
        brake=0;
    }
    boolean escaping(){return escape>0;}
    boolean whistling(){return whistling;}
    boolean skimming(){
        return !isPersistenceRequired() && !hasCustomName() && !isLeashed() && !isInWater()
                && !onGround() && level().isWaterAt(blockPosition().below());
    }

    // 回声只采样前方的实物表面，不绕开飞鸟，也不检索水下猎手
    private boolean open(Vec3 v){
        var box=getBoundingBox().expandTowards(v);
        return level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && !level().getBlockCollisions(this,box).iterator().hasNext();
    }
    @Override public void travel(Vec3 input){
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if(!(level() instanceof ServerLevel w) || !isEffectiveAi())return;
        if(course.lengthSqr()<.01)course=Vec3.directionFromRotation(0,getYRot());
        if(escape>0)escape--;
        if(brake>0)brake--;
        if(--turn<=0){
            course=course.yRot((random.nextFloat()-.5f)*1.8f);
            turn=88+random.nextInt(76);
            brake=9;
        }
        if(horizontalCollision || !open(course.scale(2.1))){
            var side=course.yRot((getId()%2==0?1:-1)*Mth.HALF_PI);
            course=open(side.scale(2))?side:open(side.scale(-2))?side.reverse():course.reverse();
            brake=8;
        }
        var p=BlockPos.containing(position().add(course.scale(4)));
        if(!w.hasChunkAt(p))p=blockPosition();
        int top=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        double target=Math.min(w.getMaxBuildHeight()-2,top+8+1.8*Math.sin((tickCount+getId())*.039));
        double climb=onGround() || isInWater()?.30:Mth.clamp((target-getY())*.075+(escaping()?.12:0),-.24,.27);
        Vec3 desired=course.scale(brake>0?.076:escaping()?.82:.62).add(0,climb,0);
        if(isLeashed() && getLeashHolder()!=null)desired=getLeashHolder().position().add(0,2,0).subtract(position()).scale(.085);
        fly(getDeltaMovement().lerp(desired,brake>0?.54:.32));
    }
    void fly(Vec3 motion){
        Vec3 origin=position();
        if(!level().hasChunkAt(BlockPos.containing(origin.add(motion))))motion=Vec3.ZERO;
        setDeltaMovement(motion);
        move(MoverType.SELF,motion);
        var actual=position().subtract(origin);
        if(actual.horizontalDistanceSqr()>.0001){
            setYRot((float)Math.toDegrees(Math.atan2(-actual.x,actual.z)));
            setYHeadRot(getYRot());
            setYBodyRot(getYRot());
        }
        setXRot((float)Mth.clamp(-actual.y*32,-9,9));
        boolean wasFast=whistling;
        whistling=actual.horizontalDistanceSqr()>=.16 && !isInWater() && !isSilent();
        if(!whistling)return;
        if(!wasFast || (tickCount+getId())%14==0)playSound(SoundEvents.NOTE_BLOCK_FLUTE.value(),.65f,1.94f);
        if(!wasFast || (tickCount+getId())%5==0)pulse();
    }
    private void pulse(){
        for(var e:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(5),
                e->e.isAlive() && !(e instanceof LivingFlyingDisc) && (e instanceof Mob || e instanceof Player)
                        && !e.isSpectator() && !e.isInWater())){
            if(distanceToSqr(e)>25 || !hasLineOfSight(e))continue;
            if(e instanceof Player p && (p.isCreative() || Membrane.protectedFromWhistle(p)))continue;
            boolean resistant=e.getType()==Wildlife.AUK.get() || e.getType()==Wildlife.LEAF.get();
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,resistant?8:34,resistant?0:2,false,false,true));
            if(!resistant)e.addEffect(new MobEffectInstance(MobEffects.CONFUSION,74,0,false,false,true));
        }
    }
    static final class Membrane extends Item {
        Membrane(){super(new Item.Properties());}
        static boolean protectedFromWhistle(Player p){return p.getCooldowns().isOnCooldown(Wildlife.get(DROP));}
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand){
            var stack=p.getItemInHand(hand);
            if(!w.isClientSide){
                p.getCooldowns().addCooldown(this,300);
                stack.consume(1,p);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
