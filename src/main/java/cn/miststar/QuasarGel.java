package cn.miststar;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class QuasarGel extends FlyingMob implements Specimen.Animated {
    static final String ID="quasar_gel_folk",DROP=ID+"_observation";
    static final float WIDTH=1.875f,HEIGHT=1.125f,CENTER=.5625f;
    private static final String GIFT="miststar:quasar_gift_time";
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(QuasarGel.class,EntityDataSerializers.INT);
    static DeferredHolder<EntityType<?>, EntityType<QuasarGel>> TYPE;
    private int remain,retreat,arm,previousArm;
    private UUID recipient;
    private InteractionHand offered;
    private Vec3 drift=Vec3.ZERO;
    private double cruise=Double.NaN;

    static void register() {
        TYPE=Wildlife.animal(ID,QuasarGel::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.10));
        Wildlife.item(DROP,BearingChip::new);
    }
    QuasarGel(EntityType<? extends QuasarGel> type,Level world) {
        super(type,world);
        setNoGravity(true);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,0);
    }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<64*64; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    static boolean habitat(EntityType<QuasarGel> type,ServerLevelAccessor w,MobSpawnType why,BlockPos pos,RandomSource rng) {
        var box=type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null)
                && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    int mode() { return entityData.get(MODE); }
    int extension(float partial) { return Math.round(Mth.lerp(partial,(float)previousArm,(float)arm)); }
    void preview(int form) {
        if (isAddedToLevel()) return;
        entityData.set(MODE,form);
        arm=previousArm=form==2?8:0;
    }
    @Override public void previewTick(int tick) {
        entityData.set(MODE,0);
        previousArm=arm;
        arm+=Integer.signum(((tick/76)%2==1?8:0)-arm);
    }
    private static Component label(String key,Object... args) {
        return Component.translatable("message.miststar.quasar."+key,args);
    }
    private boolean reachable(Player p) {
        return isAlive() && !isRemoved() && p.level()==level() && p.isAlive() && !p.isRemoved()
                && !p.isSpectator() && p.distanceToSqr(this)<=16 && p.hasLineOfSight(this);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var item=player.getItemInHand(hand);
        if (!reachable(player) || !item.isEmpty() && !item.is(Items.COMPASS)) return super.mobInteract(player,hand);
        if (hand==InteractionHand.MAIN_HAND && item.isEmpty() && player.getOffhandItem().is(Items.COMPASS)) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (remain>0 || retreat>0) {
            player.displayClientMessage(label("wait"),true);
            return InteractionResult.CONSUME;
        }
        recipient=player.getUUID();
        offered=hand;
        remain=item.isEmpty()?24:32;
        entityData.set(MODE,item.isEmpty()?1:2);
        player.displayClientMessage(label(item.isEmpty()?"greet":"plot"),true);
        return InteractionResult.CONSUME;
    }
    private void cancel() {
        recipient=null;
        offered=null;
        remain=0;
        entityData.set(MODE,0);
    }
    private static void present(ServerPlayer p) {
        var inventory=p.getInventory();
        var part=Wildlife.get(DROP);
        if (inventory.items.stream().anyMatch(s->s.is(part)) || p.getOffhandItem().is(part)) {
            p.displayClientMessage(label("hint"),true);
            return;
        }
        var data=p.getPersistentData();
        long now=p.level().getGameTime();
        if (data.contains(GIFT) && now-data.getLong(GIFT)<1200) {
            p.displayClientMessage(label("recharge"),true);
            return;
        }
        Survey.inventory(p);
        if (inventory.getFreeSlot()<0 || !inventory.add(new ItemStack(part))) {
            p.displayClientMessage(label("full"),true);
            return;
        }
        data.putLong(GIFT,now);
        Survey.inventory(p);
        p.displayClientMessage(label("gift"),true);
    }
    // 一次交流只面向一名来访者，中途换手、断线或隔墙均会取消
    void respond(ServerLevel w) {
        if (remain==0) return;
        if (!(w.getEntity(recipient) instanceof ServerPlayer p) || !reachable(p)
                || !(mode()==2?p.getItemInHand(offered).is(Items.COMPASS):p.getItemInHand(offered).isEmpty())) {
            cancel();
            return;
        }
        var delta=p.position().subtract(position());
        float heading=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(Mth.approachDegrees(getYRot(),heading-(mode()==2?90:0),15));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        if (--remain==0) {
            if (mode()==2) present(p);
            cancel();
        }
    }
    @Override public void tick() {
        super.tick();
        previousArm=arm;
        arm=mode()==2?Math.min(8,arm+1):Math.max(0,arm-1);
        if (level() instanceof ServerLevel w) respond(w);
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            cancel();
            retreat=28;
            var source=hit.getSourcePosition();
            if (source!=null) drift=position().subtract(source).multiply(1,0,1).normalize();
        }
        return true;
    }
    boolean glide(Vec3 step) {
        var box=getBoundingBox().expandTowards(step);
        if (!ShimmerMoteColony.air(level(),box,this)) return false;
        if (level().dimension()==Cocoon.KEY)
            for (var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,0,box.minZ),BlockPos.containing(box.maxX,0,box.maxZ)))
                if (!Cocoon.island(q.getX(),q.getZ())) return false;
        move(MoverType.SELF,step);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        if (remain>0) return;
        if (drift.horizontalDistanceSqr()<.001) drift=Vec3.directionFromRotation(0,getYRot());
        if (!Double.isFinite(cruise) || Math.abs(cruise-getY())>2) cruise=getY()+.49;
        if (retreat==0 && (tickCount+getId())%57==0) drift=drift.yRot(random.nextFloat()*1.15f-.575f);
        if (w.dimension()==Cocoon.KEY && position().add(drift.scale(1.6)).horizontalDistanceSqr()>23*23)
            drift=new Vec3(-getX(),0,-getZ()).normalize().yRot(.69f);
        var horizontal=drift.scale(retreat>0?.145:.032);
        if (retreat>0) retreat--;
        double rise=Math.clamp(cruise+.115*Math.sin((tickCount+getId())*.06)-getY(),-.047,.047);
        if (!glide(horizontal.add(0,rise,0)) && !glide(horizontal)) drift=drift.yRot(2.28f);
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-drift.x,drift.z)),7));
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
    }

    // 记录只存于航标片，读数使用同维度坐标差，不搜索地形或加载目标区块
    static final class BearingChip extends Item {
        static final String DIM="QuasarDimension",POS="QuasarMark";
        BearingChip() { super(new Item.Properties().stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> text,TooltipFlag flag) {
            text.add(label("hint"));
        }
        static Component read(Player p,ItemStack chip) {
            String dimension=p.level().dimension().location().toString();
            if (p.isShiftKeyDown()) {
                CustomData.update(DataComponents.CUSTOM_DATA,chip,tag->{
                    tag.putString(DIM,dimension);
                    tag.putLong(POS,p.blockPosition().asLong());
                });
                return label("mark");
            }
            var tag=chip.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            if (!tag.contains(POS)) return label("blank");
            if (!tag.getString(DIM).equals(dimension)) return label("away");
            var mark=BlockPos.of(tag.getLong(POS));
            var delta=mark.subtract(p.blockPosition());
            int x=delta.getX(),y=delta.getY(),z=delta.getZ();
            long d=Math.round(Math.hypot(x,z));
            if (d<=1 && Math.abs(y)<=1) return label("here");
            if (Math.hypot(x,z)>=16) Wildlife.award(p,"last_beacon");
            int a=d==0?0:Math.round(Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-x,z))-p.getYRot()));
            var turn=d==0?label("vertical"):Math.abs(a)<6?label("ahead"):label(a<0?"left":"right",Math.abs(a));
            var height=y==0?label("level"):label(y>0?"up":"down",Math.abs(y));
            return label("bearing",turn,d,height);
        }
        @Override public InteractionResultHolder<ItemStack> use(Level world,Player user,InteractionHand hand) {
            var stack=user.getItemInHand(hand);
            if (user instanceof ServerPlayer p && !p.isSpectator()) {
                p.displayClientMessage(read(p,stack),true);
                p.getCooldowns().addCooldown(this,7);
            }
            return InteractionResultHolder.sidedSuccess(stack,world.isClientSide);
        }
    }
}
