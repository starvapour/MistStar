package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GlimmerSheet extends FlyingMob implements Specimen.Animated {
    static final String ID="glimmer_sheet_folk",DROP=ID+"_glint_record";
    static final float WIDTH=1.625f,ROLL=.9375f,HEIGHT=1.6875f;
    static final int CLOSED=10,SPAN=10;
    static DeferredHolder<EntityType<?>, EntityType<GlimmerSheet>> TYPE;
    private static final EntityDataAccessor<Byte> FOLD=SynchedEntityData.defineId(GlimmerSheet.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> BAND=SynchedEntityData.defineId(GlimmerSheet.class,EntityDataSerializers.BYTE);
    private int shy,elapsed,pause;
    private UUID correspondent;
    private boolean recorded;
    private Vec3 direction=Vec3.ZERO;
    private double altitude=Double.NaN;

    static void register() {
        TYPE=Wildlife.animal(ID,GlimmerSheet::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,12).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.18));
        Wildlife.item(DROP,LightRecord::new);
    }
    GlimmerSheet(EntityType<? extends GlimmerSheet> type,Level level) { super(type,level);setNoGravity(true); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(FOLD,(byte)0);
        b.define(BAND,(byte)0);
    }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    int fold() { return entityData.get(FOLD); }
    int signal() { return fold()==0?entityData.get(BAND):0; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        entityData.set(FOLD,(byte)(form==1?CLOSED:0));
        entityData.set(BAND,(byte)(form==2?2:0));
    }
    @Override public void previewTick(int tick) {
        int cur=fold(),target=(tick/80)%2==1?CLOSED:0;
        entityData.set(FOLD,(byte)(cur+Integer.signum(target-cur)));
        entityData.set(BAND,(byte)0);
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return fold()==CLOSED?EntityDimensions.scalable(ROLL,HEIGHT).withEyeHeight(HEIGHT*.5f):super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==FOLD && (fold()==CLOSED)!=(getBbWidth()<WIDTH*getScale())) refreshDimensions();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Fold",fold());
        tag.putInt("Shy",shy);
        tag.putBoolean("Recorded",recorded);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(FOLD,(byte)Math.clamp(tag.getInt("Fold"),0,CLOSED));
        shy=Math.clamp(tag.getInt("Shy"),0,80);
        recorded=tag.getBoolean("Recorded");
        stopSignal();
    }
    static boolean habitat(EntityType<GlimmerSheet> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        return why!=MobSpawnType.NATURAL && why!=MobSpawnType.CHUNK_GENERATION
                && CanopyFanbackGiant.clear(w,type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,why,blockPosition(),random);
    }
    private boolean visible(Player p,double range) {
        if (!isAlive() || p.level()!=level() || !p.isAlive() || p.isRemoved() || p.isSpectator()) return false;
        var start=getBoundingBox().getCenter();
        var end=p.getEyePosition();
        return start.distanceToSqr(end)<=range*range && CanopyFanbackGiant.loaded(level(),new AABB(start,end))
                && level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    static boolean bright(Player p) {
        for (var item:p.getHandSlots()) if (item.getItem() instanceof BlockItem block && block.getBlock().defaultBlockState().getLightEmission()>=14) return true;
        return false;
    }
    void startle(Vec3 origin) {
        stopSignal();
        shy=60;
        if (origin!=null) direction=position().subtract(origin).multiply(1,0,1).normalize();
    }
    boolean avoidLight() {
        for (var p:level().players()) if (distanceToSqr(p)<25 && bright(p) && visible(p,4)) {
            startle(p.position());
            return true;
        }
        return false;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) startle(source.getSourcePosition());
        return true;
    }
    private void stopSignal() {
        correspondent=null;
        elapsed=0;
        entityData.set(BAND,(byte)0);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty()) return super.mobInteract(p,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!visible(p,3) || shy>0 || fold()!=0 || pause>0 || correspondent!=null || avoidLight()) return InteractionResult.PASS;
        correspondent=p.getUUID();
        var to=p.position().subtract(position());
        setYRot((float)Math.toDegrees(Math.atan2(-to.x,to.z)));
        setYBodyRot(getYRot());setYHeadRot(getYRot());
        entityData.set(BAND,(byte)1);
        return InteractionResult.CONSUME;
    }
    void converse(ServerLevel w) {
        if (correspondent==null) return;
        if (!(w.getEntity(correspondent) instanceof ServerPlayer p) || !visible(p,3) || !p.getMainHandItem().isEmpty()
                || fold()!=0 || avoidLight()) {
            stopSignal();
            return;
        }
        if (++elapsed<SPAN*3) {
            entityData.set(BAND,(byte)(1+elapsed/SPAN));
            return;
        }
        stopSignal();
        pause=45;
        if (!recorded) {
            recorded=true;
            p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(DROP)));
            Survey.inventory(p);
        }
        Wildlife.award(p,"three_glints");
    }
    boolean shape(boolean close) {
        int n=fold();
        if (close) {
            stopSignal();
            if (n<CLOSED) entityData.set(FOLD,(byte)(n+1));
            return true;
        }
        if (n==0) return true;
        // 收尽才缩窄，重新展开前先为整幅方片保留净空
        var next=EntityDimensions.scalable(WIDTH,HEIGHT).scale(getScale()).makeBoundingBox(position());
        if (!CanopyFanbackGiant.clear(level(),next,this)
                || !level().getEntitiesOfClass(LivingEntity.class,next,e->e!=this && e.isAlive() && !e.isSpectator()).isEmpty()) return false;
        entityData.set(FOLD,(byte)(n-1));
        return true;
    }
    boolean step(Vec3 v) {
        if (!CanopyFanbackGiant.clear(level(),getBoundingBox().expandTowards(v),this)) return false;
        move(MoverType.SELF,v);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        if (pause>0) pause--;
        if ((tickCount+getId())%5==0) avoidLight();
        if (correspondent!=null) {
            converse(w);
            return;
        }
        boolean island=w.dimension()==Cocoon.KEY;
        if (!Double.isFinite(altitude) || Math.abs(altitude-getY())>3) altitude=island?68.08:getY()+.35;
        if (direction.horizontalDistanceSqr()<.001) direction=Vec3.directionFromRotation(0,getYRot());
        if (shy==0 && tickCount%42==0) direction=direction.yRot(random.nextFloat()*1.23f-.615f);
        if (island && position().add(direction).horizontalDistanceSqr()>25*25)
            direction=new Vec3(-getX(),0,-getZ()).normalize().yRot(.45f);
        if (shy>0) {
            shy--;
            shape(true);
        } else if (fold()>0) {
            if (!shape(false) && fold()!=CLOSED) shape(true);
        }
        if (fold()>0 && fold()<CLOSED) return;
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-direction.x,direction.z)),14));
        setYHeadRot(getYRot());setYBodyRot(getYRot());
        double rise=Math.clamp(altitude+.15*Math.sin((tickCount+getId())*.038)-getY(),-.045,.045);
        var shift=direction.scale(shy>0?.19:.052);
        if (step(shift.add(0,rise,0)) || step(shift)) return;
        if (fold()==0) shy=26;
        else direction=direction.yRot(2.53f);
    }
    private static final class LightRecord extends Item {
        LightRecord() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if (!w.isClientSide) {
                var at=p.blockPosition();
                p.displayClientMessage(Component.translatable("message.miststar.glimmer_reading",
                        w.getMaxLocalRawBrightness(at),w.getBrightness(LightLayer.BLOCK,at),w.getBrightness(LightLayer.SKY,at)),true);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
