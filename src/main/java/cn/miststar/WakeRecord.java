package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** 第1125、1138章。无名船员的短暂旧影，族名不详。 */
final class WakeRecord extends FlyingMob {
    static final String ID="clan_wake_record", DROP="clan_wake_rubbing";
    static final float WIDTH=1.9375f, HEIGHT=1.3125f, EYE=.76f;
    static final int DEADLINE=420,HOLD=5,LIFE=2400;
    static DeferredHolder<EntityType<?>, EntityType<WakeRecord>> TYPE;
    private static final EntityDataAccessor<Long> ORIGIN=SynchedEntityData.defineId(WakeRecord.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(WakeRecord.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> POINT=SynchedEntityData.defineId(WakeRecord.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> ANGLE=SynchedEntityData.defineId(WakeRecord.class,EntityDataSerializers.FLOAT);
    private int view=-1,session=-1,hold;
    private UUID observer;

    static void register() {
        TYPE=Wildlife.animal(ID,WakeRecord::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,1).add(Attributes.MOVEMENT_SPEED,.07));
        Wildlife.item(DROP,Rubbing::new);
    }
    WakeRecord(EntityType<? extends WakeRecord> type,Level w) {
        super(type,w);
        noPhysics=true;
        setNoGravity(true);
        setSilent(true);
        entityData.set(ORIGIN,w.getGameTime());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ORIGIN,0L);
        b.define(START,-1L);
        b.define(POINT,0);
        b.define(ANGLE,0f);
    }
    static boolean alone(ServerLevelAccessor w,BlockPos p) {
        return w.getEntitiesOfClass(WakeRecord.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty();
    }
    static boolean habitat(EntityType<WakeRecord> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        var box=type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p));
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null) && alone(w,p);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean dampensVibrations() { return true; }
    @Override protected boolean canRide(Entity e) { return false; }
    @Override protected boolean canAddPassenger(Entity e) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected boolean shouldDropLoot() { return !copied() && super.shouldDropLoot(); }
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("WakeStart",entityData.get(ORIGIN));
        tag.putBoolean("WakeCopied",copied());
        tag.putFloat("WakeAngle",bearing());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("WakeStart")) entityData.set(ORIGIN,tag.getLong("WakeStart"));
        entityData.set(POINT,tag.getBoolean("WakeCopied")?3:0);
        entityData.set(ANGLE,tag.getFloat("WakeAngle"));
        observer=null;
        entityData.set(START,-1L);
        session=-1;
        hold=0;
    }
    void preview(int form) {if(!isAddedToLevel())view=Math.clamp(form,0,2);}
    boolean studying() {return view>=0;}
    boolean copied() {return entityData.get(POINT)==3;}
    int point() {return view==2?1:entityData.get(POINT);}
    float bearing() {return entityData.get(ANGLE);}
    long elapsed() {return studying()?tickCount:level().getGameTime()-entityData.get(ORIGIN);}
    long phase() {
        if(studying()) {
            int p=Math.floorMod(tickCount,180);
            return p<20?-1:p<100?p-20:180-p;
        }
        if(copied())return WakeMotion.DRAW;
        long start=entityData.get(START);
        return start<0?-1:Math.max(0,level().getGameTime()-start);
    }
    private static Component note(String suffix,Object... args) {
        return Component.translatable("message.miststar.clan_wake_record."+suffix,args);
    }
    private boolean local(ServerPlayer p) {
        double r=p.getEyePosition().distanceToSqr(getBoundingBox().getCenter());
        return p.level()==level() && p.isAlive() && !p.isRemoved() && !p.isSpectator() && !isInvisibleTo(p) && r>=4 && r<=36;
    }
    private void release() {
        observer=null;
        session=-1;
        hold=0;
        entityData.set(START,-1L);
        if(!copied())entityData.set(POINT,0);
    }
    Vec3 crest(int index) {
        double t=WakeMotion.target(index);
        return position().add(new Vec3(WakeMotion.x(t),WakeMotion.MARK_HEIGHT,WakeMotion.z(t))
                .scale(getScale()).yRot((float)Math.toRadians(-bearing())));
    }
    private boolean looking(ServerPlayer p,Vec3 target) {
        var delta=target.subtract(p.getEyePosition());
        var dir=p.getLookAngle();
        return WakeMotion.aiming(delta.x,delta.y,delta.z,dir.x,dir.y,dir.z) && CrystalSoul.clear(level(),p,target);
    }
    Component observe(ServerPlayer p) {
        if(!isAlive() || isRemoved() || copied() || elapsed()>=LIFE)return note("done");
        if(!local(p) || !p.isHolding(Miststar.PDA.get()) || Survey.observed(p)!=this)return note("range");
        if(observer!=null && phase()>=DEADLINE)release();
        if(observer!=null) {
            if(!observer.equals(p.getUUID()) || session!=p.getId())return note("busy");
            return phase()<WakeMotion.DRAW?note("watch"):note("follow",point()+1);
        }
        if(p.getInventory().getFreeSlot()<0)return note("full");
        if(elapsed()+WakeMotion.DRAW+70>=LIFE)return note("closing");
        var dir=p.position().subtract(position());
        if(dir.horizontalDistanceSqr()<1)return note("range");
        entityData.set(ANGLE,(float)Math.toDegrees(Math.atan2(dir.x,-dir.z)));
        for(int i=0;i<3;i++)if(!CrystalSoul.clear(level(),p,crest(i)))return note("blocked");
        observer=p.getUUID();
        session=p.getId();
        entityData.set(START,level().getGameTime());
        return note("watch");
    }
    @Override public void tick() {
        super.tick();
        if(!(level() instanceof ServerLevel w) || !isAlive())return;
        if(elapsed()<0 || elapsed()>=LIFE || !ShimmerMoteColony.air(w,getBoundingBox(),this)) {discard();return;}
        if((tickCount<=1 || tickCount%20==0) && !w.getEntitiesOfClass(WakeRecord.class,getBoundingBox().inflate(64),
                e->e.isAlive() && e.getId()<getId()).isEmpty()) {discard();return;}
        if(observer==null)return;
        if(!(w.getEntity(observer) instanceof ServerPlayer p) || p.getId()!=session) {release();return;}
        if(!local(p) || !p.isHolding(Miststar.PDA.get()) || phase()>=DEADLINE) {
            release();
            p.displayClientMessage(note("cancel"),true);
            return;
        }
        if(phase()<WakeMotion.DRAW)return;
        if((phase()-WakeMotion.DRAW)%80==0)p.displayClientMessage(note("follow",point()+1),true);
        var target=crest(point());
        if(!looking(p,target)) {hold=0;return;}
        if(++hold<HOLD)return;
        hold=0;
        if(point()<2) {
            entityData.set(POINT,point()+1);
            p.displayClientMessage(note("follow",point()+1),true);
        } else {
            if(!p.getInventory().add(new ItemStack(Wildlife.get(DROP)))) {
                if(phase()%20<5)p.displayClientMessage(note("full"),true);
                return;
            }
            entityData.set(POINT,3);
            release();
            Survey.inventory(p);
            Wildlife.award(p,"a_line_in_ash");
            p.displayClientMessage(note("copy"),true);
        }
        w.sendParticles(p,ParticleTypes.END_ROD,true,target.x,target.y,target.z,3,.04,.03,.04,.009);
    }
    /** A rubbing can outline a horizontal building plot. It never edits terrain or loads a chunk. */
    static final class Rubbing extends Item {
        private static final String TAG="WakeCorner";
        Rubbing() {super(new Item.Properties().stacksTo(1));}
        static int[] span(BlockPos a,BlockPos b) {
            int x=Math.abs(a.getX()-b.getX())+1,z=Math.abs(a.getZ()-b.getZ())+1;
            return x<=32 && z<=32 && a.getY()==b.getY()?new int[]{x,z,x*z}:new int[0];
        }
        private static void save(ItemStack stack,CompoundTag data) {
            if(data.isEmpty())stack.remove(DataComponents.CUSTOM_DATA);
            else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        }
        private static void show(ServerPlayer p,BlockPos a,BlockPos b) {
            var level=p.serverLevel();
            for(int x:new int[]{Math.min(a.getX(),b.getX()),Math.max(a.getX(),b.getX())+1})
                for(int z:new int[]{Math.min(a.getZ(),b.getZ()),Math.max(a.getZ(),b.getZ())+1})
                    level.sendParticles(p,ParticleTypes.END_ROD,true,x,a.getY()+1.08,z,6,.035,.12,.035,.009);
        }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var w=ctx.getLevel();
            var p=ctx.getPlayer();
            var b=ctx.getClickedPos();
            if(p==null || p.isSpectator() || !p.isAlive() || !w.hasChunkAt(b) || !w.mayInteract(p,b))return InteractionResult.FAIL;
            if(!p.isShiftKeyDown())return InteractionResult.PASS;
            if(!(p instanceof ServerPlayer sp))return InteractionResult.SUCCESS;
            var stack=ctx.getItemInHand();
            var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            var tag=data.getCompound(TAG);
            long now=w.getGameTime(),age=now-tag.getLong("At");
            if(!tag.hasUUID("Player") || !p.getUUID().equals(tag.getUUID("Player"))
                    || !tag.getString("World").equals(w.dimension().location().toString()) || age<0 || age>1200) {
                tag=new CompoundTag();
                tag.putUUID("Player",p.getUUID());
                tag.putString("World",w.dimension().location().toString());
                tag.putLong("At",now);
                tag.putLong("Pos",b.asLong());
                data.put(TAG,tag);
                save(stack,data);
                p.displayClientMessage(note("corner"),true);
            } else {
                var a=BlockPos.of(tag.getLong("Pos"));
                data.remove(TAG);
                save(stack,data);
                var size=span(a,b);
                var low=new BlockPos(Math.min(a.getX(),b.getX()),b.getY(),Math.min(a.getZ(),b.getZ()));
                var high=new BlockPos(Math.max(a.getX(),b.getX()),b.getY(),Math.max(a.getZ(),b.getZ()));
                if(size.length==0 || !w.hasChunksAt(low,high) || !w.mayInteract(p,a))p.displayClientMessage(note("invalid"),true);
                else {
                    p.displayClientMessage(note("plot",size[0],size[1],size[2]),true);
                    show(sp,a,b);
                }
            }
            return InteractionResult.CONSUME;
        }
    }
}
