package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;

final class AmbushAnimal extends WaterAnimal {
    static final String GEL="deep_gel_creature", NEEDLE="abyssal_needle_swimmer";
    static final String FILM=GEL+"_film", REMAINS=NEEDLE+"_venom_spine";
    private static final EntityDataAccessor<Boolean> HOLDING=SynchedEntityData.defineId(AmbushAnimal.class,EntityDataSerializers.BOOLEAN);
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private LivingEntity caught;
    private Vec3 velocity=Vec3.ZERO;
    private int search,rest,hold,windup,dash,drift;

    AmbushAnimal(EntityType<? extends AmbushAnimal> type,Level world) { super(type,world); }
    boolean gel() { return getType()==Wildlife.GEL.get(); }
    boolean holds(LivingEntity e) { return caught==e && isAlive() && e.level()==level(); }
    boolean holding() { return entityData.get(HOLDING); }
    boolean primed() { return windup>0; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(HOLDING,false);
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public float getPickRadius() { return gel()?0:.115f; }
    @Override public boolean isPushable() { return !gel() && dash==0; }
    @Override public boolean isPushedByFluid() { return !gel() && dash==0; }
    private static boolean rock(ServerLevelAccessor w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        var b=w.getBlockState(p);
        return b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Blocks.GRAVEL) || b.is(Blocks.TUFF);
    }
    static boolean habitat(EntityType<AmbushAnimal> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=type==Wildlife.GEL.get() && OceanSquid.surfaceHunt(w.getLevel())?3:9;
        if (!w.isWaterAt(p) || w.getSeaLevel()-p.getY()<depth) return false;
        if (type==Wildlife.GEL.get()) {
            for (int dy=0;dy<3;dy++) for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
                var b=p.offset(dx,dy,dz);
                if (!w.hasChunkAt(b) || !w.isWaterAt(b)) return false;
            }
            return true;
        }
        if (!w.isWaterAt(p.above())) return false;
        for (var side:Direction.Plane.HORIZONTAL) if (rock(w,p.relative(side))) return true;
        for (int i=1;i<=3;i++) {
            var below=p.below(i);
            if (!w.isWaterAt(below)) return rock(w,below);
        }
        return false;
    }

    private boolean prey(LivingEntity e) {
        if (e==this || !e.isAlive() || e.isRemoved() || e.level()!=level() || e.isSpectator()) return false;
        if (gel() && e instanceof Player p && DayNightEcology.active(level()))
            return OceanSquid.waterTarget(p) && MiststarAggro.eligible(this,p);
        if (!e.isInWater()) return false;
        if (e instanceof Player p) return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL;
        if (e.hasCustomName() || e instanceof TamableAnimal || e instanceof Bucketable fish && fish.fromBucket()) return false;
        if (!gel() && e==getTarget() && DayNightEcology.active(level()) && e.hasEffect(SkyReaper.scent())) return true;
        if (e instanceof SkyReaper) return gel();
        return e instanceof WaterAnimal && !(e instanceof AmbushAnimal) && e.getBbWidth()<2.4f && e.getBbHeight()<2.4f;
    }
    private boolean exposed(LivingEntity e) {
        // Solid rock breaks water contact, even though the needle has no eyes.
        return level().clip(new ClipContext(getBoundingBox().getCenter(),e.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private void release(int recovery) {
        caught=null;
        entityData.set(HOLDING,false);
        hold=windup=dash=0;
        rest=recovery;
        velocity=Vec3.ZERO;
        drift=0;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            release(gel()?70:90);
            var attacker=source.getEntity();
            if (attacker!=null) {
                velocity=position().subtract(attacker.position()).normalize().scale(gel()?.035:.22);
                drift=gel()?15:10;
            }
        }
        return true;
    }
    private boolean touches(LivingEntity e) {
        if (e instanceof Player p && p.isPassenger() && OceanSquid.waterTarget(p))
            return getBoundingBox().expandTowards(0,.65,0).intersects(p.getBoundingBox());
        return getBoundingBox().intersects(e.getBoundingBox());
    }
    private void capture(LivingEntity e) {
        if (e instanceof SkyReaper bug) bug.trap(this);
        caught=e;
        entityData.set(HOLDING,true);
        velocity=Vec3.ZERO;
    }
    private void engulf(ServerLevel w) {
        if (caught!=null) {
            if (!prey(caught) || !touches(caught) || !exposed(caught)) {
                release(35);
                return;
            }
            var pull=getBoundingBox().getCenter().subtract(caught.getBoundingBox().getCenter());
            if (pull.lengthSqr()>1) pull=pull.normalize();
            caught.setDeltaMovement(caught.getDeltaMovement().scale(.46).add(pull.scale(.052)));
            if (caught instanceof Player) caught.hurtMarked=true;
            if (hold%10==0) {
                FieldEffects.ambush(caught,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,16,2,false,false,true));
                if (hold>=40) caught.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,35,0,false,false,true),this);
            }
            if (hold>0 && hold%20==0) {
                var victim=caught;
                victim.hurt(damageSources().mobAttack(this),2);
                // Counterattacks can release the grip inside hurt().
                if (caught==null) return;
                if (!victim.isAlive()) { release(160); return; }
                playSound(SoundEvents.FIRE_EXTINGUISH,.16f,1.7f);
            }
            if (++hold>=120) release(80);
            return;
        }
        if (rest==0 && --search<=0) {
            search=6;
            if (getTarget() instanceof Player p && touches(p) && prey(p) && exposed(p)) {
                capture(p);
                return;
            }
            for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().deflate(.08),this::prey)) {
                if (!exposed(e)) continue;
                capture(e);
                return;
            }
        }
        // 只在未包裹猎物且未受击退避时追踪，接触后仍走原有腐蚀与挣脱计时
        if (rest==0 && getTarget() instanceof Player p && prey(p) && exposed(p)) {
            velocity=p.position().subtract(getBoundingBox().getCenter()).normalize().scale(.085);
            drift=0;
            return;
        }
        if (--drift<=0 || horizontalCollision || verticalCollision) {
            double angle=random.nextDouble()*Math.PI*2;
            double dy=w.isWaterAt(blockPosition().above(4))?random.nextDouble()*.008-.004:-.008;
            if (DayNightEcology.active(w)) {
                int depth=w.getSeaLevel()-blockPosition().getY();
                if (DayNightEcology.night(w) && depth>5 && w.isWaterAt(blockPosition().above(4))) dy=.025;
                else if (!DayNightEcology.night(w) && depth<10 && w.isWaterAt(blockPosition().below())) dy=-.025;
            }
            velocity=new Vec3(Math.sin(angle)*.007,dy,Math.cos(angle)*.007);
            drift=90+random.nextInt(60);
        }
    }
    private static boolean covered(LivingEntity victim) {
        for (var slot:SLOTS) {
            if (!(victim.getItemBySlot(slot).getItem() instanceof ArmorItem piece)
                    || piece.getEquipmentSlot()!=slot || piece.getDefense()<=0) return false;
        }
        return true;
    }
    void strike(LivingEntity e) {
        if (covered(e)) {
            playSound(SoundEvents.ARMOR_EQUIP_IRON.value(),.4f,1.5f);
        } else if (e.hurt(damageSources().mobAttack(this),e instanceof Player?CombatTiers.damage(this):12)) {
            if (!DayNightEcology.active(level())) e.addEffect(new MobEffectInstance(Conditions.venom(),160),this);
            FieldEffects.ambush(e,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,36,2));
        }
        release(140);
    }
    private void lunge(ServerLevel w) {
        if (windup>0) {
            if ((windup&2)==0) w.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),3,.04,.05,.04,.01);
            if (--windup==0) dash=9;
            return;
        }
        if (dash>0) {
            var start=getBoundingBox().getCenter();
            var end=start.add(velocity);
            var wall=w.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            var stop=wall.getLocation();
            LivingEntity hit=null;
            double nearest=Double.POSITIVE_INFINITY;
            for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().expandTowards(velocity),this::prey)) {
                var box=e.getBoundingBox().inflate(.045);
                var p=box.contains(start)?start:box.clip(start,stop).orElse(null);
                if (p==null || !exposed(e)) continue;
                double d=start.distanceToSqr(p);
                if (d<nearest) { hit=e; nearest=d; }
            }
            if (hit!=null) { strike(hit); return; }
            if (wall.getType()!=net.minecraft.world.phys.HitResult.Type.MISS || --dash==0) { release(85); return; }
            w.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),1,0,0,0,.01);
            return;
        }
        if (drift>0) { drift--; return; }
        velocity=Vec3.ZERO;
        var pursuit=rest==0?EcologyLink.swimToward(this,.19):null;
        if (pursuit!=null && distanceToSqr(getTarget())>16) {
            velocity=pursuit;
            return;
        }
        if (rest==0 && --search<=0) {
            search=18+random.nextInt(10);
            LivingEntity target=pursuit!=null && prey(getTarget()) && exposed(getTarget())?getTarget():null;
            double best=4.6*4.6;
            if (target==null) for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(4.6),this::prey)) {
                double distance=distanceToSqr(e);
                if (distance<best && exposed(e)) { target=e; best=distance; }
            }
            if (target!=null) {
                velocity=target.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()).normalize().scale(.72);
                windup=12;
                return;
            }
        }
        if (!rock(w,blockPosition().below())) {
            for (var side:Direction.Plane.HORIZONTAL) if (rock(w,blockPosition().relative(side))) return;
            velocity=new Vec3(0,-.045,0);
        }
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) {
            if (isEffectiveAi()) release(20);
            super.travel(input);
            return;
        }
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        if (rest>0) rest--;
        if (gel()) engulf(w); else lunge(w);
        if (velocity.horizontalDistanceSqr()>.000001) {
            setYRot((float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)));
            yBodyRot=yHeadRot=getYRot();
            setXRot((float)-Math.toDegrees(Math.atan2(velocity.y,velocity.horizontalDistance())));
        } else setXRot(0);
        setDeltaMovement(windup>0?Vec3.ZERO:velocity);
        move(MoverType.SELF,getDeltaMovement());
    }

    static final class Film extends Item {
        Film() { super(new Properties()); }
        @Override public InteractionResult useOn(UseOnContext c) {
            var w=c.getLevel();
            var pos=c.getClickedPos();
            var player=c.getPlayer();
            var stack=c.getItemInHand();
            var clean=WeatheringCopper.getPrevious(w.getBlockState(pos));
            if (clean.isEmpty()) return InteractionResult.PASS;
            if (player==null || !w.mayInteract(player,pos) || !player.mayUseItemAt(pos,c.getClickedFace(),stack))
                return InteractionResult.FAIL;
            if (!w.isClientSide) {
                if (!w.setBlock(pos,clean.get(),3)) return InteractionResult.FAIL;
                w.levelEvent(3005,pos,0);
                w.playSound(null,pos,SoundEvents.AXE_SCRAPE,net.minecraft.sounds.SoundSource.BLOCKS,.8f,1.15f);
                stack.consume(1,player);
                Wildlife.award(player,"clear_copper");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
