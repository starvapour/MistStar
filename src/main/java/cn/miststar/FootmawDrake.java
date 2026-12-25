package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class FootmawDrake extends PathfinderMob implements Specimen.Animated {
    static final String ID="footmaw_drake",DROP=ID+"_venom_sac";
    static final float WIDTH=1.8125f,HEIGHT=2.9375f;
    static DeferredHolder<EntityType<?>, EntityType<FootmawDrake>> TYPE;
    static final int WALK=0,FEED=1,DRINK=2,KICK=3,FEAR=4,ROLL=5,LOOK=6;
    private static final ResourceLocation MEADOW=ResourceLocation.parse("miststar:prairie");
    private static final ResourceLocation WOODS=ResourceLocation.parse("miststar:moonlight_forest");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(FootmawDrake.class,EntityDataSerializers.INT);
    private static final DustParticleOptions VIOLET=new DustParticleOptions(new Vector3f(.68f,.26f,.87f),.77f);
    private static final DustParticleOptions PALE=new DustParticleOptions(new Vector3f(.74f,.63f,.29f),.74f);
    private final float[] pose=new float[7],last=new float[7];
    private int remaining,rest,retort,waterWait,scare,guard,walked;
    private LivingEntity threat;
    private BlockPos puddle;
    private long fades;
    private Vec3 escape;
    private BlockPos contact;
    static void register(){
        TYPE=Wildlife.animal(ID,FootmawDrake::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,48).add(Attributes.MOVEMENT_SPEED,.182)
                .add(Attributes.KNOCKBACK_RESISTANCE,.53).add(Attributes.STEP_HEIGHT,1.02));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    FootmawDrake(EntityType<? extends FootmawDrake> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,WALK);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose p){
        return EntityDimensions.scalable(WIDTH,HEIGHT).withEyeHeight(switch(mode()){
            case DRINK,FEAR->2.19f;case ROLL->1.31f;default->2.56f;});
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==MODE)refreshDimensions();
    }
    int mode(){return entityData.get(MODE);}
    float blend(int i,float partial){return Mth.lerp(partial,last[i],pose[i]);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(MODE,form);
        for(int i=0;i<7;i++)last[i]=pose[i]=i==form?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%7;
        entityData.set(MODE,form);
        for(int i=0;i<7;i++){last[i]=pose[i];pose[i]=Specimen.approach(pose[i],i==form?1:0,.12f);}
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(1.89*getScale(),.16*getScale(),1.89*getScale());}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.67,107){
            @Override public boolean canUse(){return mode()==WALK && super.canUse();}
            @Override public boolean canContinueToUse(){return mode()==WALK && super.canContinueToUse();}
        });
    }
    static boolean range(Holder<Biome> b,boolean lake){return b.is(MEADOW) || lake && b.is(WOODS);}
    private static boolean lake(LevelReader w,BlockPos p){
        return w.hasChunkAt(p) && w.isWaterAt(p) && w.getFluidState(p).isSource() && w.getBlockState(p.above()).isAir();
    }
    static AABB room(Vec3 base,float yaw,float k,boolean rolling){
        var dir=Vec3.directionFromRotation(0,yaw);
        double half=rolling?1.78:.90625,front=rolling?3.14:2.67,back=rolling?3.14:2.73;
        return EntityDimensions.scalable((float)(2*half*k),(rolling?3.65f:HEIGHT)*k).makeBoundingBox(base)
                .expandTowards(dir.scale((front-half)*k)).expandTowards(dir.scale((half-back)*k));
    }
    private static boolean clear(LevelReader w,AABB box,Entity self){
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(min) && !w.isOutsideBuildHeight(max)
                && w.getWorldBorder().isWithinBounds(min) && w.getWorldBorder().isWithinBounds(max)
                && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static Vec3 point(Vec3 base,float yaw,float k,double side,double forward,double height){
        var dir=Vec3.directionFromRotation(0,yaw);
        return base.add((dir.x*forward+dir.z*side)*k,height*k,(dir.z*forward-dir.x*side)*k);
    }
    private static boolean stance(LevelReader w,Vec3 base,float yaw,float k,Entity self){
        if(!clear(w,room(base,yaw,k,false),self))return false;
        for(int side:new int[]{-1,1})for(int leg:new int[]{-1,1}){
            var p=BlockPos.containing(point(base,yaw,k,side*.555,leg*.65,-.05));
            if(!w.hasChunkAt(p) || !w.getBlockState(p).isFaceSturdy(w,p,Direction.UP))return false;
        }
        return true;
    }
    private static boolean fits(LevelReader w,Vec3 pos){
        for(var d:Direction.Plane.HORIZONTAL)if(stance(w,pos,d.toYRot(),1,null))return true;
        return false;
    }
    static Vec3 adminSite(LevelReader w,BlockPos p){
        var base=Vec3.atBottomCenterOf(p);
        if(fits(w,base))return base;
        for(int dx:new int[]{1,-1})for(int dz:new int[]{1,-1}){
            var q=base.add(dx*.5,0,dz*.5);
            if(fits(w,q))return q;
        }
        return null;
    }
    static boolean habitat(EntityType<FootmawDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return adminSite(w,p)!=null;
        if(!w.hasChunkAt(p) || p.getY()<w.getSeaLevel()-3 || !w.getBlockState(p.below()).is(BlockTags.DIRT))return false;
        var b=w.getBiome(p);
        if(!range(b,b.is(WOODS) && BlockPos.findClosestMatch(p,8,2,q->lake(w,q)).isPresent()))return false;
        return fits(w,Vec3.atBottomCenterOf(p)) && w.getEntitiesOfClass(FootmawDrake.class,new AABB(p).inflate(44),Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        if(!super.checkSpawnObstruction(w))return false;
        for(var d:Direction.Plane.HORIZONTAL){
            if(!stance(w,position(),d.toYRot(),getScale(),this))continue;
            turn(d.toYRot());return true;
        }
        return false;
    }
    private void turn(float yaw){
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);yBodyRotO=yaw;
    }
    @Override public void move(MoverType kind,Vec3 delta){
        if(kind==MoverType.SELF && level() instanceof ServerLevel w && onGround() && !isInWater() && delta.horizontalDistanceSqr()>.00001){
            var box=room(position().add(delta.x,0,delta.z),yBodyRot,getScale(),mode()==ROLL);
            if(!clear(w,box,this) && (w.noCollision(this,getBoundingBox().move(delta.x,0,delta.z)) || !clear(w,box.move(0,1,0),this))){
                getNavigation().stop();delta=new Vec3(0,delta.y,0);
            }
        }
        super.move(kind,delta);
    }
    private void state(int n,int duration){
        if(n!=mode())getNavigation().stop();
        if(n!=KICK)threat=null;
        if(n!=FEED && n!=DRINK)contact=null;
        entityData.set(MODE,n);remaining=duration;
    }
    private Vec3 site(double side,double forward,double height){return point(position(),yBodyRot,getScale(),side,forward,height);}
    static boolean grass(LevelReader w,BlockPos p){
        return w.hasChunkAt(p) && w.getBlockState(p).is(Shore.block("line_leaf_grass"));
    }
    boolean forage(ServerLevel w){
        if(mode()!=WALK || isInWater() || rest>0)return false;
        var leaf=BlockPos.containing(site(.555,.70,.04));
        var water=BlockPos.containing(site(.555,.835,-.06));
        if(waterWait==0 && lake(w,water)){
            state(DRINK,40);contact=water;
        }else if(grass(w,leaf)){
            state(FEED,48);contact=leaf;
        }else return false;
        rest=185;
        playSound(SoundEvents.SNIFFER_SNIFFING,.48f,.71f);
        return true;
    }
    void draw(ServerLevel w){
        if(contact==null)return;
        boolean drinking=mode()==DRINK;
        var p=site(.555,drinking?.835:.70,drinking?-.06:.04);
        if(!BlockPos.containing(p).equals(contact) || !(drinking?lake(w,contact):grass(w,contact))){
            state(WALK,0);return;
        }
        if(drinking && remaining==25){
            puddle=contact;fades=w.getGameTime()+600;waterWait=900;
        }
        if(!drinking && remaining==27 && getHealth()<getMaxHealth())heal(1);
        if(remaining%6==0){
            w.sendParticles(VIOLET,p.x,p.y+.08,p.z,5,.16,.085,.18,0);
            if(!drinking)w.sendParticles(PALE,p.x,p.y+.17,p.z,5,.19,.13,.19,0);
        }
    }
    boolean stained(ServerLevel w){
        return puddle!=null && fades>w.getGameTime() && w.hasChunkAt(puddle) && lake(w,puddle);
    }
    void residue(ServerLevel w){
        if(!stained(w)){puddle=null;return;}
        Vec3 pos=Vec3.atCenterOf(puddle).add(0,.48,0);
        w.sendParticles(VIOLET,pos.x,pos.y,pos.z,6,.59,.07,.59,0);
        if(w.getDifficulty()==Difficulty.PEACEFUL)return;
        for(var p:w.getEntitiesOfClass(Player.class,new AABB(puddle).inflate(1,.4,1))){
            if(!p.isAlive() || p.isCreative() || p.isSpectator() || !p.isInWater() || p.distanceToSqr(pos)>2.25)continue;
            BlockPos q=p.blockPosition();
            if(!w.isWaterAt(q) || q.getY()!=puddle.getY() || q.distManhattan(puddle)>1)continue;
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,56));
        }
    }
    private void eyes(){
        var frames=FootmawDrakeGeometry.frame(tickCount,Mth.clamp(walkAnimation.speed(1)*3,0,1),
                pose[DRINK],pose[KICK],pose[ROLL],pose[FEAR],pose[FEED],pose[LOOK]);
        for(int i=0;i<frames.length;i++)if(FootmawDrakeGeometry.SECTIONS.get(i).kind()==FootmawDrakeGeometry.HEAD){
            var p=frames[i];
            for(int sign:new int[]{-1,1}){
                // Local +Y points down and -Z points forward, as in the cube layer.
                var q=new Vector3f(sign*3.69f,-2.06f,-6.76f).rotateX(p.pitch()).rotateY(p.yaw()).rotateZ(p.roll());
                var v=site((p.x()+q.x)/16,-(p.z()+q.z)/16,-(p.y()+q.y)/16);
                level().addParticle(VIOLET,v.x,v.y,v.z,sign*.006,.012,0);
            }
            return;
        }
    }
    private void fumes(ServerLevel w){
        if(w.getDifficulty()==Difficulty.PEACEFUL || !LureInsect.wild(this))return;
        int affected=0;
        for(var insect:w.getEntitiesOfClass(CrookedTubeGnat.class,getBoundingBox().inflate(.4))){
            if(LureInsect.wild(insect) && hasLineOfSight(insect)){
                insect.hurt(w.damageSources().magic(),1);
                if(++affected>=2)break;
            }
        }
    }
    private boolean challenger(LivingEntity e){
        return e!=this && e.isAlive() && level()==e.level() && !isAlliedTo(e) && !e.isInvulnerable() && canAttack(e)
                && level().getDifficulty()!=Difficulty.PEACEFUL && !(e instanceof LureInsect)
                && (!(e instanceof Player p) || !p.isCreative() && !p.isSpectator()) && hasLineOfSight(e);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isAlive() && level() instanceof ServerLevel w){
            w.sendParticles(VIOLET,getX(),getY(0.57),getZ(),12,.78,.42,.81,0);
            if(retort==0 && mode()!=ROLL && mode()!=FEAR && source.getEntity() instanceof LivingEntity e &&
                    challenger(e) && distanceToSqr(e)<6.25*getScale()*getScale()){
                float yaw=(float)Math.toDegrees(Math.atan2(getX()-e.getX(),e.getZ()-getZ()))+21;
                if(clear(w,room(position(),yaw,getScale(),false),this)){
                    turn(yaw);state(KICK,14);threat=e;retort=58;
                }
            }
        }
        return true;
    }
    private void strike(ServerLevel w){
        if(threat==null || !challenger(threat))return;
        var p=site(.555,1.52,.77);
        var hit=AABB.ofSize(p,.75*getScale(),1.08*getScale(),.87*getScale());
        if(hit.intersects(threat.getBoundingBox()) && threat.hurt(w.damageSources().mobAttack(this),CombatTiers.damage(this))){
            threat.addEffect(new MobEffectInstance(MobEffects.POISON,65));
            FieldEffects.ambush(threat,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,80));
            w.sendParticles(VIOLET,p.x,p.y,p.z,14,.21,.15,.2,0);
        }
    }
    private void avoid(LureInsect insect){
        var away=position().subtract(insect.position()).multiply(1,0,1);
        if(away.lengthSqr()<.01)away=Vec3.directionFromRotation(0,yBodyRot+180);
        escape=position().add(away.normalize().scale(7));
        state(FEAR,68);scare=180;
        playSound(SoundEvents.SNIFFER_SCENTING,.65f,.57f);
    }
    boolean startle(ServerLevel w){
        if(scare>0 || w.getDifficulty()==Difficulty.PEACEFUL || !LureInsect.wild(this))return false;
        for(var insect:w.getEntitiesOfClass(LureInsect.class,getBoundingBox().inflate(7))){
            if(!insect.isAlive() || insect.isNoAi() || distanceToSqr(insect)>49 || !hasLineOfSight(insect))continue;
            avoid(insect);insect.challenge(this);return true;
        }
        return false;
    }
    boolean protectingBank(){
        return mode()!=ROLL && mode()!=FEAR && BlockPos.findClosestMatch(blockPosition(),4,1,q->lake(level(),q)).isPresent();
    }
    private void shore(ServerLevel w){
        if(guard>0 || w.getDifficulty()==Difficulty.PEACEFUL || !LureInsect.wild(this))return;
        var water=BlockPos.findClosestMatch(blockPosition(),4,1,q->lake(w,q));
        if(water.isEmpty())return;
        var bank=Vec3.atCenterOf(water.get()).add(0,.5,0);
        int moved=0;
        for(var m:w.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(6,2,6))){
            if(m==this || !LureInsect.wild(m) || !hasLineOfSight(m) || LureInsect.frenzied(m))continue;
            if(m instanceof FishingBeast){
                var between=bank.lerp(position(),.38);
                m.getNavigation().moveTo(between.x,between.y,between.z,.96);
            }else if(m instanceof Ironwing wing && wing.challengeBank(this)){
                guard=200;return;
            }else if(m.getType()==Wildlife.DEER.get() || m.getType()==Wildlife.LEAF.get() || m.getType()==Wildlife.SUN.get()){
                var to=m.position().add(m.position().subtract(position()).multiply(1,0,1).normalize().scale(4));
                m.getNavigation().moveTo(to.x,to.y,to.z,.88);
            }else continue;
            if(++moved==4)break;
        }
    }
    private void browse(ServerLevel w){
        if(rest>0 || !getNavigation().isDone())return;
        var goal=BlockPos.findClosestMatch(blockPosition(),6,1,q->grass(w,q) && w.hasChunkAt(q.below())
                && w.getBlockState(q.below()).isFaceSturdy(w,q.below(),Direction.UP));
        if(goal.isPresent()){
            var p=goal.get();
            getNavigation().moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,.71);
        }
    }
    void action(ServerLevel w){
        if(rest>0)rest--;
        if(retort>0)retort--;
        if(waterWait>0)waterWait--;
        if(scare>0)scare--;
        if(guard>0)guard--;
        if((tickCount+getId())%5==0){
            if(LureInsect.frenzied(this)){
                boolean room=clear(w,room(position(),yBodyRot,getScale(),true),this);
                state(room?ROLL:FEAR,14);escape=null;scare=160;
                w.sendParticles(VIOLET,getX(),getY(.51),getZ(),10,.76,.61,.86,0);
            }else if(mode()!=ROLL)startle(w);
        }
        if((tickCount+getId())%20==0){
            if(puddle!=null)residue(w);
            fumes(w);
            if(mode()==WALK)shore(w);
        }
        if(mode()==FEED || mode()==DRINK)draw(w);
        if(mode()==KICK && remaining==8)strike(w);
        if(mode()==FEAR && escape!=null && remaining%10==0)
            getNavigation().moveTo(escape.x,escape.y,escape.z,remaining>50?.55:1.68);
        if(mode()!=WALK && remaining>0 && --remaining==0){state(WALK,0);escape=null;}
        if(mode()==WALK && onGround() && !isInWater()){
            if((tickCount+getId())%10==0 && !forage(w)){
                if((tickCount+getId())%120==0)browse(w);
                else if((tickCount+getId())%130==0){
                    var watcher=w.getNearestPlayer(this,10);
                    if(watcher!=null && !watcher.isSpectator() && hasLineOfSight(watcher)
                            && Vec3.directionFromRotation(0,yBodyRot).dot(watcher.position().subtract(position()))<0)state(LOOK,42);
                }
            }
            if(getDeltaMovement().horizontalDistanceSqr()>.00025 && ++walked%14==0){
                var p=site((walked/14)%2==0?.55:-.55,-.66,.06);
                w.sendParticles(VIOLET,p.x,p.y,p.z,7,.13,.025,.22,0);
            }
        }
        if((tickCount+getId())%(mode()==FEAR || mode()==ROLL?42:140)==0)playSound(SoundEvents.SNIFFER_SNIFFING,.52f,.57f);
    }
    @Override public void tick(){
        super.tick();
        if(level() instanceof ServerLevel w && isAlive() && !isNoAi())action(w);
        for(int i=1;i<pose.length;i++){
            last[i]=pose[i];float speed=i==KICK?.22f:i==ROLL?.15f:.11f;
            pose[i]=Mth.clamp(last[i]+(mode()==i?speed:-speed),0,1);
        }
        if(level().isClientSide && isAlive() && !isInvisible() && tickCount%4==0)eyes();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putInt("SipWait",waterWait);tag.putInt("FootRest",rest);
        if(puddle!=null){tag.putString("ShoreWorld",level().dimension().location().toString());tag.putLong("Shore",puddle.asLong());tag.putLong("ClearBy",fades);}
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        rest=Mth.clamp(tag.getInt("FootRest"),0,185);waterWait=Mth.clamp(tag.getInt("SipWait"),0,900);
        state(WALK,0);
        if(tag.contains("Shore") && level().dimension().location().toString().equals(tag.getString("ShoreWorld"))){
            puddle=BlockPos.of(tag.getLong("Shore"));fades=Math.min(tag.getLong("ClearBy"),level().getGameTime()+600);
        }
    }
}
