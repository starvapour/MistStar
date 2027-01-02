package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class CrookedTubeGnat extends PathfinderMob {
    static final String ID="crooked_tube_gnat", DROP=ID+"_proboscis";
    static final float WIDTH=.175f,HEIGHT=.10f,LIFT=HEIGHT*.5f;
    static DeferredHolder<EntityType<?>, EntityType<CrookedTubeGnat>> TYPE;
    private static final DustParticleOptions FLECK=new DustParticleOptions(new Vector3f(.15f,.14f,.15f),.27f);
    private int flee,rest,avoidCall;
    private boolean chilled;
    private Vec3 aim;
    private LivingEntity guest;
    private Roost island;

    static void register() {
        TYPE=Wildlife.animal(ID,CrookedTubeGnat::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,1).add(Attributes.MOVEMENT_SPEED,.18));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    CrookedTubeGnat(EntityType<? extends CrookedTubeGnat> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override public int getMaxSpawnClusterSize(){return 3;}
    @Override public float getPickRadius(){return .085f;}
    @Override public boolean removeWhenFarAway(double d){return true;}
    static boolean low(LevelReader w,BlockPos p){
        for(int i=1;i<=8;i++) {
            var q=p.below(i);
            if (w.isWaterAt(q) || !w.getBlockState(q).getCollisionShape(w,q).isEmpty())return true;
        }
        return false;
    }
    static boolean habitat(EntityType<CrookedTubeGnat> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.isEmptyBlock(p) || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5)))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        return !w.getBiome(p).value().coldEnoughToSnow(p) && p.getY()>=w.getSeaLevel()-3 && low(w,p)
                && w.getEntitiesOfClass(CrookedTubeGnat.class,new AABB(p).inflate(18),Entity::isAlive).size()<6;
    }
    static void colony(Roost host,ServerLevel world){
        if(!world.isWaterAt(host.blockPosition()))return;
        for(int i=-1;i<=1;i++){
            var q=host.deck().add(new Vec3(i*1.4,2+Math.abs(i),6).yRot((float)Math.toRadians(-host.getYRot())));
            var p=BlockPos.containing(q);
            if(!world.hasChunkAt(p) || !world.isEmptyBlock(p) || world.getBiome(p).value().coldEnoughToSnow(p))continue;
            var g=TYPE.get().create(world);
            g.moveTo(q);
            g.island=host;
            if(world.noCollision(g))world.addFreshEntity(g);
        }
    }
    boolean fleeing(){return flee>0;}
    boolean dodging(){return avoidCall>0;}
    private void escape(Vec3 source){
        var away=position().subtract(source).multiply(1,.2,1).normalize();
        aim=position().add(away.scale(6)).add(random.nextDouble()-.5,1.2,random.nextDouble()-.5);
        flee=35;
        guest=null;
    }
    static boolean repels(Player p){return p.isHolding(Wildlife.get(Grove.LEAF));}
    static boolean chick(LivingEntity e){
        return e.isBaby() && (e instanceof Wildlife.Auk || BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("miststar:grey_ring_crane"));
    }
    private boolean suitable(LivingEntity e){
        if(!e.isAlive() || e.level()!=level() || e.isInWater() || e.isSpectator() || e.isRemoved() || distanceToSqr(e)>100)return false;
        if(e instanceof Player p)return !p.isCreative() && !repels(p) && MiststarAggro.allows(this,p);
        return chick(e) || e instanceof Animal || BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("miststar:prismcoat_beast");
    }
    void seek(ServerLevel w){
        double best=Double.MAX_VALUE;
        guest=null;
        for(var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(8),this::suitable)){
            double score=distanceToSqr(e)-(chick(e)?90:0);
            if(score<best && hasLineOfSight(e)){guest=e;best=score;}
        }
    }
    void scatter(ServerLevel w,Vec3 source){
        for(var g:w.getEntitiesOfClass(CrookedTubeGnat.class,getBoundingBox().inflate(4),
                e->e.isAlive() && e!=this && e.hasLineOfSight(this))) g.escape(source);
        escape(source);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(level() instanceof ServerLevel w && source.getSourcePosition()!=null)scatter(w,source.getSourcePosition());
        return true;
    }
    LivingEntity visiting(){return guest;}
    private void environmental(ServerLevel w){
        var here=blockPosition();
        if(island==null || !island.isAlive() || island.level()!=w || distanceToSqr(island)>42*42) {
            island=null;
            for(var host:w.getEntitiesOfClass(Roost.class,getBoundingBox().inflate(16),Entity::isAlive))
                if(position().distanceToSqr(host.deck())<20*20){island=host;break;}
        }
        chilled=(w.getBiome(here).value().coldEnoughToSnow(here) && !LocalWeather.warm(w,here))
                || LocalWeather.at(w,here).get(WeatherKind.BLIZZARD)>.45f;
        if(chilled){
            rest=60;
            guest=null;
            aim=position().add(0,-1,0);
            return;
        }
        for(int i=1;i<=4;i++) if(w.isWaterAt(here.below(i))){
            var group=w.getEntitiesOfClass(CrookedTubeGnat.class,getBoundingBox().inflate(3),Entity::isAlive);
            if(group.size()>=2 && group.stream().noneMatch(g->g.getId()<getId())) {
                for(int j=0;j<3;j++)w.sendParticles(FLECK,getX()+.2*Math.sin(j+tickCount*.1),here.getY()-i+1.4+j*.39,getZ(),
                        8,.22+.055*j,.18,.21,.002);
            }
            break;
        }
    }
    void hear(Roost host){
        if(!host.calling() || position().distanceToSqr(host.deck())>21*21)return;
        if(avoidCall==0){
            avoidCall=70;
            guest=null;
            aim=position().add(0,7,0);
        }
        if(avoidCall==62 && getY()<host.deck().y+4.4)hurt(damageSources().generic(),2);
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        var w=(ServerLevel)level();
        int now=tickCount+getId();
        if(rest>0)rest--;
        if(flee>0)flee--;
        if(avoidCall>0)avoidCall--;
        if(now%30==0 || tickCount==1)environmental(w);
        if(island!=null && island.isAlive())hear(island);
        if(dodging() || chilled)return;
        if(fleeing())return;
        if(now%10==0)for(var p:w.getEntitiesOfClass(Player.class,getBoundingBox().inflate(4),
                e->e.isAlive() && !e.isSpectator() && repels(e) && hasLineOfSight(e))){
            escape(p.position());
            Wildlife.award(p,"quiet_leaf");
            return;
        }
        if(rest==0 && now%20==0)seek(w);
        if(guest!=null && (!suitable(guest) || now%4==0 && !hasLineOfSight(guest)))guest=null;
        if(guest!=null && now%4==0){
            double angle=now*.21;
            aim=guest.getEyePosition().add(.26*Math.cos(angle),-.06+.09*Math.sin(angle*1.3),.26*Math.sin(angle));
            if(distanceToSqr(guest.getEyePosition())<.55 && now%20==0 && hasLineOfSight(guest)) {
                playSound(SoundEvents.BEE_LOOP,.14f,1.87f+random.nextFloat()*.1f);
                if((guest instanceof Player p && p.swinging) ||
                        BuiltInRegistries.ENTITY_TYPE.getKey(guest.getType()).toString().equals("miststar:prismcoat_beast")){
                    scatter(w,guest.position());
                }else if(random.nextInt(3)==0){rest=75;guest=null;}
            }
        }
        if(guest==null && (aim==null || now%18==0 || horizontalCollision || verticalCollision)) {
            var base=position();
            if(island!=null && island.isAlive())base=island.deck().add(new Vec3(0,2.2,4).yRot((float)Math.toRadians(-island.getYRot())));
            double dy=low(w,blockPosition())?random.nextDouble()*2-1:-2;
            aim=base.add(random.nextDouble()*4-2,dy,random.nextDouble()*4-2);
        }
    }
    void flyTo(Vec3 destination){aim=destination;}
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi())return;
        var d=isInWater()?new Vec3(0,.16,0):aim==null?Vec3.ZERO:aim.subtract(position());
        double speed=dodging()?.27:fleeing()?.24:guest==null?.13:.21;
        if(d.lengthSqr()>speed*speed)d=d.normalize().scale(speed);
        var v=getDeltaMovement().lerp(d,.55);
        if(!level().hasChunkAt(BlockPos.containing(position().add(v.scale(3)))))v=Vec3.ZERO;
        if(v.horizontalDistanceSqr()>.0001){
            setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-v.x,v.z)),45));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
}
