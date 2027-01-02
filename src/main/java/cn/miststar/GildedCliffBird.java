package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GildedCliffBird extends FlyingMob implements Specimen.Animated {
    static final String ID="gilded_cliff_bird",DROP=ID+"_feather";
    static final float WIDTH=.9375f,HEIGHT=.9375f;
    static DeferredHolder<EntityType<?>, EntityType<GildedCliffBird>> TYPE;
    private static final ResourceLocation GROVE=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final ResourceLocation DUNE=ResourceLocation.parse("miststar:qiumo_desert");
    private static final EntityDataAccessor<Boolean> OPEN=SynchedEntityData.defineId(GildedCliffBird.class,EntityDataSerializers.BOOLEAN);
    private int alarm,rest,patrol;
    private boolean hot,night,perched;
    private BlockPos ledge;
    private Vec3 dest;
    private Mob food;
    private float last,spread;
    static void register(){
        TYPE=Wildlife.animal(ID,GildedCliffBird::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH,18).add(Attributes.MOVEMENT_SPEED,.32));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    GildedCliffBird(EntityType<? extends GildedCliffBird> type,Level w){
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(OPEN,true);
    }
    void preview(int form){entityData.set(OPEN,form==0);last=spread=form==0?1:0;}
    @Override public void previewTick(int tick){
        boolean open=(tick/72)%2==0;
        entityData.set(OPEN,open);
        last=spread;spread=Specimen.approach(spread,open?1:0,.14f);
    }
    boolean open(){return entityData.get(OPEN);}
    float spread(float partial){return Mth.lerp(partial,last,spread);}
    @Override public void aiStep(){
        super.aiStep();last=spread;
        spread=Mth.clamp(spread+(open()?.15f:-.25f),0,1);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("ForageRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);rest=Mth.clamp(t.getInt("ForageRest"),0,1800);
    }
    @Override public int getMaxSpawnClusterSize(){return 3;}
    static boolean habitat(EntityType<GildedCliffBird> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.isEmptyBlock(p))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        if(!w.canSeeSky(p) || !w.getLevel().isDay())return false;
        var biome=w.getBiome(p);
        if(!biome.is(GROVE)){
            if(!biome.is(DUNE))return false;
            boolean edge=false;
            for(var side:Direction.Plane.HORIZONTAL){
                var sample=p.relative(side,8);
                if(w.hasChunkAt(sample) && Math.abs(w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,sample.getX(),sample.getZ())-p.getY())>=4){
                    edge=true;break;
                }
            }
            if(!edge)return false;
        }
        return w.getEntitiesOfClass(GildedCliffBird.class,new AABB(p).inflate(40),Entity::isAlive).size()<(biome.is(GROVE)?6:2);
    }
    static boolean hotHour(long ticks){
        long day=Math.floorMod(ticks,24000L);
        return day>=5400 && day<9300;
    }
    static boolean sheltered(ServerLevel w,BlockPos p,boolean shade){
        return w.hasChunkAt(p) && w.isEmptyBlock(p) && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
            && (!shade || !RainbowDrake.openAbove(w,p));
    }
    private void findShade(ServerLevel w){
        if(ledge!=null && sheltered(w,ledge,hot) && distanceToSqr(ledge.getCenter())<900 && !horizontalCollision)return;
        ledge=null;
        var here=blockPosition();
        for(int i=0;i<32;i++){
            var column=here.offset(random.nextInt(23)-11,0,random.nextInt(23)-11);
            if(!w.hasChunkAt(column))continue;
            int y=w.getHeight(Heightmap.Types.MOTION_BLOCKING,column.getX(),column.getZ());
            for(int k=hot?2:0;k<=10;k++){
                var p=column.atY(y-k);
                if(!sheltered(w,p,hot))continue;
                if(w.clip(new ClipContext(getEyePosition(),p.getCenter(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS){
                    ledge=p;return;
                }
            }
        }
    }
    static boolean edible(Mob m){
        if(!m.isAlive() || m.hasCustomName() || m.isLeashed() || m.isPassenger() || m.isNoAi())return false;
        return m instanceof Trileaf plant && !plant.anchored() || m instanceof SphereAlga && !m.isPersistenceRequired()
            || m instanceof Baitfish fish && !fish.fromBucket() && !fish.isPersistenceRequired() && fish.isInWater()
            && !fish.level().isWaterAt(fish.blockPosition().above());
    }
    private void forage(ServerLevel w){
        if(rest>0 || !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return;
        var choices=w.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(14),GildedCliffBird::edible);
        double best=196;
        for(var m:choices){
            double d=distanceToSqr(m);
            if(d<best && hasLineOfSight(m) && choices.stream().filter(e->e.getType()==m.getType()).limit(3).count()>=3){
                food=m;best=d;
            }
        }
    }
    private void flee(Vec3 from){
        Vec3 away=position().subtract(from).multiply(1,0,1);
        if(away.lengthSqr()<.01)away=Vec3.directionFromRotation(0,getYRot());
        dest=position().add(away.normalize().scale(19)).add(0,8,0);
        if(alarm==0)playSound(SoundEvents.PARROT_AMBIENT,.85f,.6f);
        alarm=75;ledge=null;food=null;patrol=0;
    }
    @Override public boolean hurt(DamageSource source,float damage){
        if(!super.hurt(source,damage))return false;
        if(level() instanceof ServerLevel && source.getEntity()!=null)flee(source.getEntity().position());
        return true;
    }
    void glide(Vec3 target,double speed){
        perched=false;
        Vec3 delta=target.subtract(position());
        if(horizontalCollision || isInWater())delta=delta.add(0,Math.abs(delta.y)+3,0);
        Vec3 v=getDeltaMovement().lerp(delta.normalize().scale(Math.min(delta.length(),speed)),.4);
        var next=getBoundingBox().move(v.scale(3)).inflate(.92,0,.92);
        if(!level().hasChunksAt(BlockPos.containing(next.minX,next.minY,next.minZ),BlockPos.containing(next.maxX,next.maxY,next.maxZ))){
            v=Vec3.ZERO;patrol=0;ledge=null;food=null;entityData.set(OPEN,false);
        }else entityData.set(OPEN,level().noCollision(this,getBoundingBox().expandTowards(v.scale(3)).inflate(.92,0,.92)));
        if(v.horizontalDistanceSqr()>.00001){
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));setYBodyRot(getYRot());setYHeadRot(getYRot());
        }
        setDeltaMovement(v);move(MoverType.SELF,v);
    }
    @Override public void travel(Vec3 input){
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        int phase=tickCount+getId();
        if(rest>0)rest--;
        if(alarm==0 && phase%12==0){
            Player p=w.getNearestPlayer(this,7);
            if(p!=null && !p.isSpectator() && hasLineOfSight(p))flee(p.position());
        }
        if(alarm>0){alarm--;glide(dest,.405);return;}
        if(phase%20==0 || tickCount==1){
            night=!w.isDay();
            hot=hotHour(w.getDayTime()) && !LocalWeather.ambient(w,blockPosition()).obscure();
            if(!hot && !night)ledge=null;
        }
        if(hot || night){
            food=null;
            if(phase%80==0)findShade(w);
            if(ledge!=null && sheltered(w,ledge,hot)){
                var goal=Vec3.atBottomCenterOf(ledge);
                if(distanceToSqr(goal)<.025 && w.noCollision(this,getBoundingBox().move(goal.subtract(position())))){
                    boolean landed=!perched;perched=true;
                    move(MoverType.SELF,goal.subtract(position()));
                    setDeltaMovement(Vec3.ZERO);entityData.set(OPEN,false);
                    if(landed && hot)for(var p:w.players())if(!p.isSpectator() && p.distanceToSqr(this)<=576 && p.hasLineOfSight(this))
                        Wildlife.award(p,"golden_shade");
                }else glide(goal,.185);
                return;
            }
        }else if(phase%65==0)forage(w);
        if(food!=null){
            if(!edible(food) || food.level()!=w || distanceToSqr(food)>256 || !hasLineOfSight(food)
                    || !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))food=null;
            else if(distanceToSqr(food)<2.25){
                if(food instanceof Baitfish){
                    if(w.getEntitiesOfClass(Baitfish.class,food.getBoundingBox().inflate(14),GildedCliffBird::edible).size()<3
                            || !food.hurt(w.damageSources().mobAttack(this),5)){food=null;return;}
                }
                else {
                    w.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,food.getX(),food.getY(),food.getZ(),3,.1,.1,.1,0);
                }
                heal(1);food=null;rest=1800;
            }else{glide(food.position().add(0,.37,0),.29);return;}
        }
        if(--patrol<=0 || dest==null || distanceToSqr(dest)<1 || horizontalCollision){
            double a=random.nextDouble()*Math.PI*2;
            int y=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ())+(hot || night?2:11+random.nextInt(9));
            dest=new Vec3(getX()+Math.cos(a)*13,Math.min(w.getMaxBuildHeight()-2,y),getZ()+Math.sin(a)*13);
            if(!hot && !night){
                var leaders=w.getEntitiesOfClass(GildedCliffBird.class,getBoundingBox().inflate(14),b->b.isAlive() && b.getId()<getId() && b.open());
                if(!leaders.isEmpty())dest=leaders.getFirst().position().add(Math.cos(a)*3,1,Math.sin(a)*3);
            }
            patrol=80;
        }
        glide(dest,hot || night?.16:.30);
    }
}
