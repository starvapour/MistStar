package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class PrismDancer extends FlyingMob {
    static final String ID="prism_dancer",DROP=ID+"_prismatic_grains";
    static final int CRUISE=0,DISPLAY=1,ILL=2;
    static final float LIFT=.16f;
    static DeferredHolder<EntityType<?>, EntityType<PrismDancer>> TYPE;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(PrismDancer.class,EntityDataSerializers.INT);
    private boolean female;
    private int illness,rest,panic,dance,lost;
    private PrismDancer partner;
    private Vec3 center,course=Vec3.ZERO;
    private double targetY;
    record Trace(Vec3 point,float yaw) {}
    private Trace[] trail;
    private int head,samples;

    static void register() {
        TYPE=Wildlife.animal(ID,PrismDancer::new,.9375f,.5625f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.24));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    PrismDancer(EntityType<? extends PrismDancer> type,Level level) {
        super(type,level);
        female=random.nextBoolean();
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,CRUISE);
    }
    int mode() { return entityData.get(MODE); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(MODE,form); }
    @Override public boolean removeWhenFarAway(double d) { return true; }
    @Override public int getMaxSpawnClusterSize() { return 2; }
    @Override public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(mode()==ILL?28:mode()==DISPLAY?4:0);
    }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<96*96; }
    static boolean habitat(EntityType<PrismDancer> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.hasChunkAt(p) || !w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return p.getY()>=h && p.getY()<=h+28 && w.getBiome(p).is(FOREST) && w.canSeeSky(p)
                && w.getEntitiesOfClass(PrismDancer.class,new AABB(p).inflate(48),Entity::isAlive).size()<4;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    private record Pair(boolean firstFemale) implements SpawnGroupData {}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData group) {
        var data=super.finalizeSpawn(w,d,reason,group);
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return data;
        if (group instanceof Pair p) female=!p.firstFemale();
        if (female && !season(w.getLevel().getDayTime()) && random.nextInt(16)==0) illness=320;
        return new Pair(female);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Female",female);
        tag.putInt("Ailing",illness);
        tag.putInt("DisplayRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        female=tag.getBoolean("Female");
        illness=tag.getInt("Ailing");
        rest=tag.getInt("DisplayRest");
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        if (mode()==CRUISE || !isAlive() || isInvisible()) {
            samples=0;
            return;
        }
        // 仅在客户端保留最近两圈的实际航迹
        if (trail==null) trail=new Trace[61];
        if (samples>0 && trace(0).point().distanceToSqr(position())>9) samples=0;
        head=(head+1)%trail.length;
        trail[head]=new Trace(position(),getYRot());
        samples=Math.min(samples+1,trail.length);
    }
    int samples() { return samples; }
    Trace trace(int ago) { return trail[Math.floorMod(head-ago,trail.length)]; }
    static boolean season(long dayTime) { return Math.floorMod(dayTime,96000L)<48000L; }
    private int treatment;
    void pauseForCare() { treatment=3; }
    void recover() {
        treatment=illness=0;
        entityData.set(MODE,CRUISE);
    }
    boolean sick() { return illness>0 || hasEffect(MobEffects.POISON); }
    private boolean available() { return isAlive() && partner==null && rest==0 && panic==0 && !sick(); }
    boolean startDisplay(PrismDancer male) {
        if (!female || male.female || !available() || !male.available() || !male.hasLineOfSight(this)) return false;
        partner=male;
        male.partner=this;
        center=position().add(-1.55,0,0);
        dance=lost=0;
        entityData.set(MODE,DISPLAY);
        return true;
    }
    private void finishDisplay() {
        var other=partner;
        partner=null;
        rest=640;
        entityData.set(MODE,CRUISE);
        if (other!=null && other.partner==this) other.finishDisplay();
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (!level().isClientSide) {
            if (partner!=null) finishDisplay();
            panic=40;
            var from=source.getSourcePosition();
            if (from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
        }
        return true;
    }
    // 雌性绕定点织带，雄性先进入回旋区再依靠视线跟近
    Vec3 orbit(ServerLevel w) {
        if (!female) {
            if (!hasLineOfSight(partner)) return course.scale(.1);
            Vec3 goal=partner.dance<56?partner.center:partner.position();
            var delta=goal.subtract(position());
            return delta.normalize().scale(Math.min(delta.length(),partner.dance<56?.20:.35));
        }
        dance++;
        lost=partner.hasLineOfSight(this)?0:lost+1;
        boolean found=dance>=74 && lost==0 && distanceToSqr(partner)<2.25;
        if (found || lost>12 || dance>150) {
            if (found) for (var p:w.players()) if (!p.isSpectator() && p.distanceToSqr(this)<=32*32
                    && p.hasLineOfSight(this) && p.hasLineOfSight(partner)) Wildlife.award(p,"within_the_rainbow");
            finishDisplay();
            return course.scale(.18);
        }
        double a=dance*.19;
        return center.add(1.55*Math.cos(a),.55*Math.sin(a*.63),1.55*Math.sin(a)).subtract(position()).scale(.88);
    }
    private void seek(ServerLevel w) {
        for (var m:w.getEntitiesOfClass(MistwingLuan.class,getBoundingBox().inflate(24),
                e->e.isAlive() && e.wild() && !e.isLeashed() && hasLineOfSight(e))) {
            course=m.position().subtract(position()).multiply(1,0,1).normalize();
            targetY=m.getY()+1;
            break;
        }
    }
    private void steer(ServerLevel w,boolean ailing) {
        int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ());
        targetY=h+(ailing?6:5+random.nextInt(7));
        if (!ailing) course=course.yRot((random.nextFloat()-.5f)*1.8f);
        var ahead=BlockPos.containing(position().add(course.scale(9)));
        if (w.getBiome(blockPosition()).is(FOREST) && w.hasChunkAt(ahead) && !w.getBiome(ahead).is(FOREST))
            course=course.yRot(2.55f);
        if (ailing) seek(w);
    }
    boolean fly(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        if (box.maxY>=level().getMaxBuildHeight() || box.minY<level().getMinBuildHeight()
                || !level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level().noCollision(this,box) || !isInWater() && level().containsAnyLiquid(box)) return false;
        if (v.horizontalDistanceSqr()>.0001) {
            course=v.multiply(1,0,1).normalize();
            setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        move(MoverType.SELF,v);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        setDeltaMovement(Vec3.ZERO);
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        int t=tickCount+getId();
        boolean ailing=sick();
        if (illness>0) illness--;
        if (rest>0) rest--;
        if (panic>0) panic--;
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        boolean breeding=season(w.getDayTime()) && w.isDay();
        if (partner!=null && (!breeding || ailing || !partner.isAlive() || partner.level()!=w || partner.isRemoved()
                || distanceToSqr(partner)>24*24)) finishDisplay();
        if (t%24==0 && breeding && female && available() && w.canSeeSky(blockPosition())) {
            for (var male:w.getEntitiesOfClass(PrismDancer.class,getBoundingBox().inflate(16),
                    e->!e.female && e.available())) if (startDisplay(male)) break;
        }
        Vec3 v;
        if (partner!=null) v=orbit(w);
        else {
            if (panic==0 && (t%32==0 || targetY==0)) steer(w,ailing);
            double dy=panic>0?.16:Math.clamp((targetY-getY())*.12,-.19,.23);
            v=course.scale(panic>0?.42:ailing?.37:.19).add(0,dy,0);
        }
        if (treatment>0) {
            treatment--;
            if (ailing && panic==0) v=Vec3.ZERO;
        }
        if (isInWater()) v=new Vec3(0,.28,0);
        if (!fly(v)) {
            if (partner!=null) finishDisplay();
            course=course.yRot(2.36f);
            fly(new Vec3(0,.19,0));
        }
        entityData.set(MODE,!female || !isAlive()?CRUISE:ailing?ILL:partner!=null?DISPLAY:CRUISE);
    }
}
