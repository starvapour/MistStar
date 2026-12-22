package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.*;

@EventBusSubscriber(modid="miststar")
public final class HookedVine extends PathfinderMob {
    static final String ID="dune_hookvine", PIECE=ID+"_fragment";
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:tianhuang_barrens");
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(net.minecraft.core.registries.Registries.MOB_EFFECT,"miststar");
    private static final DeferredHolder<MobEffect, MobEffect> ROOTS=EFFECTS.register("hooked_roots",Roots::new);
    private static final EntityDataAccessor<Boolean> STUCK=SynchedEntityData.defineId(HookedVine.class,EntityDataSerializers.BOOLEAN);
    private int recovery,deflect,nextRustle;
    private float rolled;
    private Vec3 drift=Vec3.ZERO;
    private float spin,previous;
    static void register(IEventBus bus) { EFFECTS.register(bus); }
    static Holder<MobEffect> roots() { return ROOTS; }
    HookedVine(EntityType<? extends HookedVine> type,Level w) { super(type,w); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STUCK,false);
    }
    @Override public boolean isPushable() { return false; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.EVENTS; }
    @Override protected void pushEntities() {}
    @Override public float getPickRadius() { return .14f; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Recovery",recovery);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        recovery=Math.clamp(tag.getInt("Recovery"),0,240);
    }
    @Override public void tick() {
        super.tick();
        float distance=(float)Math.min(.25,Math.hypot(getX()-xo,getZ()-zo));
        if (level().isClientSide) {
            previous=spin;
            spin+=distance*209;
            if (spin>360) { spin-=360; previous-=360; }
        } else rollSound(distance);
    }
    // 按真实滚动距离发声，用独立的接地节奏避免消耗转向随机数
    void rollSound(float distance) {
        if (distance<.005f || !onGround() || caught() || isInWaterOrBubble() || isInLava()
                || isPassenger() || !isAlive()) return;
        rolled+=distance;
        if (rolled<.65f || tickCount<nextRustle) return;
        float variation=(float)Math.sin((tickCount+getId())*1.83);
        rolled=.10f*variation;
        nextRustle=tickCount+5;
        playSound(WildSound.HOOKVINE_ROLL.sound(),.085f+distance*.7f,.91f+distance+.04f*variation);
    }
    float rotation(float partial) { return previous+(spin-previous)*partial; }
    boolean caught() { return entityData.get(STUCK); }
    static boolean habitat(EntityType<HookedVine> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        return w.getBiome(p).is(HOME) && w.getBlockState(p.below()).is(BlockTags.SAND)
                && w.isEmptyBlock(p) && w.canSeeSky(p);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel server
                && server.getEntitiesOfClass(HookedVine.class,getBoundingBox().inflate(30),Entity::isAlive).size()>=3) return false;
        return super.checkSpawnRules(w,reason);
    }
    static boolean vulnerable(LivingEntity host) {
        if (!host.isAlive() || host.isSpectator() || host.isRemoved() || host.level().getDifficulty()==Difficulty.PEACEFUL) return false;
        if (host instanceof Player p) return !p.isCreative();
        if (!(host instanceof Animal a) || a.isBaby() || a.hasCustomName() || a.isLeashed() || a.isPersistenceRequired()
                || a.isPassenger() || a.isVehicle() || a instanceof AbstractHorse h && h.isTamed()
                || a instanceof TamableAnimal pet && pet.isTame()) return false;
        return a.getType()==Wildlife.SUN.get() || a.getType()==Wildlife.DEER.get()
                || a.getType()==Wildlife.VOLT.get() || a.getType()==Wildlife.LEAF.get();
    }
    private void contact(ServerLevel w) {
        for (var host:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(.07),HookedVine::vulnerable)) {
            if (host.hasEffect(roots()) || !hasLineOfSight(host)) continue;
            if (host.addEffect(new MobEffectInstance(roots(),320,0,false,true,true),this)) {
                playSound(SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,.42f,.72f);
                recovery=240;
                drift=position().subtract(host.position()).multiply(1,0,1).normalize().scale(.14);
                deflect=20;
                break;
            }
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && source.getSourcePosition()!=null) {
            drift=position().subtract(source.getSourcePosition()).multiply(1,0,1).normalize().scale(.20);
            deflect=18;
        }
        return true;
    }
    @Override protected void customServerAiStep() {
        var w=(ServerLevel)level();
        if (recovery>0) recovery--;
        if (recovery==0 && tickCount%4==0) contact(w);
        if (deflect>0) deflect--;
        else if (tickCount%12==0 || drift.lengthSqr()<.0001) {
            double time=(w.getGameTime()%144000)*Math.PI/72000;
            double wind=time*31+Math.sin(time*53)*.7;
            double speed=.085+.04*Math.sin(time*193+getId()*.51);
            drift=new Vec3(Math.cos(wind)*speed,0,Math.sin(wind)*speed);
        }
        var dest=BlockPos.containing(position().add(drift.scale(6)));
        boolean stopped=isInWaterOrBubble() || !w.hasChunkAt(dest) || !w.getFluidState(dest).isEmpty();
        if (horizontalCollision) {
            drift=drift.yRot((random.nextBoolean()?1:-1)*1.85f);
            deflect=36;
            stopped=true;
        }
        entityData.set(STUCK,stopped);
        var v=stopped?Vec3.ZERO:drift;
        setDeltaMovement(v.x,getDeltaMovement().y,v.z);
        if (v.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            yHeadRot=yBodyRot=getYRot();
        }
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!stack.is(Items.GLASS_BOTTLE) || !isAlive()) return super.mobInteract(player,hand);
        if (!level().mayInteract(player,blockPosition())) return InteractionResult.FAIL;
        if (!level().isClientSide) {
            var bottle=new ItemStack(Wildlife.get(ID));
            if (hasCustomName()) bottle.set(DataComponents.CUSTOM_NAME,getCustomName());
            player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,bottle));
            playSound(SoundEvents.BOTTLE_FILL,.7f,1.1f);
            discard();
            Wildlife.award(player,"wind_in_glass");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    static final class Bottle extends Item {
        Bottle() { super(new Properties().stacksTo(1)); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getPlayer();
            var w=ctx.getLevel();
            var face=ctx.getClickedFace();
            var pos=ctx.getClickedPos().relative(face);
            var held=ctx.getItemInHand();
            if (p==null || w.isOutsideBuildHeight(pos) || !w.hasChunkAt(pos) || !w.isEmptyBlock(pos)
                    || !w.mayInteract(p,pos) || !p.mayUseItemAt(pos,face,held)
                    || !w.getBlockState(pos.below()).isFaceSturdy(w,pos.below(),Direction.UP)) return InteractionResult.FAIL;
            var box=Wildlife.VINE.get().getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
            if (!w.noCollision(box) || !w.getEntities(p,box,e->e instanceof LivingEntity).isEmpty()
                    || p.getBoundingBox().intersects(box)) return InteractionResult.FAIL;
            if (w instanceof ServerLevel level) {
                var vine=Wildlife.VINE.get().create(level);
                vine.moveTo(Vec3.atBottomCenterOf(pos));
                vine.recovery=100;
                vine.setCustomName(held.get(DataComponents.CUSTOM_NAME));
                if (!w.addFreshEntity(vine)) return InteractionResult.FAIL;
                if (!p.isCreative()) p.setItemInHand(ctx.getHand(),new ItemStack(Items.GLASS_BOTTLE));
                vine.playSound(SoundEvents.BOTTLE_EMPTY,.7f,1);
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }

    static final class Roots extends MobEffect {
        Roots() { super(MobEffectCategory.HARMFUL,0x79af41); }
        @Override public boolean shouldApplyEffectTickThisTick(int duration,int amplifier) { return duration%20==0; }
        @Override public boolean applyEffectTick(LivingEntity e,int amplifier) {
            if (!vulnerable(e)) return false;
            var effect=e.getEffect(roots());
            if (effect!=null && effect.getDuration()<=160 && !e.level().isClientSide) {
                float damage=e instanceof Player?Math.min(1,e.getHealth()-1):5;
                if (damage>0) {
                    e.getPersistentData().putBoolean("miststar:root_damage",true);
                    try { e.hurt(e.damageSources().magic(),damage); }
                    finally { e.getPersistentData().remove("miststar:root_damage"); }
                }
            }
            return true;
        }
    }
    @SubscribeEvent
    public static void compost(LivingDropsEvent e) {
        var host=e.getEntity();
        if (host instanceof Player || !host.getPersistentData().getBoolean("miststar:root_damage") || !e.getSource().is(net.minecraft.world.damagesource.DamageTypes.MAGIC)) return;
        int food=0;
        for (var iter=e.getDrops().iterator();iter.hasNext();) {
            var drop=iter.next();
            if (drop.getItem().has(DataComponents.FOOD)) { food++; iter.remove(); }
        }
        if (food>0) e.getDrops().add(new ItemEntity(host.level(),host.getX(),host.getY(),host.getZ(),new ItemStack(Items.BONE_MEAL,food)));
    }
    static boolean clear(Player player,LivingEntity host,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!stack.is(Items.SHEARS) || !host.hasEffect(roots()) || !host.level().mayInteract(player,host.blockPosition())) return false;
        if (!host.level().isClientSide && host.removeEffect(roots())) {
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            host.playSound(SoundEvents.SHEEP_SHEAR,.7f,1.06f);
            Wildlife.award(player,"pull_the_roots");
        }
        return true;
    }
    @SubscribeEvent
    public static void snip(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof LivingEntity host && clear(event.getEntity(),host,event.getHand())) {
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }
    @SubscribeEvent
    public static void self(PlayerInteractEvent.RightClickItem event) {
        if (clear(event.getEntity(),event.getEntity(),event.getHand())) {
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }
}
