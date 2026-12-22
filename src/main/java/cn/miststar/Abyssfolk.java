package cn.miststar;

import java.util.UUID;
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
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 第 339、340、346 章。一位协助递运的无名渊鬼，交接不接收或复制玩家的物品。 */
final class Abyssfolk extends PathfinderMob {
    static final String ID="tianyuan_common_abyssfolk",DROP=ID+"_seal";
    static final float WIDTH=1.5f,HEIGHT=1.125f;
    static DeferredHolder<EntityType<?>, EntityType<Abyssfolk>> TYPE;
    private static final EntityDataAccessor<Byte> LOAD=SynchedEntityData.defineId(Abyssfolk.class,EntityDataSerializers.BYTE);
    private UUID recipient;
    private Vec3 origin;
    private int remaining,shy;
    private boolean given;

    static void register() {
        TYPE=Wildlife.animal(ID,Abyssfolk::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.24).add(Attributes.FOLLOW_RANGE,12));
        Wildlife.item(DROP,()->new HoneycombItem(new Item.Properties()));
    }
    Abyssfolk(EntityType<? extends Abyssfolk> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOAD,(byte)0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new FloatGoal(this));
        goalSelector.addGoal(2,new PanicGoal(this,1.1));
        goalSelector.addGoal(5,new LookAtPlayerGoal(this,Player.class,6));
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    int load() { return entityData.get(LOAD); }
    private void pose(int n) { entityData.set(LOAD,(byte)n); }
    void preview(int form) { if (!isAddedToLevel()) pose(Math.clamp(form,0,2)); }
    static boolean habitat(EntityType<Abyssfolk> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        if (!CanopyFanbackGiant.allowed(why)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!CanopyFanbackGiant.clear(w,box,null)) return false;
        for (var block:BlockPos.betweenClosed(BlockPos.containing(box.minX,p.getY()-1,box.minZ),
                BlockPos.containing(box.maxX,p.getY()-1,box.maxZ))) {
            if (!w.getBlockState(block).isFaceSturdy(w,block,Direction.UP)) return false;
        }
        return true;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    private static void tell(Player p,String key) {
        p.displayClientMessage(Component.translatable("message.miststar.abyssfolk."+key),true);
    }
    private boolean clear(Player p,double reach) {
        if (!isAlive() || p.level()!=level() || !p.isAlive() || p.isRemoved() || p.isSpectator()) return false;
        Vec3 a=getEyePosition(),b=p.getEyePosition();
        return a.distanceToSqr(b)<=reach*reach && CanopyFanbackGiant.loaded(level(),new AABB(a,b))
                && level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    private boolean inland(Vec3 point) {
        if (level().dimension()!=Cocoon.KEY) return true;
        // 岛岸以外不接单，避免跟随玩家直奔星海。
        var pos=BlockPos.containing(point);
        return Cocoon.island(pos.getX(),pos.getZ()) && Cocoon.surface(pos.getX(),pos.getZ())>=66;
    }
    private void stopDelivery() {
        recipient=null;
        origin=null;
        remaining=0;
        pose(0);
        getNavigation().stop();
    }
    private boolean arrived(Player p) {
        return origin!=null && position().subtract(origin).horizontalDistanceSqr()>=4
                && p.position().subtract(origin).horizontalDistanceSqr()>=9 && clear(p,3);
    }
    private void face(Player p) {
        var v=p.position().subtract(position());
        float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        getLookControl().setLookAt(p,24,24);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty()) return super.mobInteract(p,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(p instanceof ServerPlayer owner) || !clear(p,3) || !inland(p.position()) || shy>0 || isNoAi())
            return InteractionResult.PASS;
        if (given) {
            tell(p,"given");
        } else if (recipient==null) {
            recipient=p.getUUID();
            origin=position();
            remaining=600;
            getNavigation().stop();
            face(p);
            pose(1);
            tell(p,"lead");
        } else if (!recipient.equals(p.getUUID())) {
            tell(p,"busy");
        } else if (load()!=2 || remaining<=0 || !arrived(p)) {
            tell(p,"lead");
        } else {
            var item=new ItemStack(Wildlife.get(DROP));
            var pack=p.getInventory();
            boolean room=pack.items.stream().anyMatch(s->s.isEmpty()
                    || ItemStack.isSameItemSameComponents(s,item) && s.getCount()<s.getMaxStackSize());
            if (!room || !pack.add(item)) {
                tell(p,"full");
            } else {
                given=true;
                stopDelivery();
                Survey.inventory(owner);
                Wildlife.award(owner,"steady_hands");
                tell(owner,"received");
            }
        }
        return InteractionResult.CONSUME;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (shy>0) shy--;
        if (recipient==null || !(level() instanceof ServerLevel w)) return;
        if (--remaining<=0 || !(w.getEntity(recipient) instanceof ServerPlayer p) || !clear(p,10)
                || !inland(p.position()) || !inland(position())) {
            if (w.getEntity(recipient) instanceof ServerPlayer owner) tell(owner,"cancel");
            stopDelivery();
            return;
        }
        var nav=getNavigation();
        if (arrived(p)) {
            nav.stop();
            face(p);
            if (load()!=2) {
                pose(2);
                tell(p,"accept");
            }
            return;
        }
        if (load()!=1) pose(1);
        if (p.position().subtract(origin).horizontalDistanceSqr()<9 || distanceToSqr(p)<1.6) {
            nav.stop();
            face(p);
        } else if (remaining%8==0 || nav.isDone() && remaining%4==0) {
            nav.moveTo(p,1.);
        }
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide) {
            if (recipient!=null) stopDelivery();
            shy=80;
        }
        return true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FilmGiven",given);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        given=tag.getBoolean("FilmGiven");
        stopDelivery();
    }
}
