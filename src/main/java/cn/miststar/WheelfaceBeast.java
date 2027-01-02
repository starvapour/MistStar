package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class WheelfaceBeast extends PathfinderMob {
    static final String ID="wheelface_beast",DROP=ID+"_eye_disc_fragment";
    static final float WIDTH=2.75f,HEIGHT=2.9375f;
    static DeferredHolder<EntityType<?>, EntityType<WheelfaceBeast>> TYPE;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Integer> FOCUS=SynchedEntityData.defineId(WheelfaceBeast.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FLINCH=SynchedEntityData.defineId(WheelfaceBeast.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SWIPE=SynchedEntityData.defineId(WheelfaceBeast.class,EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions LIGHT=new DustParticleOptions(new Vector3f(.06f,.94f,.32f),.24f);
    private final int[] rest=new int[WheelfaceBeastGeometry.TIPS.length];
    private final Section[] sections=new Section[3];
    private int next,interval,charge,injury,swing,gust,pause;
    private Vec3 bearing;
    private float oldStrike,strike;

    static void register(){
        TYPE=Wildlife.animal(ID,WheelfaceBeast::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,60).add(Attributes.MOVEMENT_SPEED,.173)
                .add(Attributes.FOLLOW_RANGE,18).add(Attributes.KNOCKBACK_RESISTANCE,.7));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    WheelfaceBeast(EntityType<? extends WheelfaceBeast> type,Level w){
        super(type,w);
        for(int i=0;i<sections.length;i++)sections[i]=new Section(this,i);
        setId(ENTITY_COUNTER.getAndAdd(sections.length+1)+1);
    }
    @Override public void setId(int id){
        super.setId(id);
        if(sections!=null)for(int i=0;i<sections.length;i++)if(sections[i]!=null)sections[i].setId(id+i+1);
    }
    @Override public boolean isMultipartEntity(){return true;}
    @Override public Section[] getParts(){return sections;}
    static final class Section extends PartEntity<WheelfaceBeast>{
        final int index;
        Section(WheelfaceBeast parent,int index){super(parent);this.index=index;refreshDimensions();}
        @Override protected void defineSynchedData(SynchedEntityData.Builder builder){}
        @Override protected void addAdditionalSaveData(CompoundTag t){}
        @Override protected void readAdditionalSaveData(CompoundTag t){}
        @Override public EntityDimensions getDimensions(Pose pose){
            return index==0?EntityDimensions.scalable(1.83f,1.84f):EntityDimensions.scalable(1.56f,1.46f);
        }
        @Override public boolean isPickable(){return getParent().isAlive();}
        @Override public boolean is(Entity e){return e==this || e==getParent();}
        @Override public boolean hurt(DamageSource source,float amount){return getParent().wound(source,amount,index==0);}
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(FOCUS,-1);b.define(FLINCH,false);b.define(SWIPE,false);
    }
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(1.5,.1,1.5);}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    @Override protected void registerGoals(){
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.74,90){
            @Override public boolean canUse(){return getTarget()==null && super.canUse();}
            @Override public boolean canContinueToUse(){return getTarget()==null && super.canContinueToUse();}
        });
    }
    static AABB space(Vec3 base,float yaw,boolean swing){
        double radius=WIDTH/2;
        var dir=Vec3.directionFromRotation(0,yaw);
        return new AABB(base.x-radius,base.y,base.z-radius,base.x+radius,base.y+HEIGHT,base.z+radius)
                .expandTowards(dir.scale((swing?2.77:2.46875)-radius)).expandTowards(dir.scale(radius-2.46875));
    }
    static boolean clear(LevelReader w,AABB box,Entity entity){
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return w.hasChunksAt(lo,hi) && !w.isOutsideBuildHeight(hi) && w.getWorldBorder().isWithinBounds(lo)
                && w.getWorldBorder().isWithinBounds(hi) && w.noCollision(entity,box) && !w.containsAnyLiquid(box);
    }
    static boolean habitat(EntityType<WheelfaceBeast> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP))return false;
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION){
            if(w.getDifficulty()==Difficulty.PEACEFUL || !w.getBiome(p).is(FOREST) || p.getY()<w.getSeaLevel()-2
                    || !w.getEntitiesOfClass(WheelfaceBeast.class,new AABB(p).inflate(72),Entity::isAlive).isEmpty())return false;
        }
        for(var d:Direction.Plane.HORIZONTAL)if(clear(w,space(Vec3.atBottomCenterOf(p),d.toYRot(),false),null))return true;
        return false;
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        if(!super.checkSpawnObstruction(w))return false;
        for(var d:Direction.Plane.HORIZONTAL)if(clear(w,space(position(),d.toYRot(),false),this)){
            orient(d.toYRot());yBodyRotO=yBodyRot;align();return true;
        }
        return false;
    }
    private void orient(float yaw){
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
    }
    void align(){
        var facing=Vec3.directionFromRotation(0,yBodyRot);
        for(var s:sections){
            double shift=s.index==0?1.55:s.index==1?-1.68:1.08;
            Vec3 p=position().add(facing.scale(shift)).add(0,s.index==0?.145:.31,0);
            s.xo=s.getX();s.yo=s.getY();s.zo=s.getZ();
            s.setPos(p.x,p.y,p.z);
        }
    }
    @Override public void move(MoverType kind,Vec3 delta){
        if(kind==MoverType.SELF && delta.horizontalDistanceSqr()>.0001 && level() instanceof ServerLevel w
                && !clear(w,space(position().add(delta.x,0,delta.z),yBodyRot,swing>0),this)
                && (w.noCollision(this,getBoundingBox().move(delta.x,0,delta.z))
                || !clear(w,space(position().add(delta.x,1,delta.z),yBodyRot,false),this))){
            getNavigation().stop();
            delta=new Vec3(0,delta.y,0);
        }
        super.move(kind,delta);
    }
    boolean flinch(){return entityData.get(FLINCH);}
    int focus(){return entityData.get(FOCUS);}
    float swipe(float partial){return Mth.lerp(partial,oldStrike,strike);}
    int cooling(int slot){return rest[slot];}
    @Override public boolean hurt(DamageSource source,float amount){return wound(source,amount,false);}
    private boolean wound(DamageSource source,float amount,boolean eye){
        if(!super.hurt(source,eye?amount*1.7f:amount))return false;
        if(level() instanceof ServerLevel w && isAlive()){
            if(eye){
                injury=36;
                entityData.set(FLINCH,true);
                playSound(SoundEvents.RAVAGER_HURT,.8f,.74f);
            }
            if(source.getEntity() instanceof LivingEntity foe && prey(foe)){
                setTarget(foe);
                if(eye){cancel();interval=0;swing=0;entityData.set(SWIPE,false);}
            }
        }
        return true;
    }
    boolean prey(LivingEntity e){
        if(!e.isAlive() || e.level()!=level() || e.isSpectator() || isAlliedTo(e)
                || level().getDifficulty()==Difficulty.PEACEFUL || distanceToSqr(e)>400)return false;
        if(e instanceof Player p)return !p.isCreative() && MiststarAggro.allows(this,p);
        if(!(e instanceof Mob m) || m.isBaby() || m.isLeashed() || m.hasCustomName() || m.isPersistenceRequired()
                || m.isPassenger() || m instanceof TamableAnimal pet && pet.isTame()
                || !level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return false;
        return m.getType()==Wildlife.NIGHT.get() || m.getType()==Wildlife.SUN.get() || m.getType()==Wildlife.DEER.get();
    }
    Vec3 lens(int i){
        var tip=WheelfaceBeastGeometry.TIPS[i];
        var dir=Vec3.directionFromRotation(0,yBodyRot);
        double x=(tip.x()+WheelfaceBeastGeometry.sway(i,tickCount))/16;
        return position().add(dir.scale(-tip.z()/16)).add(x*dir.z,(-tip.y()+1.19)/16,-x*dir.x);
    }
    private void cancel(){bearing=null;charge=0;entityData.set(FOCUS,-1);}
    boolean aim(ServerLevel w,LivingEntity target){
        if(!prey(target) || charge>0 || interval>0 || swing>0 || pause>0 || !flinch() && near(target))return false;
        for(int j=0;j<rest.length;j++){
            int slot=(next+j)%rest.length;
            if(rest[slot]>0)continue;
            var a=lens(slot);
            var b=target.getEyePosition();
            if(a.distanceToSqr(b)>100 || PrismBeetle.limit(w,this,a,b).distanceToSqr(b)>.001)continue;
            entityData.set(FOCUS,slot);
            bearing=b.subtract(a).normalize();charge=DayNightEcology.active(w)?15:flinch()?9:18;
            if(DayNightEcology.active(w))ElectricCombat.warn(this,a,charge);
            getNavigation().stop();
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.84f,1.51f);
            return true;
        }
        return false;
    }
    boolean near(LivingEntity e){return distanceToSqr(e)<=11.56;}
    // 眼盘受创时，虫群仍可凭足眼独立反击
    void fire(ServerLevel w){
        if(focus()<0)return;
        int slot=focus();
        var start=lens(slot);
        var end=PrismBeetle.limit(w,this,start,start.add(bearing.scale(10)));
        LivingEntity victim=null;
        for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(.08),q->q!=this && q.isAlive() && !q.isSpectator())){
            var box=e.getBoundingBox();
            var point=box.contains(start)?java.util.Optional.of(start):box.clip(start,end);
            if(point.isPresent() && (victim==null || start.distanceToSqr(point.get())<start.distanceToSqr(end))){
                victim=e;end=point.get();
            }
        }
        if(victim!=null && prey(victim)){
            var damage=new DamageSource(w.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(PrismBeetle.BEAM_TYPE),this);
            float power=PrismBeetle.power(start.distanceTo(end))*1.08f;
            if(DayNightEcology.active(w))ElectricCombat.strike(this,victim,damage,Math.clamp(power,11f,18f),35);
            else victim.hurt(damage,power);
        }
        int steps=Math.max(1,Mth.ceil(start.distanceTo(end)*9));
        for(int i=0;i<=steps;i++){
            var p=start.lerp(end,i/(double)steps);
            w.sendParticles(LIGHT,p.x,p.y,p.z,1,0,0,0,0);
        }
        rest[slot]=1200;next=(slot+1)%rest.length;interval=12;
        cancel();
    }
    private void stun(ServerLevel w){
        removeEffect(Conditions.shock());
        var slot=focus()<0?next:focus();
        rest[slot]=Math.max(rest[slot],120);
        var lens=lens(slot);
        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,lens.x,lens.y,lens.z,10,.07,.06,.07,.025);
        next=(slot+1)%rest.length;
        pause=7;cancel();getNavigation().stop();
    }
    private void melee(ServerLevel w,LivingEntity target){
        var forward=Vec3.directionFromRotation(0,yBodyRot);
        var to=target.position().subtract(position()).multiply(1,0,1).normalize();
        boolean facing=forward.dot(to)>.55;
        if(swing>0){
            if(--swing==5 && facing && near(target) && hasLineOfSight(target)){
                if(DayNightEcology.active(w))ElectricCombat.strike(this,target,damageSources().mobAttack(this),CombatTiers.damage(this),30);
                else target.hurt(damageSources().mobAttack(this),9);
                var delta=position().subtract(target.position());
                target.knockback(.52,delta.x,delta.z);
            }
            if(swing>5 && DayNightEcology.active(w))ElectricCombat.warn(this,getEyePosition(),swing-5);
            if(swing==0){entityData.set(SWIPE,false);interval=22;}
        }else if(facing && interval==0 && clear(w,space(position(),yBodyRot,true),this)){
            getNavigation().stop();
            entityData.set(SWIPE,true);swing=DayNightEcology.active(w)?20:13;
            if(DayNightEcology.active(w))ElectricCombat.warn(this,getEyePosition(),15);
            playSound(SoundEvents.RAVAGER_ATTACK,.77f,.79f);
        }
    }
    void hunt(ServerLevel w){
        if(recover(w))return;
        var target=getTarget();
        if(target==null || !prey(target)){
            cancel();swing=0;entityData.set(SWIPE,false);setTarget(null);
            if((tickCount+getId())%15!=0)return;
            double nearest=14*14;
            for(var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(14),this::prey)){
                if(distanceToSqr(e)<nearest && hasLineOfSight(e)){setTarget(e);nearest=distanceToSqr(e);}
            }
            return;
        }
        var delta=target.position().subtract(position());
        if(charge==0 && swing==0){
            float angle=Mth.approachDegrees(yBodyRot,(float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),12);
            if(clear(w,space(position(),angle,false),this))orient(angle);
        }
        if(swing>0 || near(target) && !flinch()){
            cancel();melee(w,target);return;
        }
        if(charge>0){
            if(--charge==0)fire(w);
            else if(charge%3==0){
                var p=lens(focus());
                if(DayNightEcology.active(w))ElectricCombat.warn(this,p,charge);
                w.sendParticles(LIGHT,p.x,p.y,p.z,3,.014,.017,.014,.01);
            }
            return;
        }
        if(interval==0 && distanceToSqr(target)<=144 && (tickCount+getId())%4==0 && aim(w,target))return;
        if(!flinch() && tickCount%12==0)getNavigation().moveTo(target,1.08);
    }
    private boolean recover(ServerLevel w){
        if(injury>0 && --injury==0)entityData.set(FLINCH,false);
        if(interval>0)interval--;
        if((tickCount+getId())%40==0){
            var air=LocalWeather.at(w,blockPosition());
            gust=air.get(WeatherKind.TORNADO)>0 || air.get(WeatherKind.VORTEX)>0?1:0;
        }
        for(int i=0;i<rest.length;i++)if(rest[i]>0)rest[i]=Math.max(0,rest[i]-1-gust);
        if(hasEffect(Conditions.shock())){stun(w);return true;}
        if(pause>0){pause--;return true;}
        return false;
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!isAlive())return;
        if(level() instanceof ServerLevel w && !isNoAi()){
            if(!clear(w,space(position(),yBodyRot,false),this) && clear(w,space(position(),yBodyRotO,false),this))orient(yBodyRotO);
            hunt(w);
        }
        oldStrike=strike;
        strike=Mth.clamp(strike+(entityData.get(SWIPE)?.16f:-.18f),0,1);
        align();
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        t.putIntArray("LensRest",rest);t.putInt("NextLens",next);t.putInt("WoundedEyes",injury);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        if(t.contains("LensRest"))System.arraycopy(t.getIntArray("LensRest"),0,rest,0,rest.length);
        next=t.getInt("NextLens");injury=t.getInt("WoundedEyes");entityData.set(FLINCH,injury>0);
        cancel();swing=0;entityData.set(SWIPE,false);
    }
}
