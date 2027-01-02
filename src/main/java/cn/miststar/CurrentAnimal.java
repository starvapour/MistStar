package cn.miststar;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;

final class CurrentAnimal extends WaterAnimal implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return tube()?regrow:0; }

    static final String TUBE="porous_tubeworm", SPIN="fourarm_current_spinner";
    static final String TISSUE=TUBE+"_tissue", FEED=TUBE+"_pet_feed", EDGE=SPIN+"_arm_bone";
    static final byte DRIFT=0, STILL=1, FLEE=2, FILL=3, DIVE=4, EAT=5, SPLIT=6;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(CurrentAnimal.class,EntityDataSerializers.BYTE);
    private int timer,rest,search;
    private CurrentAnimal prey;
    private Vec3 motion=Vec3.ZERO;
    private float fill,rotation,previous;

    private static final EntityDataAccessor<Boolean> FULL=SynchedEntityData.defineId(CurrentAnimal.class,EntityDataSerializers.BOOLEAN);
    private final LongTube.Segment[] sections;
    private int regrow;

    CurrentAnimal(EntityType<? extends CurrentAnimal> type,Level w){
        super(type,w);
        sections=new LongTube.Segment[tube()?10:0];
        if(tube()){
            for(int i=0;i<sections.length;i++)sections[i]=new LongTube.Segment(this,i);
            setId(ENTITY_COUNTER.getAndAdd(sections.length+1)+1);
        }
    }
    @Override public boolean isMultipartEntity(){return sections!=null && sections.length>0;}
    @Override public LongTube.Segment[] getParts(){return sections;}
    @Override public void setId(int id){
        super.setId(id);
        if(sections!=null)for(int i=0;i<sections.length;i++)if(sections[i]!=null)sections[i].setId(id+i+1);
    }
    boolean fullSize(){return sections!=null && sections.length>0 && entityData.get(FULL);}
    void fullSize(boolean active){if(tube())entityData.set(FULL,active);}

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==FULL && sections!=null){
            var point=position();
            refreshDimensions();
            setPos(point);
            for(var segment:sections)segment.refreshDimensions();
            alignTube();
        }
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){
        return fullSize()?EntityDimensions.scalable(LongTube.WIDTH,LongTube.HEIGHT).withEyeHeight(1.11f):super.getDefaultDimensions(pose);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        if(tube()){
            t.putBoolean("FullTube",fullSize());
            t.putInt("TubeRest",regrow);
        }
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        if(tube()){
            fullSize(t.getBoolean("FullTube"));
            regrow=Math.clamp(t.getInt("TubeRest"),0,HarvestAnimal.TUBE_FLUID.max);
        }
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData group){
        var result=super.finalizeSpawn(w,d,reason,group);
        if(tube() && (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                && random.nextInt(3)==0 && LongTube.open(w,this,LongTube.box(position(),getScale()),null,true))fullSize(true);
        return result;
    }
    @Override public boolean canBeLeashed(){return !fullSize() && super.canBeLeashed();}
    @Override public boolean isPushable(){return !fullSize() && super.isPushable();}
    @Override protected void pushEntities(){if(!fullSize())super.pushEntities();}
    void alignTube(){
        if(!fullSize())return;
        float scale=getScale();
        for(var segment:sections){
            if(Math.abs(segment.getBbWidth()-LongTube.WIDTH*scale)>.001)segment.refreshDimensions();
            segment.xo=segment.getX();
            segment.yo=segment.getY();
            segment.zo=segment.getZ();
            segment.setPos(position().add(0,0,(segment.index-4.5)*3*scale));
        }
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        var stack=p.getItemInHand(hand);
        if(!tube() || !stack.is(Items.SHEARS))return super.mobInteract(p,hand);
        var b=getBoundingBox();
        var eye=p.getEyePosition();
        var point=new Vec3(Math.clamp(eye.x,b.minX,b.maxX),Math.clamp(eye.y,b.minY,b.maxY),Math.clamp(eye.z,b.minZ,b.maxZ));
        var at=BlockPos.containing(point);
        if(!isAlive() || p.isSpectator() || !p.mayBuild() || !level().hasChunkAt(at)
                || !level().mayInteract(p,at) || !level().mayInteract(p,blockPosition())
                || b.distanceToSqr(eye)>25)return InteractionResult.FAIL;
        if(level() instanceof ServerLevel w){
            if(regrow>0 || getHealth()<=2){
                if (regrow>0) HarvestAnimal.waiting(p,regrow,"message.miststar.harvest.animal.tube");
                else p.displayClientMessage(Component.translatable("message.miststar.tube.rest"),true);
                return InteractionResult.CONSUME;
            }
            if(!hurt(damageSources().playerAttack(p),2))return InteractionResult.FAIL;
            regrow=HarvestAnimal.TUBE_FLUID.duration(random);
            state(FLEE,36);
            w.sendParticles(ParticleTypes.ELECTRIC_SPARK,point.x,point.y,point.z,5,.13,.11,.13,.012);
            w.sendParticles(new DustParticleOptions(new Vector3f(1,.88f,.45f),1),point.x,point.y,point.z,9,.15,.12,.16,.01);
            if(!p.hasInfiniteMaterials())stack.hurtAndBreak(1,p,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(LongTube.FLUID)));
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    boolean tube() { return getType()==Wildlife.POROUS.get(); }
    byte state() { return entityData.get(STATE); }
    private void state(byte state,int ticks) { entityData.set(STATE,state); timer=ticks; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(FULL,false);
        b.define(STATE,DRIFT);
    }
    static AABB extendTube(AABB box) { return box.inflate(0,0,(8-Wildlife.CLEARANCE-2.4f)*box.getXsize()/4.8); }
    @Override protected AABB makeBoundingBox() {
        if(fullSize())return LongTube.box(position(),getScale());
        var box=super.makeBoundingBox();
        return tube()?extendTube(box):box;
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    static boolean habitat(EntityType<CurrentAnimal> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (p.getY()>w.getSeaLevel()-10 || !w.isWaterAt(p) || !w.isWaterAt(p.above())) return false;
        if (type==Wildlife.SPINNER.get()) return w.isWaterAt(p.below());
        boolean bed=false;
        for (int i=1;i<=6;i++) {
            var b=p.below(i);
            if (!w.isWaterAt(b)) {
                bed=w.getBlockState(b).isFaceSturdy(w,b,net.minecraft.core.Direction.UP);
                break;
            }
        }
        if (!bed) return false;
        for (int dz=-3;dz<=3;dz++) {
            var b=p.offset(0,0,dz);
            if (!w.hasChunkAt(b) || !w.isWaterAt(b) || !w.isWaterAt(b.above())) return false;
        }
        return true;
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return w.noCollision(this,getBoundingBox()) && super.checkSpawnObstruction(w);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level().isClientSide || !isAlive()) return true;
        if (tube()) {
            if (source.getDirectEntity() instanceof LivingEntity e && e.getBbWidth()<1.4f
                    && !(e instanceof CurrentAnimal) && !e.isSpectator() && getBoundingBox().inflate(1.5).intersects(e.getBoundingBox())) {
                var away=e.position().subtract(position()).multiply(1,0,1).normalize();
                e.push(away.x*.55,.42,away.z*.55);
                e.hurtMarked=true;
            }
        } else {
            prey=null;
            state(DRIFT,0);
            rest=100;
            motion=source.getEntity()==null?Vec3.ZERO:position().subtract(source.getEntity().position()).normalize().scale(.13);
        }
        return true;
    }

    private void crawl() {
        if (timer>0 && --timer==0) state(DRIFT,0);
        if (state()==STILL) motion=Vec3.ZERO;
        else if (state()!=FLEE && (motion.horizontalDistanceSqr()<.000001 || tickCount%120==0 || horizontalCollision))
            motion=new Vec3((random.nextDouble()-.5)*.003,0,random.nextBoolean()?.005:-.005);
        motion=new Vec3(motion.x,-.027,motion.z);
    }
    private void stopHunting() {
        prey=null;
        state(DRIFT,0);
        rest=80;
        motion=Vec3.ZERO;
    }
    private void hunt() {
        if (rest>0) rest--;
        if (state()==EAT) {
            motion=Vec3.ZERO;
            if (--timer<=0) {
                stopHunting();
                rest=1200;
            }
            return;
        }
        if (state()==DRIFT) {
            if (motion.lengthSqr()<.000001 || horizontalCollision || verticalCollision || tickCount%85==0) {
                double angle=random.nextDouble()*Math.PI*2;
                motion=new Vec3(.024*Math.sin(angle),verticalCollision?.03:-.009,.024*Math.cos(angle));
            }
            if (rest>0 || --search>0) return;
            search=30+random.nextInt(15);
            double best=144;
            for (var target:level().getEntitiesOfClass(CurrentAnimal.class,getBoundingBox().inflate(12),
                    e->e.tube() && e.isAlive() && e.isInWater() && e.state()==DRIFT && !e.hasCustomName())) {
                double distance=distanceToSqr(target);
                if (distance<best && hasLineOfSight(target)) { prey=target; best=distance; }
            }
            if (prey==null) return;
            prey.state(STILL,34);
            state(FILL,32);
        }
        if (prey==null || prey.isRemoved() || !prey.isAlive() || !prey.isInWater()
                || prey.level()!=level() || distanceToSqr(prey)>256 || !hasLineOfSight(prey)) {
            stopHunting();
            return;
        }
        var direction=prey.getBoundingBox().getCenter().subtract(position()).normalize();
        if (state()==FILL) {
            motion=Vec3.ZERO;
            if (--timer==12) {
                prey.motion=new Vec3(direction.x,0,direction.z).normalize().scale(.029);
                prey.state(FLEE,55);
            }
            if (timer<=0) state(DIVE,34);
            return;
        }
        motion=direction.scale(.54);
        if (getBoundingBox().intersects(prey.getBoundingBox()) && Math.abs(getZ()-prey.getZ())<1.1) {
            if (prey.hurt(damageSources().mobAttack(this),40)) {
                if (!prey.isAlive()) prey.state(SPLIT,0);
                var world=(ServerLevel)level();
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getY(),getZ(),8,.4,.2,.4,.04);
                world.sendParticles(new DustParticleOptions(new Vector3f(1,.88f,.45f),1.2f),
                        getX(),getY(),getZ(),14,.35,.2,.36,.01);
                state(EAT,60);
                motion=Vec3.ZERO;
                prey=null;
            } else stopHunting();
        } else if (--timer<=0) stopHunting();
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) {
            if (isEffectiveAi() && !tube() && state()!=DRIFT) stopHunting();
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if (tube()) crawl(); else hunt();
        if(fullSize() && level() instanceof ServerLevel server){
            var next=getBoundingBox().expandTowards(motion);
            if(!LongTube.open(server,this,next,null,false)){
                motion=motion.multiply(1,0,1);
                if(!LongTube.open(server,this,getBoundingBox().expandTowards(motion),null,false)){
                    motion=Vec3.ZERO;
                    horizontalCollision=true;
                    setDeltaMovement(Vec3.ZERO);
                    return;
                }
            }
        }
        setDeltaMovement(motion);
        move(MoverType.SELF,motion);
    }

    @Override public void tick() {
        super.tick();
        if(tube()){
            if(!level().isClientSide && regrow>0)regrow--;
            alignTube();
            return;
        }
        if (!level().isClientSide) return;
        fill=Math.clamp(fill+(state()==FILL?1/32f:-.12f),0,1);
        if (rotation>=360) rotation-=360;
        previous=rotation;
        rotation+=state()==DIVE?38f:state()==EAT?0:1.25f;
        if (state()==DIVE && (tickCount&1)==0) {
            for (int i=0;i<4;i++) {
                double a=Math.toRadians(rotation+i*90);
                level().addParticle(ParticleTypes.BUBBLE,getX()+.4*Math.sin(a),getY()+.14,getZ()+.4*Math.cos(a),
                        -.08*Math.cos(a),0,.08*Math.sin(a));
            }
        }
    }
    float rotation(float partial) { return previous+(rotation-previous)*partial; }
    float fill() { return fill; }
}
