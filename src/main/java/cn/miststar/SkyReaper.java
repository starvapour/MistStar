package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

final class SkyReaper extends FlyingMob {
    static final String ID="pale_hover_orb", REMAINS=ID+"_magnetic_core";
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(net.minecraft.core.registries.Registries.MOB_EFFECT,"miststar");
    private static final DeferredHolder<MobEffect, MobEffect> SCENT=EFFECTS.register("blood_scent",Scent::new);
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(SkyReaper.class,EntityDataSerializers.BYTE);
    private static final ResourceLocation VAULT=ResourceLocation.parse("miststar:cloud_vault");
    private static final ResourceLocation CAVE=ResourceLocation.parse("miststar:deep_caverns");
    private static final ResourceLocation ICE=ResourceLocation.parse("miststar:polar_ice");
    private static final ResourceLocation SNOW=ResourceLocation.parse("miststar:snow_grove");
    static final byte HOVER=0,FOCUS=1,DIVE=2,RISE=3;
    private int remaining,cooldown=34,search,drift;
    private LivingEntity quarry;
    private AmbushAnimal trappedBy;
    private IceLittoralGel shoreTrap;
    void trap(IceLittoralGel gel) { shoreTrap=gel; }
    void trap(AmbushAnimal gel) { trappedBy=gel; }
    private Vec3 motion=Vec3.ZERO;

    static void register(IEventBus bus) { EFFECTS.register(bus); }
    static Holder<MobEffect> scent() { return SCENT; }
    static final class Scent extends MobEffect {
        Scent() { super(MobEffectCategory.HARMFUL,0x9c2038); }
        @Override public boolean shouldApplyEffectTickThisTick(int duration,int amplifier) { return duration%5==0; }
        @Override public boolean applyEffectTick(LivingEntity host,int amplifier) {
            if (host.level().isClientSide) return true;
            // 水下新伤只留下短时气味，飞空镰的出血仍可入水洗去
            var wound=host.getEffect(scent());
            if (wound!=null && wound.isAmbient() && DayNightEcology.active(host.level())) return host.isInWater();
            if (!vulnerable(host)) return false;
            if (host.isEyeInFluid(FluidTags.WATER)) {
                if (host instanceof Player p) Wildlife.award(p,"washed_away");
                return false;
            }
            var tag=host.getEffect(scent());
            if (tag!=null && (tag.getDuration()==560 || tag.getDuration()==520))
                host.hurt(MistDamage.REAPER_BLEED.source(host.level()),1);
            return true;
        }
    }

