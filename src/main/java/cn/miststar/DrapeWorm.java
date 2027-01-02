package cn.miststar;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class DrapeWorm extends WaterAnimal {
    static final String ID="cave_drape_worm", SAMPLE=ID+"_filter_ribbon";
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    static final ResourceLocation ABYSS=ResourceLocation.parse("miststar:abyss");
    private static final EntityDataAccessor<Direction> WALL=SynchedEntityData.defineId(DrapeWorm.class,EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Boolean> PROJECT=SynchedEntityData.defineId(DrapeWorm.class,EntityDataSerializers.BOOLEAN);
    private int alarm,rest;
    private boolean seedSchool;

    DrapeWorm(EntityType<? extends DrapeWorm> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WALL,Direction.SOUTH);
        b.define(PROJECT,false);
    }
    Direction wall() { return entityData.get(WALL); }
    boolean projecting() { return entityData.get(PROJECT); }
    @Override public AABB getBoundingBoxForCulling() {
        return projecting()?getBoundingBox().inflate(3):getBoundingBox().inflate(.2);
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected void pushEntities() {}
    @Override public int getMaxSpawnClusterSize() { return 1; }

    static Direction support(LevelReader w,BlockPos p) {
        if (!w.getBlockState(p).is(Blocks.WATER)) return null;
        for (var dir:Direction.Plane.HORIZONTAL) {
            var q=p.relative(dir);
            if (w.hasChunkAt(q) && w.getBlockState(q).isFaceSturdy(w,q,dir.getOpposite())) return dir;
        }
        return null;
    }
    static boolean marine(LevelReader w,BlockPos p) {
        var here=w.getBiome(p);
        if (here.is(ISLES) || here.is(ABYSS)) return true;
        if (!here.is(GlowEyeVulture.CAVE)) return false;
        var top=w.getBiome(p.atY(w.getSeaLevel()));
        return top.is(ISLES) || top.is(ABYSS);
    }
    static boolean habitat(EntityType<DrapeWorm> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (p.getY()>=w.getSeaLevel()-2 || !marine(w,p) || w.canSeeSkyFromBelowWater(p)) return false;
        var wall=support(w,p);
        return wall!=null && w.isWaterAt(p.relative(wall.getOpposite()));
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel s) {
            if (!s.getEntitiesOfClass(DrapeWorm.class,getBoundingBox().inflate(10),Entity::isAlive).isEmpty()) return false;
            seedSchool=true;
        }
        return super.checkSpawnRules(w,reason);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return support(w,blockPosition())!=null && w.isUnobstructed(this);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        setDeltaMovement(Vec3.ZERO);
        var dir=support(level(),blockPosition());
        if (dir==null) {
            if (!isNoGravity()) move(MoverType.SELF,new Vec3(0,-.08,0));
            return;
        }
        entityData.set(WALL,dir);
        var target=Vec3.atBottomCenterOf(blockPosition()).add(Vec3.atLowerCornerOf(dir.getNormal()).scale(.30));
        if (position().distanceToSqr(target)>.00001) setPos(target);
    }

    private List<MirageBeast> school() {
        return level().getEntitiesOfClass(MirageBeast.class,getBoundingBox().inflate(7),
                fish->fish.isAlive() && fish.isInWater() && hasLineOfSight(fish));
    }
    private void seed(ServerLevel w) {
        var origin=blockPosition();
        var outward=wall().getOpposite();
        int count=w.getEntitiesOfClass(MirageBeast.class,getBoundingBox().inflate(16),Entity::isAlive).size();
        for (int i=0;i<6 && count<3;i++) {
            var p=origin.relative(outward,1+i/3).relative(outward.getClockWise(),i%3-1);
            if (!w.hasChunkAt(p) || !w.getBlockState(p).is(Blocks.WATER)) continue;
            var fish=Wildlife.MIRAGE.get().create(w);
            fish.moveTo(Vec3.atCenterOf(p));
            if (hasLineOfSight(fish) && fish.checkSpawnObstruction(w) && w.addFreshEntity(fish)) count++;
        }
    }
    void silence() {
        alarm=0;
        rest=200;
        entityData.set(PROJECT,false);
    }
    void warnSchool() {
        if (rest>0 || alarm>0) return;
        var group=school().stream().filter(MirageBeast::ready).toList();
        if (group.size()<2) return;
        alarm=120;
        entityData.set(PROJECT,true);
        for (var fish:group) fish.hide(this);
    }
    @Override protected void customServerAiStep() {
        if (rest>0) rest--;
        if (alarm>0 && --alarm==0) silence();
        if (seedSchool && tickCount>=2) {
            seedSchool=false;
            if (support(level(),blockPosition())!=null) seed((ServerLevel)level());
        }
        if ((tickCount+getId())%10!=0) return;
        if (support(level(),blockPosition())==null) {
            if (projecting()) silence();
            return;
        }
        if (tickCount%400<10 && getHealth()<getMaxHealth()) heal(1);
        if (alarm>0) {
            if (school().stream().filter(b->b.projectsFor(this)).limit(2).count()<2) silence();
        } else if (rest==0) {
            var entrance=getBoundingBox().inflate(.55,1.1,.55)
                    .expandTowards(Vec3.atLowerCornerOf(wall().getOpposite().getNormal()).scale(2.3));
            var intruders=level().getEntitiesOfClass(LivingEntity.class,entrance,
                    e->e.isAlive() && !e.isSpectator() && e.isInWater() && !(e instanceof DrapeWorm || e instanceof MirageBeast)
                            && hasLineOfSight(e));
            if (!intruders.isEmpty()) {
                warnSchool();
                if (projecting()) for (var e:intruders) if (e instanceof Player player)
                    player.displayClientMessage(Component.translatable("mirage.miststar.brush"),true);
            }
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) warnSchool();
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty()) return super.mobInteract(player,hand);
        if (!isInWater() || !player.isInWater() || !level().mayInteract(player,blockPosition())) return InteractionResult.PASS;
        if (!level().isClientSide && rest<=0) echo((ServerLevel)level(),player,this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private static boolean echo(ServerLevel w,Player player,LivingEntity origin) {
        var area=origin.getBoundingBox().inflate(10);
        var targets=w.getEntitiesOfClass(WaterAnimal.class,area,e->e.isAlive() && e.isInWater() && e.distanceToSqr(origin)<=100);
        if (targets.isEmpty()) return false;
        // 先记录投影，解除蜃兽伪装也会令对应帘虫停止投影。
        boolean broken=targets.stream().anyMatch(e->e instanceof DrapeWorm worm && worm.projecting()
                || e instanceof MirageBeast fish && fish.hidden());
        for (var e:targets) {
            if (e instanceof DrapeWorm worm) worm.silence();
            if (e instanceof MirageBeast fish) fish.reveal();
            e.addEffect(new MobEffectInstance(MobEffects.GLOWING,120,0,false,false),player);
        }
        if (broken) Wildlife.award(player,"sound_over_light");
        player.displayClientMessage(Component.translatable("mirage.miststar.echo",targets.size()),true);
        w.playSound(null,origin.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.6f,1.8f);
        w.sendParticles(ParticleTypes.BUBBLE,origin.getX(),origin.getY()+.25,origin.getZ(),14,.32,.24,.32,.03);
        return true;
    }
    static final class Ribbon extends Item {
        Ribbon() { super(new Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (!player.isUnderWater()) return InteractionResultHolder.pass(stack);
            if (!w.isClientSide && echo((ServerLevel)w,player,player)) {
                stack.consume(1,player);
                player.getCooldowns().addCooldown(this,40);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
