package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 第 1501 章。近端仅传讯，远方磁漾族留在高温液态金属流中。 */
final class MeltLink extends FlyingMob {
    static final String ID="magnet_melt_folk", DROP=ID+"_pulse";
    static final float WIDTH=.875f, HEIGHT=.875f;
    static final int LIFETIME=3600, FAREWELL=100;
    static DeferredHolder<EntityType<?>, EntityType<MeltLink>> TYPE;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(MeltLink.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> PERIOD=SynchedEntityData.defineId(MeltLink.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> EPOCH=SynchedEntityData.defineId(MeltLink.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> USER=SynchedEntityData.defineId(MeltLink.class,EntityDataSerializers.INT);
    static final int MIN=20,MAX=80,WINDOW=360;
    private int remaining=LIFETIME,preview=-1;
    private UUID receiver;

    static void register() {
        TYPE=Wildlife.animal(ID,MeltLink::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01));
        Wildlife.item(DROP,PulsePlate::new);
    }
    MeltLink(EntityType<? extends MeltLink> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,(byte)0);
        b.define(PERIOD,18);
        b.define(EPOCH,0L);
        b.define(USER,-1);
    }
    static boolean habitat(EntityType<MeltLink> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected boolean shouldDropLoot() { return !sent() && super.shouldDropLoot(); }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<64*64; }
    int preview() { return preview; }
    void preview(int n) { if (!isAddedToLevel()) preview=Math.clamp(n,0,2); }
    boolean sent() { return state()==4; }
    int state() { return entityData.get(STATE); }
    int period() { return entityData.get(PERIOD); }
    long epoch() { return entityData.get(EPOCH); }
    int receiverId() { return entityData.get(USER); }
    private void state(int n) { entityData.set(STATE,(byte)n); }
    private void setClock(int period,long now) {
        entityData.set(PERIOD,period);
        entityData.set(EPOCH,now);
    }
    private static void hint(Player p,String key,Object... args) {
        p.displayClientMessage(Component.translatable("message.miststar.melt_link."+key,args),true);
    }
    private void stop() {
        receiver=null;
        entityData.set(USER,-1);
        state(0);
        setClock(18,0);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ContactLeft",remaining);
        tag.putBoolean("HandedOff",sent());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stop();
        if (tag.getBoolean("HandedOff")) state(4);
        int limit=sent()?FAREWELL:LIFETIME;
        remaining=tag.contains("ContactLeft")?Math.clamp(tag.getInt("ContactLeft"),1,limit):limit;
    }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
    private boolean clear(Player p) {
        if (!isAlive() || !p.isAlive() || p.isRemoved() || p.isSpectator() || level()!=p.level()) return false;
        var a=getEyePosition();
        var b=p.getEyePosition();
        return a.distanceToSqr(b)<=16 && CanopyFanbackGiant.loaded(level(),new AABB(a,b))
                && level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    static boolean crest(long elapsed,int period) {
        return elapsed>=period && elapsed%period<Math.min(18,period*3/5);
    }
    private void update(ServerLevel w) {
        if (receiver==null) return;
        long elapsed=w.getGameTime()-epoch();
        if (!(w.getEntity(receiver) instanceof ServerPlayer p) || !clear(p)) {
            stop();
            return;
        }
        if (elapsed<0 || elapsed>(state()==1?MAX:WINDOW)) {
            stop();
            hint(p,"reset");
        } else if (state()==1) {
            if (elapsed==MIN) hint(p,"again");
        } else {
            boolean ready=crest(elapsed,period());
            if (ready && state()!=3) hint(p,"take");
            state(ready?3:2);
        }
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel w) || !isAlive()) return;
        if (--remaining<=0) {
            if (sent()) discard();
            else hurt(w.damageSources().genericKill(),Float.MAX_VALUE);
            return;
        }
        update(w);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || sent() || !isAlive()) return InteractionResult.PASS;
        if (!(level() instanceof ServerLevel w)) return p.getMainHandItem().isEmpty()?InteractionResult.SUCCESS:InteractionResult.PASS;
        if (!(p instanceof ServerPlayer player) || !clear(p)) return InteractionResult.FAIL;
        if (!p.getMainHandItem().isEmpty()) {
            hint(p,"empty");
            return InteractionResult.PASS;
        }
        long now=w.getGameTime();
        update(w);
        if (receiver==null) {
            if (remaining<MAX+WINDOW) {
                hint(p,"fading");
                return InteractionResult.CONSUME;
            }
            receiver=p.getUUID();
            entityData.set(USER,p.getId());
            setClock(18,now);
            state(1);
            hint(p,"start");
        } else if (!receiver.equals(p.getUUID())) {
            hint(p,"busy");
        } else if (state()==1) {
            int interval=(int)(now-epoch());
            if (interval<MIN) {
                hint(p,"wait");
            } else {
                setClock(interval,now);
                state(2);
                hint(p,"slowed",interval);
            }
        } else if (state()!=3) {
            hint(p,"listen");
        } else {
            receiver=null;
            entityData.set(USER,-1);
            state(4);
            remaining=FAREWELL;
            p.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
            Survey.inventory(player);
            Wildlife.award(player,"a_slower_second");
            hint(p,"received");
        }
        return InteractionResult.CONSUME;
    }

    /** 右键标记受电方块。只在原玩家手持、附近区块已加载时记录相邻两个上升沿。 */
    static final class PulsePlate extends Item {
        private static final String TAG="MeltPeriod";
        private final java.util.Map<ItemStack,Long> samples=new java.util.WeakHashMap<>();
        PulsePlate() { super(new Item.Properties().stacksTo(1)); }
        private static boolean nearby(Level w,Player p,BlockPos pos) {
            return p.isAlive() && !p.isSpectator() && p.position().distanceToSqr(pos.getCenter())<=64
                    && w.hasChunksAt(pos.offset(-2,0,-2),pos.offset(2,0,2)) && w.mayInteract(p,pos);
        }
        private void clear(ItemStack stack) {
            samples.remove(stack);
            var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            data.remove(TAG);
            if (data.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
            else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var w=ctx.getLevel();
            var p=ctx.getPlayer();
            var pos=ctx.getClickedPos();
            if (p==null || !nearby(w,p,pos)) return InteractionResult.FAIL;
            if (w.isClientSide) return InteractionResult.SUCCESS;
            var stack=ctx.getItemInHand();
            var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            if (data.contains(TAG)) {
                clear(stack);
                hint(p,"cancel");
            } else {
                var tag=new CompoundTag();
                tag.putUUID("Player",p.getUUID());
                tag.putString("World",w.dimension().location().toString());
                tag.putLong("Spot",pos.asLong());
                tag.putLong("Start",w.getGameTime());
                tag.putBoolean("Power",w.getBestNeighborSignal(pos)>0);
                data.put(TAG,tag);
                stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
                samples.put(stack,w.getGameTime());
                hint(p,"watch");
            }
            return InteractionResult.CONSUME;
        }
        @Override public void inventoryTick(ItemStack stack,Level w,Entity owner,int slot,boolean selected) {
            if (!(owner instanceof ServerPlayer p) || !stack.has(DataComponents.CUSTOM_DATA)) return;
            var data=stack.get(DataComponents.CUSTOM_DATA).copyTag();
            if (!data.contains(TAG)) return;
            var tag=data.getCompound(TAG);
            var pos=BlockPos.of(tag.getLong("Spot"));
            long now=w.getGameTime();
            long age=now-tag.getLong("Start");
            Long last=samples.put(stack,now);
            if (!tag.hasUUID("Player") || !p.getUUID().equals(tag.getUUID("Player"))
                    || !tag.getString("World").equals(w.dimension().location().toString())
                    || p.getMainHandItem()!=stack && p.getOffhandItem()!=stack
                    || last==null || now<last || now-last>1 || age<0 || age>600 || !nearby(w,p,pos)) {
                clear(stack);
                hint(p,"cancel");
                return;
            }
            boolean high=w.getBestNeighborSignal(pos)>0;
            if (high==tag.getBoolean("Power")) return;
            if (high && tag.contains("First")) {
                long span=now-tag.getLong("First");
                clear(stack);
                hint(p,"period",span);
                return;
            }
            if (high) {
                tag.putLong("First",now);
                hint(p,"first");
            }
            tag.putBoolean("Power",high);
            stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        }
    }
}
