package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

@net.neoforged.fml.common.EventBusSubscriber(modid="miststar")
public final class Dragonbird extends FlyingMob {
    static final String ID="crimson_ring_dragonbird",DROP=ID+"_feather";
    static final float WIDTH=.9375f,HEIGHT=.9375f;
    static DeferredHolder<EntityType<?>, EntityType<Dragonbird>> TYPE;
    private static final ResourceLocation SEA=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final ResourceLocation PLAIN=ResourceLocation.parse("miststar:prairie");
    private static final EntityDataAccessor<Boolean> OPEN=SynchedEntityData.defineId(Dragonbird.class,EntityDataSerializers.BOOLEAN);
    private int alarm,guard,rest,roam,depart;
    private boolean visitor,day=true,dark;
    private Vec3 aim,center;
    private LivingEntity prey;
    private float last,spread;
    static void register(){
        TYPE=Wildlife.animal(ID,Dragonbird::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,15).add(Attributes.MOVEMENT_SPEED,.31));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Dragonbird(EntityType<? extends Dragonbird> type,Level w){super(type,w);setNoGravity(true);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(OPEN,false);
    }
    @Override public void tick(){
        super.tick();
        last=spread;
        spread=Mth.approach(spread,entityData.get(OPEN)?1:0,.18f);
    }
    float spread(float partial){return Mth.lerp(partial,last,spread);}
    @Override public int getMaxSpawnClusterSize(){return 5;}
    @Override public boolean removeWhenFarAway(double d){return true;}
    static boolean season(long time){return Math.floorMod(Math.floorDiv(time,24000L),8L)<2;}
    static boolean coastal(LevelReader w,BlockPos p){
        boolean sea=w.getBiome(p).is(SEA);
        if(!sea && !w.getBiome(p).is(PLAIN))return false;
        for(var dir:Direction.Plane.HORIZONTAL) for(int n=8;n<=48;n+=8){
            var q=p.relative(dir,n).atY(w.getSeaLevel());
            if(!w.hasChunkAt(q))break;
            if(w.getBiome(q).is(sea?PLAIN:SEA))return true;
        }
        return false;
    }
    static boolean wildFish(Baitfish f){
        return f.isAlive() && f.isInWater() && !f.fromBucket() && !f.hasCustomName()
                && !f.isPersistenceRequired() && !f.isPassenger() && !f.isLeashed();
    }
    static boolean habitat(EntityType<Dragonbird> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if(!w.hasChunkAt(p) || !w.noCollision(box) || w.containsAnyLiquid(box))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        if(!w.getLevel().isDay() || !w.canSeeSky(p) || w.getRawBrightness(p,0)<9)return false;
        int surface=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        if(p.getY()<surface || p.getY()>surface+16)return false;
        var b=w.getBiome(p);
        // 龙火山岛是迁徙季的停歇地，沿海觅食仍需附近的野生饵鱼群
        if(!b.is(Habitat.GROVE) && !b.is(Habitat.BARRENS)){
            if(!season(w.getLevel().getDayTime()))return false;
            if(!b.is(DragonVolcano.BIOME) && (!coastal(w,p)
                    || w.getEntitiesOfClass(Baitfish.class,new AABB(p).inflate(32),Dragonbird::wildFish).size()<3))return false;
        }
        return w.getEntitiesOfClass(Dragonbird.class,new AABB(p).inflate(30),Entity::isAlive).size()<6;
    }
    // Seasonal visitors join loaded baitfish shoals, without searching unloaded coastline.
    @net.neoforged.bus.api.SubscribeEvent
    public static void run(PlayerTickEvent.Post event){
        var player=event.getEntity();
        if(!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%600!=0
                || !PlanetEcology.nativeWorld(w) || !season(w.getDayTime()) || !w.isDay()
                || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING))return;
        var area=player.getBoundingBox().inflate(60,30,60);
        if(!w.getEntitiesOfClass(Dragonbird.class,area.inflate(24),Entity::isAlive).isEmpty())return;
        var shoal=w.getEntitiesOfClass(Baitfish.class,area,Dragonbird::wildFish);
        if(shoal.size()<3)return;
        for(int i=0;i<Math.min(shoal.size(),4);i++){
            var at=shoal.get(i).blockPosition().atY(w.getSeaLevel()+5);
            if(!w.getBiome(at).is(SEA) || !coastal(w,at) || !w.canSeeSky(at) || LocalWeather.at(w,at).obscure())continue;
            if(w.getNearestPlayer(at.getX(),at.getY(),at.getZ(),25,false)!=null)continue;
            if(w.getEntitiesOfClass(Baitfish.class,new AABB(at).inflate(14),Dragonbird::wildFish).size()<3)continue;
            var flock=new java.util.ArrayList<Dragonbird>();
            for(int k=-1;k<=1;k++){
                var q=at.offset(k*2,Math.abs(k),k);
                if(!w.hasChunkAt(q) || !w.isEmptyBlock(q))continue;
                var bird=TYPE.get().create(w);
                bird.moveTo(q,0,0);
                if(w.noCollision(bird)){bird.visitor=true;flock.add(bird);}
            }
            if(flock.size()>=2){flock.forEach(w::addFreshEntity);return;}
        }
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData data){
        var group=super.finalizeSpawn(w,d,reason,data);
        var biome=w.getBiome(blockPosition());
        visitor=(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                && (biome.is(SEA) || biome.is(PLAIN) || biome.is(DragonVolcano.BIOME));
        return group;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){super.addAdditionalSaveData(tag);tag.putBoolean("CoastalVisitor",visitor);}
    @Override public void readAdditionalSaveData(CompoundTag tag){super.readAdditionalSaveData(tag);visitor=tag.getBoolean("CoastalVisitor");}
    private boolean foe(LivingEntity e){
        return e!=null && e.isAlive() && e.level()==level() && !e.isSpectator() && !(e instanceof Dragonbird)
                && !isAlliedTo(e) && distanceToSqr(e)<32*32
                && (!(e instanceof Player p) || !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(!level().isClientSide && source.getEntity() instanceof LivingEntity e && foe(e)){
            for(var bird:level().getEntitiesOfClass(Dragonbird.class,getBoundingBox().inflate(18),
                    b->b.isAlive() && b.foe(e) && (b==this || b.hasLineOfSight(this)))){
                bird.setTarget(e);
                bird.alarm=180;
                bird.prey=null;
                bird.guard=6;
            }
        }
        return true;
    }
    private boolean edible(LivingEntity e){
        if(!(e instanceof Mob m) || !m.isAlive() || m.level()!=level() || m.hasCustomName() || m.isPassenger()
                || m.isLeashed() || m.isPersistenceRequired() || distanceToSqr(m)>18*18)return false;
        if(visitor)return e instanceof Baitfish f && wildFish(f) && !level().isWaterAt(f.blockPosition().above());
        return e instanceof RotorwingGnat || e instanceof Drumwing;
    }
    private void hunt(ServerLevel w){
        if(!w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || dark || rest>0){prey=null;return;}
        if(prey!=null && !edible(prey))prey=null;
        if(prey==null && (tickCount+getId())%36==0){
            prey=AiSearch.first(w,LivingEntity.class,getBoundingBox().inflate(14),e->edible(e) && hasLineOfSight(e));
        }
        if(prey!=null){
            aim=prey.position().add(0,visitor?.48:0,0);
            if(distanceToSqr(prey)<1.44 && hasLineOfSight(prey)){
                var meal=prey;
                meal.hurt(damageSources().mobAttack(this),4);
                if(!meal.isAlive()){
                    heal(2);
                    if(visitor)for(var player:w.players())if(!player.isSpectator() && player.distanceToSqr(this)<24*24 && player.hasLineOfSight(this))
                        Wildlife.award(player,"red_tide");
                }
                rest=600;
                prey=null;
            }
        }
    }
    private void strike(LivingEntity e){
        double t=(level().getGameTime()+getId()*7L)*.17;
        int cycle=Math.floorMod(tickCount+getId()*7,38);
        double r=cycle<12?.32:2.4;
        aim=e.position().add(Math.cos(t)*r,cycle<12?e.getBbHeight()*.57:1.5+.8*Math.sin(t*.5)+getId()%3,Math.sin(t)*r);
        if(guard==0 && (!dark || distanceToSqr(e)<1.8) && distanceToSqr(e.getBoundingBox().getCenter())<2.6 && hasLineOfSight(e)){
            e.hurt(damageSources().mobAttack(this),5);
            guard=28;
        }
    }
    private void roost(ServerLevel w){
        if(aim!=null && (onGround() || (tickCount+getId())%40!=0))return;
        if(onGround() && !isInWater()){aim=position();return;}
        BlockPos best=null;
        for(int i=0;i<8;i++){
            var p=blockPosition().offset(random.nextInt(13)-6,0,random.nextInt(13)-6);
            if(!w.hasChunkAt(p))continue;
            var q=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,p);
            if(Math.abs(getY()-q.getY())>24 || !w.isEmptyBlock(q) || !w.getFluidState(q.below()).isEmpty())continue;
            if(w.getBlockState(q.below()).is(BlockTags.LEAVES)){best=q;break;}
            if(best==null)best=q;
        }
        aim=best==null?position():Vec3.atBottomCenterOf(best);
    }
    private void orbit(ServerLevel w){
        if(center==null || --roam<=0 || horizontalCollision || distanceToSqr(center)>24*24){
            center=null;
            var other=AiSearch.first(w,Dragonbird.class,getBoundingBox().inflate(20),
                    b->b.isAlive() && b.getId()<getId() && b.center!=null && distanceToSqr(b.center)<18*18);
            if(other!=null)center=other.center;
            if(center==null){
                int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ());
                center=new Vec3(getX(),Math.clamp(h+(visitor?2:4),getY()-9,getY()+9),getZ());
            }
            roam=160+random.nextInt(100);
        }
        double t=(w.getGameTime()+getId()*43L)*.044;
        aim=center.add(5*Math.sin(t),.75*Math.cos(t*2)+getId()%3,5*Math.cos(t));
        if(!visitor && Math.floorMod(w.getGameTime()+getId()*17,480)<92){
            var p=BlockPos.containing(aim);
            if(w.hasChunkAt(p)){
                var surface=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,p);
                if(Math.abs(surface.getY()-getY())<10 && w.getFluidState(surface.below()).isEmpty())
                    aim=new Vec3(aim.x,surface.getY()-.03,aim.z);
            }
        }
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if(guard>0)guard--;
        if(rest>0)rest--;
        if(tickCount<=1 || (tickCount+getId())%20==0){
            var lit=w.isDay();
            if(lit!=day)aim=null;
            day=lit;
            dark=!day || w.getRawBrightness(blockPosition(),w.getSkyDarken())<6 || LocalWeather.at(w,blockPosition()).obscure();
        }
        if(alarm>0)alarm--;
        if(DiveCombat.active(this))return;
        boolean hunting=getTarget()!=null && DayNightEcology.active(level()) && (getTarget() instanceof Player p
                ?MiststarAggro.eligible(this,p):getTarget().hasEffect(HookedVine.roots()));
        if(hunting && !isInWater())return;
        if(alarm==0 && !hunting || !foe(getTarget()))setTarget(null);
        if(getTarget()!=null && (hunting || !dark || distanceToSqr(getTarget())<9)){strike(getTarget());return;}
        if(!day){
            prey=null;
            roost(w);
            return;
        }
        if(visitor && !season(w.getDayTime()) && !hasCustomName() && !isPersistenceRequired() && !isLeashed() && !isPassenger()){
            aim=position().add(2,1,3);
            if(++depart>=160 && w.getNearestPlayer(this,48)==null)discard();
            return;
        }
        depart=0;
        hunt(w);
        if(prey==null)orbit(w);
    }
    void flyTo(Vec3 goal){aim=goal;}
    @Override public void travel(Vec3 input){
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if(!isEffectiveAi())return;
        if(DiveCombat.travel(this)){
            entityData.set(OPEN,!DiveCombat.stunned(this) && level().noCollision(this,getBoundingBox().inflate(1.43,.005,1.43)));
            return;
        }
        var d=isInWater()?new Vec3(0,.22,0):aim==null?Vec3.ZERO:aim.subtract(position());
        double speed=getTarget()!=null?.42:prey!=null?.39:.275;
        if(d.lengthSqr()>speed*speed)d=d.normalize().scale(speed);
        var vel=getDeltaMovement().lerp(d,.43);
        if(!level().hasChunkAt(BlockPos.containing(position().add(vel.scale(4)))))vel=Vec3.ZERO;
        if(vel.horizontalDistanceSqr()>.0001){
            setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-vel.x,vel.z)),29));
            yHeadRot=yBodyRot=getYRot();
        }
        if((tickCount+getId())%4==0){
            var box=getBoundingBox().inflate(1.43,.005,1.43);
            entityData.set(OPEN,(vel.y>.06 || level().noCollision(this,getBoundingBox().move(0,-.12,0)))
                    && level().noCollision(this,box));
        }
        setDeltaMovement(vel);
        move(MoverType.SELF,vel);
    }
}
