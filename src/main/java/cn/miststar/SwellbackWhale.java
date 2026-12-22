package cn.miststar;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;

import net.minecraft.world.phys.*;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SwellbackWhale extends WaterAnimal {
    static final String ID="swellback_whale",DROP=ID+"_observation",DRESSING="aggregate_jellyfish_colony_fragment";
    static final float WIDTH=4.5f,HEIGHT=3.69f;
    static final int SWIM=0,BEAT=1,WEAK=2;
    private static final ResourceLocation SEA=ResourceLocation.parse("miststar:abyss");
    static DeferredHolder<EntityType<?>, EntityType<SwellbackWhale>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(SwellbackWhale.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BEGAN=SynchedEntityData.defineId(SwellbackWhale.class,EntityDataSerializers.INT);
    private final Piece[] parts=new Piece[8];
    private int injury,rest,flee,targetDepth=9,blocked,plan;
    private float course,aim,partScale=1;
    private Vec3 velocity=Vec3.ZERO;
    private float positionScale=1;
    private Vec3 origin,back;
    private int ripple;
    static void register(){
        TYPE=Wildlife.animal(ID,SwellbackWhale::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,125).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.085));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SwellbackWhale(EntityType<? extends SwellbackWhale> type,Level w){
        super(type,w);
        for(int i=0;i<parts.length;i++)parts[i]=new Piece(this,i);
        setId(ENTITY_COUNTER.getAndAdd(parts.length+1)+1);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,SWIM);b.define(BEGAN,0);
    }
    int mode(){return entityData.get(MODE);}
    void preview(int form){if(!isAddedToLevel())entityData.set(MODE,form);}
    float phase(float partial){
        return mode()==BEAT?Mth.clamp((beatAge()+partial)/100f+.13f,0,1):((tickCount%132)+partial)/132f;
    }
    private int beatAge(){return isAddedToLevel()?(int)level().getGameTime()-entityData.get(BEGAN):tickCount%56;}
    float raise(float t){
        if(mode()!=BEAT)return 0;
        float age=beatAge()+t;
        if(age<0 || age>40)return 0;
        if(age<=16)return Mth.sin(age*(Mth.PI/32));
        if(age<=24)return 1-1.28f*(age-16)/8;
        return -.28f*(40-age)/16;
    }
    @Override public boolean isMultipartEntity(){return true;}
    @Override public Piece[] getParts(){return parts;}
    @Override public void setId(int id){
        super.setId(id);
        if(parts!=null)for(int i=0;i<parts.length;i++)if(parts[i]!=null)parts[i].setId(id+i+1);
    }
    static final class Piece extends PartEntity<SwellbackWhale>{
        final int n;
        Piece(SwellbackWhale host,int i){super(host);n=i;refreshDimensions();}
        @Override protected void defineSynchedData(SynchedEntityData.Builder b){}
        @Override protected void addAdditionalSaveData(CompoundTag t){}
        @Override protected void readAdditionalSaveData(CompoundTag t){}
        @Override public EntityDimensions getDimensions(Pose p){
            float k=getParent()==null?1:getParent().getScale();
            return EntityDimensions.scalable((n==0?3.13f:n<3?1.46f:n==3?1.72f:n==4?1.22f:2.52f)*k,
                    (n==0?2.13f:n<3?.62f:n==3?1.44f:n==4?.93f:.69f)*k);
        }
        @Override public boolean isPickable(){return getParent().isAlive();}
        @Override public boolean is(Entity e){return e==this || e==getParent();}
        @Override public boolean hurt(DamageSource src,float damage){return getParent().wound(src,damage,n>=4);}
        @Override public InteractionResult interact(Player player,InteractionHand hand){return getParent().interact(player,hand);}
    }
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(6*getScale(),1.3*getScale(),6*getScale());}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean isPushable(){return false;}
    @Override protected void pushEntities(){}
    private void orient(float yaw){
        course=yaw;setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
    }
    void align(){
        float k=getScale();
        var f=Vec3.directionFromRotation(0,yBodyRot);
        var side=new Vec3(f.z,0,-f.x);
        float lift=raise(0);
        double sway=Math.sin(phase(0)*Math.PI*2-.49)*(mode()==WEAK?.2:1);
        for(var a:parts){
            if(k!=partScale)a.refreshDimensions();
            int n=a.n;
            double front=n==0?3.5:n<3?1.51:n==3?-2.31:n==4?-3.54:-5.32+.35*lift;
            double x=n==1?-2.69:n==2?2.69:n>=5?(n-6)*2.64:0;
            double y=n==0?-1.02:n<3?-1.13:n==3?-.72:n==4?-.5+.29*lift+.18*sway:-.41+1.27*lift+.58*sway;
            a.xo=a.getX();a.yo=a.getY();a.zo=a.getZ();
            a.setPos(getBoundingBox().getCenter().add(f.scale(front*k)).add(side.scale(x*k)).add(0,y*k,0));
        }
        partScale=k;
    }
    // Cover the full horizontal sweep of the two fins and tail, with tighter sections at the peduncle.
    private static AABB region(Vec3 mid,Vec3 f,float k,double from,double to,double r,double bottom,double top){
        double x=Math.abs(f.z)*r*k,z=Math.abs(f.x)*r*k;
        var q=mid.add(f.scale(k*from));
        return new AABB(q.x-x,q.y+bottom*k,q.z-z,q.x+x,q.y+top*k,q.z+z).expandTowards(f.scale(k*(to-from)));
    }
    static List<AABB> space(Vec3 base,float yaw,float k,boolean beat){
        var m=base.add(0,HEIGHT*.5*k,0);var f=Vec3.directionFromRotation(0,yaw);
        return List.of(region(m,f,k,-1.67,5.14,2.25,-1.43,1.8),
                region(m,f,k,.21,2.46,3.54,-1.56,-.26),
                region(m,f,k,-4.47,-.98,1.32,-1.09,1.26),
                region(m,f,k,-6.88,-3.44,4.64,beat?-1.84:-1.39,beat?2.81:1.19));
    }
    static boolean room(LevelReader w,Entity self,List<AABB> sections,boolean water){
        for(var b:sections){
            var lo=BlockPos.containing(b.minX,b.minY,b.minZ);
            var hi=BlockPos.containing(Math.nextDown(b.maxX),Math.nextDown(b.maxY),Math.nextDown(b.maxZ));
            if(!w.hasChunksAt(lo,hi) || w.isOutsideBuildHeight(lo) || w.isOutsideBuildHeight(hi)
                    || !w.getWorldBorder().isWithinBounds(lo) || !w.getWorldBorder().isWithinBounds(hi)
                    || !w.noCollision(self,b))return false;
            if(water)for(var p:BlockPos.betweenClosed(lo,hi))if(!w.isWaterAt(p))return false;
        }
        return true;
    }
    static boolean habitat(EntityType<SwellbackWhale> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.isWaterAt(p))return false;
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION){
            int depth=w.getSeaLevel()-p.getY();
            if(depth<6 || depth>22 || !w.getBiome(p).is(SEA) || !w.isWaterAt(p.below(2))
                    || !w.getEntitiesOfClass(SwellbackWhale.class,new AABB(p).inflate(72),Entity::isAlive).isEmpty())return false;
        }
        for(var d:Direction.Plane.HORIZONTAL)if(room(w,null,space(Vec3.atBottomCenterOf(p),d.toYRot(),1,false),true))return true;
        return false;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        if(!super.checkSpawnObstruction(w))return false;
        for(var d:Direction.Plane.HORIZONTAL)if(room(w,this,space(position(),d.toYRot(),getScale(),false),true)){
            aim=d.toYRot();orient(aim);yBodyRotO=course;align();return true;
        }
        return false;
    }
    private void reset(){
        velocity=Vec3.ZERO;plan=0;ripple=0;origin=null;
        entityData.set(MODE,SWIM);
    }
    @Override public boolean hurt(DamageSource src,float dmg){return wound(src,dmg,false);}
    private boolean wound(DamageSource src,float dmg,boolean tail){
        boolean physical=src.getEntity() instanceof LivingEntity;
        if(!super.hurt(src,physical && !tail?dmg*.72f:dmg))return false;
        if(isAlive() && level() instanceof ServerLevel w && isInWater()){
            if(tail && dmg>=8 || injury>0 || physical && getHealth()<getMaxHealth()*.18){
                if(injury==0){
                    reset();injury=1;entityData.set(MODE,WEAK);flee=0;
                    playSound(SoundEvents.GUARDIAN_AMBIENT,1.7f,.51f);
                }
            }else{
                reset();flee=90;rest=280;
                var source=src.getSourcePosition();
                aim=source==null?course+75:(float)Math.toDegrees(Math.atan2(source.x-getX(),getZ()-source.z));
            }
        }
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        if(mode()!=WEAK || !stack.is(Wildlife.get(DRESSING)))return super.mobInteract(player,hand);
        if(level() instanceof ServerLevel w && injury>0){
            stack.consume(1,player);injury=0;rest=480;reset();heal(5);
            w.sendParticles(ParticleTypes.BUBBLE,getX(),getY()+1,getZ(),9,.42,.27,.42,.015);
            Wildlife.award(player,"mend_the_fluke");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private boolean exposed(ServerLevel w,Vec3 point){
        var surface=BlockPos.containing(point);
        return w.hasChunkAt(surface) && w.isWaterAt(surface.below()) && w.isEmptyBlock(surface)
                && w.getWorldBorder().isWithinBounds(surface)
                && w.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        surface.getX(),surface.getZ())<=surface.getY();
    }
    boolean beat(ServerLevel w){
        if(rest>0 || mode()!=SWIM || flee>0 || !isInWater() || Math.abs(getScale()-1)>.001)return false;
        var sections=space(position(),course,1,true);
        if(!room(w,this,sections,false))return false;
        var head=getBoundingBox().getCenter();
        var f=Vec3.directionFromRotation(0,course);
        var tail=head.add(f.scale(-5.24));
        var top=BlockPos.containing(tail);
        if(!w.hasChunkAt(top))return false;
        for(int i=0;i<4 && w.isWaterAt(top);i++)top=top.above();
        if(top.getY()-tail.y>2.58 || top.getY()-tail.y<1.79)return false;
        var wave=new Vec3(tail.x,top.getY(),tail.z);
        // Sample across both flukes, including the gaps between the centre and the tips.
        for(int i=-9;i<=9;i++)if(!exposed(w,wave.add(f.z*i*.5,0,-f.x*i*.5)))return false;
        origin=wave;back=f.reverse();entityData.set(BEGAN,(int)w.getGameTime());entityData.set(MODE,BEAT);
        rest=520+random.nextInt(360);targetDepth=9+random.nextInt(8);velocity=Vec3.ZERO;plan=0;
        return true;
    }
    // Server-local visual footprint only. No edits to fluid, weather, motion or damage.
    void advanceBeat(ServerLevel w,int t){
        if(mode()!=BEAT)return;
        if(t==18)ripple=16;
        if(ripple>0)ripple(w);
        if(t>=40 || t<0)reset();
    }
    int remainingWave(){return ripple;}
    private void ripple(ServerLevel w){
        if(origin==null || ripple<=0 || !exposed(w,origin)){ripple=0;return;}
        if(ripple==16)playSound(SoundEvents.PLAYER_SPLASH,1.6f,.53f);
        if(ripple%2==0){
            double travel=(16-ripple)*.52;
            for(int i=-4;i<=4;i++){
                double side=i*(.83+.027*travel);
                var to=origin.add(back.scale(travel-.048*side*side)).add(back.z*side,.09,-back.x*side);
                var start=BlockPos.containing(origin);var stop=BlockPos.containing(to);
                if(!w.hasChunksAt(new BlockPos(Math.min(start.getX(),stop.getX()),start.getY(),Math.min(start.getZ(),stop.getZ())),
                        new BlockPos(Math.max(start.getX(),stop.getX()),start.getY(),Math.max(start.getZ(),stop.getZ()))) || !exposed(w,to) || w.clip(new ClipContext(origin.add(0,.1,0),to,ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)continue;
                if(ripple>=10){
                    double crest=(.36+.95*Math.sin((17-ripple)*.38))*(1-.035*side*side);
                    if(!w.isEmptyBlock(BlockPos.containing(to.add(0,crest,0))))continue;
                    w.sendParticles(ParticleTypes.SPLASH,to.x,to.y+crest,to.z,3,.24,.16,.24,.086);
                }
                w.sendParticles(ripple>=10?ParticleTypes.SPLASH:ParticleTypes.BUBBLE_POP,to.x,to.y,to.z,
                        ripple>=10?5:2,.29,.09,.29,.016*ripple);
            }
        }
        ripple--;
    }
    private void drift(ServerLevel w){
        if(++injury%150==0)playSound(SoundEvents.GUARDIAN_AMBIENT,1.3f,.52f);
        if(injury>1800 && injury%120==0 && !hasCustomName() && w.getDifficulty()!=Difficulty.PEACEFUL)
            hurt(w.damageSources().starve(),1);
        if(tickCount%5==0){
            var v=new Vec3(0,-.035,0);
            velocity=room(w,this,space(position().add(0,-.18,0),course,getScale(),false),true)?v:Vec3.ZERO;
        }
        move(MoverType.SELF,velocity);
    }
    private void steer(ServerLevel w){
        if(flee>0)flee--;
        if(--plan<=0){
            plan=7;
            if(blocked>0 || tickCount%112<7 && flee==0)aim=course+(random.nextFloat()-.5f)*(blocked>0?160:56);
            float yaw=course+Mth.clamp(Mth.wrapDegrees(aim-course),-3.2f,3.2f);
            double speed=flee>0?.158:.074;
            double lift=Mth.clamp((w.getSeaLevel()-(rest<=0?4:targetDepth)-getY())*.13,-.056,.056);
            var next=Vec3.directionFromRotation(0,yaw).scale(speed).add(0,lift,0);
            var current=space(position(),yaw,getScale(),false);
            var sweep=current.stream().map(b->b.expandTowards(next.scale(7))).toList();
            if(room(w,this,sweep,true)){
                orient(yaw);velocity=next;blocked=0;
            }else{
                blocked++;velocity=Vec3.ZERO;
                if(room(w,this,current,true))orient(yaw);
                if(blocked>4){
                    var retreat=Vec3.directionFromRotation(0,course).scale(-.055);
                    if(room(w,this,space(position().add(retreat.scale(7)),course,getScale(),false),true))velocity=retreat;
                    targetDepth=6+random.nextInt(11);rest=Math.max(rest,120);
                }
            }
        }
        move(MoverType.SELF,velocity);
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !isInWater()){super.travel(input);return;}
        var w=(ServerLevel)level();
        if(positionScale!=getScale()){positionScale=getScale();velocity=Vec3.ZERO;plan=0;}
        if(rest>0)rest--;
        if(mode()==WEAK)drift(w);
        else if(mode()==BEAT)advanceBeat(w,beatAge());
        else if(rest>0 || tickCount%20!=0 || !beat(w))steer(w);
        setDeltaMovement(Vec3.ZERO);
    }
    @Override public void tick(){
        super.tick();if(!isAlive())return;
        if(level() instanceof ServerLevel)orient(course);
        align();
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("TailInjury",injury);t.putInt("BreakInterval",rest);t.putFloat("Course",course);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);reset();injury=t.getInt("TailInjury");rest=t.getInt("BreakInterval");
        aim=t.contains("Course")?t.getFloat("Course"):getYRot();orient(aim);
        if(injury>0)entityData.set(MODE,WEAK);
    }
}
