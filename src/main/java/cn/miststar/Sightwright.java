package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 第 339、345 章。天渊空气收在便携膜内。普通观察片只记录所见。 */
final class Sightwright extends PathfinderMob {
    static final String ID="tianyuan_sightwright",DROP=ID+"_record";
    static final float WIDTH=1.5625f,HEIGHT=1.6875f;
    static DeferredHolder<EntityType<?>, EntityType<Sightwright>> TYPE;
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(Sightwright.class,EntityDataSerializers.LONG);
    private UUID observer,patient;
    private Vec3 origin;
    private long ready;
    private boolean given,developed;
    private int preview=-1,shy;
    static void register() {
        TYPE=Wildlife.animal(ID,Sightwright::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.20).add(Attributes.FOLLOW_RANGE,10));
        Wildlife.item(DROP,Observation::new);
    }
    Sightwright(EntityType<? extends Sightwright> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(START,-1L);
    }
    @Override protected void registerGoals() { goalSelector.addGoal(1,new FloatGoal(this)); }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    void preview(int form) { if (!isAddedToLevel()) preview=switch(form){case 1->23;case 2->58;case 3->112;default->0;}; }
    int elapsed() {
        long start=entityData.get(START);
        return start<0?-1:Math.clamp(level().getGameTime()-start,0,121);
    }
    int poseIndex(float partial) {
        if (preview>=0) return Math.floorMod(tickCount,122);
        int t=elapsed();
        if (t>=0 && t<=120) return SightwrightShape.WORK+t;
        if (!onGround() && !isPassenger() && !isInWater()) {
            return SightwrightShape.HOP+Math.clamp(7-(int)(Math.abs(getDeltaMovement().y)*18),0,7);
        }
        return (int)((tickCount+partial)*.31)&15;
    }
    private static boolean floor(LevelReader w,AABB box) {
        int y=(int)Math.round(box.minY)-1;
        if (Math.abs(box.minY-y-1)>.03 || !CanopyFanbackGiant.loaded(w,box.move(0,-1,0))) return false;
        for (var block:BlockPos.betweenClosed(BlockPos.containing(box.minX,y,box.minZ),
                BlockPos.containing(Math.nextDown(box.maxX),y,Math.nextDown(box.maxZ)))) {
            if (!w.getBlockState(block).isFaceSturdy(w,block,Direction.UP)) return false;
        }
        return true;
    }
    static boolean habitat(EntityType<Sightwright> type,ServerLevelAccessor w,MobSpawnType why,BlockPos pos,RandomSource r) {
        var box=type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        return CanopyFanbackGiant.allowed(why) && CanopyFanbackGiant.clear(w,box,null) && floor(w,box);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        var box=getBoundingBox();
        return CanopyFanbackGiant.clear(w,box,this) && floor(w,box);
    }
    private boolean steady() {
        return !isNoAi() && !isPassenger() && !isVehicle() && checkSpawnObstruction(level());
    }
    private void face(Vec3 delta) {
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }
    void hop() {
        if (observer!=null || !onGround() || !steady() || getDeltaMovement().horizontalDistanceSqr()>.0025) return;
        double a=random.nextDouble()*Math.PI*2;
        Vec3 dir=new Vec3(Math.cos(a),0,Math.sin(a));
        if (shy>0 && getLastHurtByMob()!=null) {
            var away=position().subtract(getLastHurtByMob().position()).multiply(1,0,1);
            if (away.lengthSqr()>.01) dir=away.normalize();
        }
        var runway=getBoundingBox().expandTowards(dir.scale(1.5));
        var arc=runway.expandTowards(0,.75,0);
        if (!CanopyFanbackGiant.clear(level(),arc,this) || !floor(level(),runway)
                || !level().getEntities(this,arc,e->e instanceof LivingEntity && e.isAlive()).isEmpty()) return;
        face(dir);
        setDeltaMovement(dir.scale(.105).add(0,.265,0));
        hasImpulse=true;
    }
    private static void tell(Player p,String key,Object... args) {
        p.displayClientMessage(Component.translatable("message.miststar.sightwright."+key,args),true);
    }
    private static boolean visible(LivingEntity a,LivingEntity b,double reach) {
        if (!a.isAlive() || !b.isAlive() || a.level()!=b.level() || a.isRemoved() || b.isRemoved()
                || a.isSpectator() || b.isSpectator() || b.isInvisible()) return false;
        var v=a.getEyePosition();
        var end=b.getEyePosition();
        return v.distanceToSqr(end)<=reach*reach && CanopyFanbackGiant.loaded(a.level(),new AABB(v,end))
                && a.level().clip(new ClipContext(v,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,a)).getType()==HitResult.Type.MISS;
    }
    // 仅同代且具自愈机制的两个独立族群。拒绝玩家、历史投影、祖体及无 AI 陈列。
    static boolean candidate(LivingEntity viewer,Mob e,double range) {
        return (e instanceof Ringeye || e instanceof Abyssfolk) && !e.isNoAi()
                && e.getHealth()<e.getMaxHealth() && visible(viewer,e,range);
    }
    static List<Mob> nearby(LivingEntity viewer,double range) {
        return viewer.level().getEntitiesOfClass(Mob.class,viewer.getBoundingBox().inflate(range),e->candidate(viewer,e,range));
    }
    private void closeFilm() {
        observer=patient=null;
        origin=null;
        developed=false;
        entityData.set(START,-1L);
    }
    private void cancel() {
        if (observer!=null && level() instanceof ServerLevel w && w.getEntity(observer) instanceof ServerPlayer p && !given)
            tell(p,"cancel");
        closeFilm();
    }
    private boolean connected(Player p) {
        return observer!=null && observer.equals(p.getUUID()) && position().distanceToSqr(origin)<.04
                && steady() && visible(this,p,4) && !isInvisible();
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) return super.mobInteract(player,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer p) || !visible(this,p,3.5) || isNoAi() || isInvisible()) return InteractionResult.PASS;
        if (observer!=null) {
            if (!observer.equals(p.getUUID())) tell(p,"busy");
            else if (!connected(p)) cancel();
            else if (given) tell(p,"given");
            else if (!developed) tell(p,"start");
            else if (elapsed()>102) tell(p,"late");
            else offer(p);
        } else if (!steady()) tell(p,"support");
        else if (shy>0 || level().getGameTime()<ready) tell(p,"rest");
        else {
            Mob e=nearby(this,4).stream().min(Comparator.comparingDouble(m->distanceToSqr(m))).orElse(null);
            observer=p.getUUID();
            origin=position();
            patient=e==null?null:e.getUUID();
            face((e==null?p.position():e.position()).subtract(position()));
            getNavigation().stop();
            ready=level().getGameTime()+300;
            entityData.set(START,level().getGameTime());
            tell(p,given?"repeat":patient==null?"start":"care");
        }
        return InteractionResult.CONSUME;
    }
    private void offer(ServerPlayer p) {
        var card=new ItemStack(Wildlife.get(DROP));
        var pack=p.getInventory();
        boolean room=pack.items.stream().anyMatch(s->s.isEmpty() || ItemStack.isSameItemSameComponents(s,card) && s.getCount()<s.getMaxStackSize());
        if (!room || !pack.add(card)) { tell(p,"full");return; }
        given=true;
        Survey.inventory(p);
        Wildlife.award(p,"before_the_last_dot");
        tell(p,"received");
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (shy>0) shy--;
        if (observer==null) {
            if (tickCount%(shy>0?18:65)==0) hop();
            return;
        }
        if (!(level() instanceof ServerLevel w) || !(w.getEntity(observer) instanceof ServerPlayer p)
                || !connected(p)) { cancel();return; }
        int t=elapsed();
        if (t>120) { closeFilm();return; }
        Mob target=null;
        if (patient!=null && !developed) {
            if (w.getEntity(patient) instanceof Mob e && candidate(this,e,4)) target=e;
            else patient=null;
        }
        if (!developed) face((target==null?p.position():target.position()).subtract(position()));
        if (t>=56 && t<103 && !developed) {
            developed=true;
            if (target!=null) target.heal(4);
            if (!given) tell(p,"now");
        }
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide) {
            cancel();
            shy=80;
        }
        return true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FilmRecordGiven",given);
        tag.putLong("FilmReady",ready);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        given=tag.getBoolean("FilmRecordGiven");
        ready=tag.getLong("FilmReady");
        closeFilm();
        shy=0;
    }
    private static final class Observation extends Item {
        Observation() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if (w instanceof ServerLevel && p instanceof ServerPlayer && !p.getCooldowns().isOnCooldown(this)) {
                var patients=nearby(p,10);
                long watchers=patients.stream().filter(e->e instanceof Ringeye).count();
                tell(p,"read",watchers,patients.size()-watchers);
                p.getCooldowns().addCooldown(this,20);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
