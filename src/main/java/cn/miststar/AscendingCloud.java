package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class AscendingCloud extends FlyingMob implements FlyingAnimal {
    static final String ID="ascending_cloud",DROP=ID+"_tendril";
    static final float WIDTH=6.9375f,HEIGHT=3.875f;
    static DeferredHolder<EntityType<?>, EntityType<AscendingCloud>> TYPE;
    private static final EntityDataAccessor<Boolean> REVERSE=SynchedEntityData.defineId(AscendingCloud.class,EntityDataSerializers.BOOLEAN);
    private int reverse,cooldown,form;
    private boolean wild;
    private float jaw,oldJaw;
    private Vec3 course=Vec3.ZERO;
    static void register(){
        TYPE=Wildlife.animal(ID,AscendingCloud::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,38).add(Attributes.MOVEMENT_SPEED,.065).add(Attributes.KNOCKBACK_RESISTANCE,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    AscendingCloud(EntityType<? extends AscendingCloud> type,Level w){
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(REVERSE,false);
    }
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return wild && distance>160*160;}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        if(wild)tag.putBoolean("Wild",true);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        wild=tag.getBoolean("Wild");
    }
    @Override protected void pushEntities(){}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isFlying(){return true;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<196*196;}
    void preview(int pose){if(!isAddedToLevel())form=pose;}
    boolean cutaway(){return form==2;}
    boolean reversing(){return form==1 || entityData.get(REVERSE);}
    float seam(float partial){
        if(!isAddedToLevel())return form==2?1:form==1?0:.30f+.28f*Mth.sin((tickCount+partial)*.07f);
        return Mth.lerp(partial,oldJaw,jaw);
    }
    @Override public void tick(){
        super.tick();
        oldJaw=jaw;
        jaw=Mth.approach(jaw,!reversing() && (tickCount+getId())%180<50?1:0,.05f);
    }
    static boolean clear(LevelReader w,AABB box,Entity self){
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return !w.isOutsideBuildHeight(lo) && !w.isOutsideBuildHeight(hi) && w.getWorldBorder().isWithinBounds(lo)
                && w.getWorldBorder().isWithinBounds(hi) && w.hasChunksAt(lo.offset(-1,0,-1),hi.offset(1,0,1))
                && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static boolean habitat(EntityType<AscendingCloud> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r){
        if(!clear(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null))return false;
        if(why==MobSpawnType.COMMAND || why==MobSpawnType.SPAWN_EGG || why==MobSpawnType.DISPENSER)return true;
        int above=p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return (why==MobSpawnType.NATURAL || why==MobSpawnType.CHUNK_GENERATION)
                && PlanetEcology.nativeWorld(w.getLevel()) && above>=24
                && w.getEntitiesOfClass(AscendingCloud.class,new AABB(p).inflate(140),Entity::isAlive).isEmpty();
    }
    @SubscribeEvent public static void drift(PlayerTickEvent.Post event){
        var p=event.getEntity();
        if(!(p.level() instanceof ServerLevel w) || p.isSpectator() || p.tickCount%600!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !w.canSeeSky(p.blockPosition()))return;
        if(!w.getEntitiesOfClass(AscendingCloud.class,p.getBoundingBox().inflate(160),Entity::isAlive).isEmpty())return;
        var swallows=w.getEntitiesOfClass(SkyLife.class,p.getBoundingBox().inflate(96),
                s->s.getType()==Wildlife.CLOUD.get() && s.isAlive());
        if(w.random.nextInt(swallows.isEmpty()?6:2)!=0)return;
        BlockPos spot;
        int y;
        if(!swallows.isEmpty()){
            var cloud=swallows.get(w.random.nextInt(swallows.size()));
            float ang=w.random.nextFloat()*360;
            var off=Vec3.directionFromRotation(0,ang).scale(26+w.random.nextInt(14));
            spot=BlockPos.containing(cloud.position().add(off));
            y=(int)Math.round(cloud.getY()+w.random.nextInt(9)-4);
        }else{
            spot=p.blockPosition().offset(w.random.nextInt(81)-40,0,w.random.nextInt(81)-40);
            if(!w.hasChunkAt(spot))return;
            y=w.getHeight(Heightmap.Types.MOTION_BLOCKING,spot.getX(),spot.getZ())+34+w.random.nextInt(12);
        }
        var at=spot.atY(y);
        if(!habitat(TYPE.get(),w,MobSpawnType.NATURAL,at,w.random))return;
        var carrier=TYPE.get().create(w);
        if(carrier==null)return;
        carrier.moveTo(Vec3.atBottomCenterOf(at),w.random.nextFloat()*360,0);
        carrier.wild=true;
        w.addFreshEntity(carrier);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return clear(w,getBoundingBox(),this);}
    boolean fly(Vec3 v){
        if(!clear(level(),getBoundingBox().expandTowards(v),this))return false;
        move(MoverType.SELF,v);
        return true;
    }
    static boolean inhale(SkyLife cloud,int cycle){
        return cloud.getType()==Wildlife.CLOUD.get() && cloud.isAlive() && !cloud.isNoAi() && !SkyLife.raining(cycle);
    }
    boolean withdraw(SkyLife cloud,int cycle){
        if(cooldown>0 || cloud.level()!=level() || !inhale(cloud,cycle))return false;
        var here=getBoundingBox().getCenter();
        Vec3 nearest=null;
        double best=18*18;
        for(int i=0;i<3;i++){
            var at=cloud.position().add(SkyLife.mouth(i),4*SkyLife.CLOUD_SCALE,-6*SkyLife.CLOUD_SCALE);
            double d=at.distanceToSqr(here);
            if(d<best){nearest=at;best=d;}
        }
        if(nearest==null)return false;
        var near=BlockPos.containing(here);
        var far=BlockPos.containing(nearest);
        if(!level().hasChunksAt(new BlockPos(Math.min(near.getX(),far.getX()),Math.min(near.getY(),far.getY()),Math.min(near.getZ(),far.getZ())),
                new BlockPos(Math.max(near.getX(),far.getX()),Math.max(near.getY(),far.getY()),Math.max(near.getZ(),far.getZ()))))return false;
        if(level().clip(new ClipContext(here,nearest,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)return false;
        var away=here.subtract(nearest);
        if(away.horizontalDistanceSqr()<.01)away=new Vec3(0,.1,-1);
        var v=away.normalize().scale(.47);
        if(!clear(level(),getBoundingBox().expandTowards(v),this))return false;
        course=v;
        reverse=27;
        cooldown=140;
        entityData.set(REVERSE,true);
        playSound(SoundEvents.BREEZE_INHALE,.8f,.66f);
        return true;
    }
    private void aim(Vec3 v){
        if(v.horizontalDistanceSqr()<.000001)return;
        float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
    }
    private LanxingNpc passenger(){
        return getFirstPassenger() instanceof LanxingNpc npc && SeaAngler.is(npc)?npc:null;
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider,EntityDimensions size,float scale){
        // 坐在云首的额部，钓线从前沿垂下
        if(rider instanceof LanxingNpc npc && SeaAngler.is(npc))
            return Vec3.directionFromRotation(0,getYRot()).scale(2.33*scale).add(0,2.69*scale,0);
        return super.getPassengerAttachmentPoint(rider,size,scale);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        var npc=passenger();
        if(npc!=null && !player.isShiftKeyDown())return npc.mobInteract(player,hand);
        return super.mobInteract(player,hand);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        var npc=passenger();
        boolean hit=super.hurt(source,amount);
        if(hit && npc!=null && level() instanceof ServerLevel && source.getEntity() instanceof Player player)
            SeaAngler.attacked(npc,player);
        return hit;
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if(passenger()!=null){
            fly(new Vec3(0,.007*Math.sin(tickCount*.08),0));
            return;
        }
        // 失去乘员后返回高空，乘员与载具同时结束巡旅时走原有清理流程
        if(getPersistentData().hasUUID(SeaAnglerSpawn.OWNER)){
            wild=true;
            if(getY()<w.getSeaLevel()+32 && fly(new Vec3(0,.18,0)))return;
            getPersistentData().remove(SeaAnglerSpawn.OWNER);
        }
        if(cooldown>0)cooldown--;
        if(reverse==0 && cooldown==0 && tickCount%10==0){
            for(var cloud:w.getEntitiesOfClass(SkyLife.class,getBoundingBox().inflate(52,32,40),
                    c->c.getType()==Wildlife.CLOUD.get() && c.isAlive())){
                if(withdraw(cloud,cloud.cycle(SkyLife.CLOUD_PERIOD)))break;
            }
        }
        if(reverse>0){
            aim(course.reverse());
            boolean moved=fly(course);
            if(moved && reverse%3==0){
                var nozzle=getBoundingBox().getCenter().subtract(course.normalize().scale(3.3)).add(0,-.23,0);
                if(w.hasChunkAt(BlockPos.containing(nozzle)))w.sendParticles(ParticleTypes.CLOUD,nozzle.x,nozzle.y,nozzle.z,
                        0,-course.x,-course.y,-course.z,.42);
            }
            if(--reverse<=0 || !moved){
                reverse=0;
                entityData.set(REVERSE,false);
                course=course.yRot(1.17f).multiply(1,0,1).normalize().scale(.065);
            }
            return;
        }
        if(course.horizontalDistanceSqr()<.0001)course=Vec3.directionFromRotation(0,getYRot()).scale(.065);
        if(tickCount%120==0)course=course.yRot(.32f);
        var v=course.add(0,.028*Math.sin((tickCount+getId())*.021),0);
        aim(v);
        if(!fly(v)){
            course=course.yRot(1.28f);
            if(!fly(course))fly(new Vec3(0,.06,0));
        }
    }
}