    SkyReaper(EntityType<? extends SkyReaper> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,HOVER);
    }
    byte mode() { return entityData.get(MODE); }
    @Override public float getPickRadius() { return .14f; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    static boolean habitat(EntityType<SkyReaper> kind,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        var here=w.getBiome(p);
        if (here.is(VAULT)) return reason==MobSpawnType.NATURAL && p.getY()>=216
                && DayNightEcology.night(w.getLevel()) && w.isEmptyBlock(p)
                && p.getY()>=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())+120;
        var top=w.getBiome(p.atY(192));
        if (!top.is(ICE) && !top.is(SNOW)) return false;
        if (here.is(CAVE)) {
            if (w.canSeeSky(p)) return false;
        } else if ((!here.is(SNOW) && !here.is(ICE)) || !w.canSeeSky(p.above(2))) return false;
        var floor=p.below();
        var state=w.getBlockState(floor);
        if (!state.isFaceSturdy(w,floor,Direction.UP) && !state.is(net.minecraft.world.level.block.Blocks.SNOW)) return false;
        for (int i=0;i<3;i++) {
            var at=p.above(i);
            if (!w.getFluidState(at).isEmpty() || !w.getBlockState(at).getCollisionShape(w,at).isEmpty()) return false;
        }
        return w.getEntitiesOfClass(SkyReaper.class,new AABB(p).inflate(32),Entity::isAlive).size()<4;
    }
    private static boolean vulnerable(LivingEntity e) {
        if (!e.isAlive() || e.isSpectator() || e.level().getDifficulty()==Difficulty.PEACEFUL) return false;
        if (e instanceof Player p) return !p.isCreative();
        if (e.hasCustomName() || e instanceof TamableAnimal a && a.isTame()) return false;
        return e instanceof Animal && (e.getBbHeight()>=1.2f || e.getBbWidth()>=1.25f);
    }
    private boolean canFollow(LivingEntity e) {
        if (e instanceof Player && DayNightEcology.active(level())) return false;
        return e.level()==level() && vulnerable(e) && !e.isEyeInFluid(FluidTags.WATER)
                && distanceToSqr(e)<(e.hasEffect(scent())?576:144) && hasLineOfSight(e);
    }
    private Vec3 aim(LivingEntity e) {
        return e.position().add(0,e.getBbHeight()*.65,0);
    }
    private void rise(int ticks) {
        quarry=null;
        entityData.set(MODE,RISE);
        remaining=14;
        cooldown=ticks;
        motion=new Vec3(motion.x*.16,.29,motion.z*.16);
        drift=0;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) rise(80);
        return true;
    }
    private void findMeal(ServerLevel w) {
        var area=getBoundingBox().inflate(24);
        quarry=w.getEntitiesOfClass(LivingEntity.class,area,this::canFollow).stream()
                .min(Comparator.comparingDouble(e->distanceToSqr(e)-(e.hasEffect(scent())?600:0))).orElse(null);
        if (quarry!=null && quarry.hasEffect(scent())) return;
        if (!w.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) return;
        for (var meat:w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(5),
                e->e.isAlive() && e.getAge()<600 && e.getOwner()==null && (e.getItem().is(Wildlife.get("sunback")) || e.getItem().is(Wildlife.get("leafback"))))) {
            if (!hasLineOfSight(meat) || meat.isInWater()) continue;
            quarry=null;
            if (distanceToSqr(meat)<1) {
                meat.getItem().shrink(1);
                if (meat.getItem().isEmpty()) meat.discard();
                heal(2);
                rise(160);
            } else {
                motion=meat.position().subtract(position()).normalize().scale(.28);
                drift=search=5;
            }
            break;
        }
    }
    private void strike(ServerLevel w) {
        var target=quarry;
        if (target.hurt(damageSources().mobAttack(this),DayNightEcology.active(w)?CombatTiers.damage(this):3)) bleed(target);
        rise(115+random.nextInt(45));
    }
    void bleed(LivingEntity target) {
        if (target.isAlive() && isAlive()) {
            boolean fresh=!target.hasEffect(scent());
            target.addEffect(new MobEffectInstance(scent(),600,0,false,false,true),this);
            if (fresh && target instanceof Player player)
                player.displayClientMessage(Component.translatable("scent.miststar.wash"),true);
            heal(1);
        }
    }
    private void steer(ServerLevel w) {
        if (cooldown>0) cooldown--;
        if (mode()==RISE) {
            if (--remaining==0 || verticalCollision) { entityData.set(MODE,HOVER); motion=Vec3.ZERO; }
            return;
        }
        if (mode()==DIVE || mode()==FOCUS) {
            if (quarry==null || !canFollow(quarry)) { rise(52); return; }
            if (mode()==FOCUS) {
                if (--remaining>0) return;
                motion=aim(quarry).subtract(position()).normalize().scale(.92);
                entityData.set(MODE,DIVE);
                remaining=16;
            }
            if (--remaining<0 || horizontalCollision || verticalCollision) { rise(56); return; }
            w.sendParticles(ParticleTypes.WHITE_ASH,getX(),getY()+.21,getZ(),2,.04,.04,.04,.01);
            return;
        }
        if (cooldown==0 && --search<=0) {
            search=12;
            findMeal(w);
            if (mode()!=HOVER) return;
        }
        if (quarry!=null) {
            if (!canFollow(quarry)) { quarry=null; drift=0; return; }
            var delta=aim(quarry).subtract(position());
            if (delta.lengthSqr()<100) {
                motion=Vec3.ZERO;
                entityData.set(MODE,FOCUS);
                remaining=14;
            } else motion=delta.normalize().scale(.28);
            return;
        }
        if (--drift<=0 || horizontalCollision || verticalCollision) {
            drift=16+random.nextInt(32);
            var p=blockPosition();
            double up=!w.isEmptyBlock(p.below(2)) || !w.isEmptyBlock(p.below())?.12:
                    p.getY()>=216 && w.getBiome(p).is(VAULT)?0:w.isEmptyBlock(p.below(5))?-.065:0;
            motion=new Vec3(random.nextDouble()-.5,0,random.nextDouble()-.5).scale(.17).add(0,up,0);
        }
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (shoreTrap!=null && !shoreTrap.holds(this)) shoreTrap=null;
        if (trappedBy!=null && !trappedBy.holds(this)) trappedBy=null;
        if (isInWater()) {
            if (mode()!=RISE) rise(60);
            if (trappedBy!=null || shoreTrap!=null) {
                move(MoverType.SELF,getDeltaMovement().scale(.4));
                return;
            }
            motion=new Vec3(0,.14,0);
        } else if (DiveCombat.travel(this)) {
            quarry=null;
            motion=Vec3.ZERO;
            entityData.set(MODE,DiveCombat.diving(this)?DIVE:HOVER);
            return;
        } else steer(w);
        var next=BlockPos.containing(position().add(motion));
        if (!w.hasChunkAt(next)) { rise(40); return; }
        var before=position();
        move(MoverType.SELF,motion);
        setDeltaMovement(Vec3.ZERO);
        if (mode()==DIVE && quarry!=null && hasLineOfSight(quarry)) {
            var hit=quarry.getBoundingBox().inflate(.28);
            if (hit.contains(before) || hit.clip(before,position()).isPresent()) strike(w);
        }
        var gaze=quarry!=null?aim(quarry).subtract(position()):motion;
        if (gaze.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-gaze.x,gaze.z)));
            yBodyRot=yHeadRot=getYRot();
        }
    }
}
