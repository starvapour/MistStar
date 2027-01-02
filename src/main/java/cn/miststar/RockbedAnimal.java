package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class RockbedAnimal extends WaterAnimal {
    static final String DISC="rockbed_disc_starfish", WORM="longbody_twistworm";
    private static final EntityDataAccessor<Boolean> TUCK=SynchedEntityData.defineId(RockbedAnimal.class,EntityDataSerializers.BOOLEAN);
    private int hunger, retreat, clamp, rest, search;
    private boolean divided;
    private RockbedAnimal prey;
    private Vec3 heading=Vec3.ZERO;

    RockbedAnimal(EntityType<? extends RockbedAnimal> type,Level level) { super(type,level); }
    boolean disc() { return getType()==Wildlife.DISC.get(); }
    boolean curled() { return entityData.get(TUCK); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TUCK,false);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Hunger",hunger);
        tag.putBoolean("Divided",divided);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        hunger=Math.clamp(tag.getInt("Hunger"),0,24000);
        divided=tag.getBoolean("Divided");
    }
    static boolean habitat(EntityType<RockbedAnimal> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return rockFloor(w,p);
    }
    static boolean rockFloor(ServerLevelAccessor w,BlockPos p) {
        if (w.getSeaLevel()-p.getY()<8 || !w.isWaterAt(p) || !w.isWaterAt(p.above())) return false;
        for (int h=1;h<=4;h++) {
            var b=w.getBlockState(p.below(h));
            if (b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Blocks.GRAVEL) || b.is(Blocks.TUFF)) return true;
            if (!w.isWaterAt(p.below(h))) return false;
        }
        return false;
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }

    @Override public boolean hurt(DamageSource source,float damage) {
        if (level().isClientSide || !isAlive() || damage<=0 || isInvulnerableTo(source)) return false;
        if (disc() && damage>=getHealth() && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypes.STARVE)
                && !source.is(DamageTypes.GENERIC_KILL) && !source.is(DamageTypes.FELL_OUT_OF_WORLD)
                && !source.is(DamageTypes.DROWN)) {
            if (rest>0) return false;
            rest=80;
            setHealth(getMaxHealth()*.5f);
            if (!divided && isInWater() && level() instanceof ServerLevel w
                    && w.getEntitiesOfClass(RockbedAnimal.class,getBoundingBox().inflate(8),a->a.disc() && a.isAlive()).size()<4) {
                for (var direction:Direction.Plane.HORIZONTAL) {
                    var pos=blockPosition().relative(direction);
                    if (!w.hasChunkAt(pos) || !w.isWaterAt(pos)) continue;
                    var child=Wildlife.DISC.get().create(w);
                    child.moveTo(Vec3.atBottomCenterOf(pos));
                    if (!w.noCollision(child)) continue;
                    child.divided=true;
                    child.hunger=hunger;
                    child.setHealth(child.getMaxHealth()*.5f);
                    if (w.addFreshEntity(child)) divided=true;
                    break;
                }
            }
            return true;
        }
        boolean hurt=super.hurt(source,damage);
        if (hurt) {
            rest=disc()?35:55;
            if (!disc()) { prey=null; retreat=18; }
        }
        return hurt;
    }

    private Vec3 forage() {
        if (++hunger>=24000 && tickCount%40==0) hurt(damageSources().starve(),2);
        if (rest>0 || clamp>0) return Vec3.ZERO;
        if (--search<=0) {
            search=35+random.nextInt(24);
            if (hunger<22000 && getHealth()<getMaxHealth()) heal(1);
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360).scale(.008);
            for (var scrap:level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(2,1,2),
                    it->it.isInWater() && it.getItem().is(ItemTags.FISHES) && it.getAge()>20)) {
                if (!hasLineOfSight(scrap)) continue;
                if (getBoundingBox().inflate(.04).intersects(scrap.getBoundingBox())) {
                    var left=scrap.getItem().copy();
                    left.shrink(1);
                    if (left.isEmpty()) scrap.discard(); else scrap.setItem(left);
                    hunger=0;
                    rest=160;
                    return Vec3.ZERO;
                }
                heading=scrap.position().subtract(position()).normalize().scale(.018);
                search=6;
                break;
            }
        }
        return heading;
    }
    private Vec3 ambush() {
        if (clamp>0) return Vec3.ZERO;
        if (prey!=null && (!prey.isAlive() || !prey.isInWater() || distanceToSqr(prey)>25)) prey=null;
        if (retreat>0) {
            retreat--;
            return heading.scale(-.044);
        }
        if (rest>0) return Vec3.ZERO;
        if (--search<=0) {
            search=18+random.nextInt(12);
            if (prey==null) {
                var discs=level().getEntitiesOfClass(RockbedAnimal.class,getBoundingBox().inflate(4,1,4),
                        a->a.disc() && a.isAlive() && a.isInWater() && !a.hasCustomName() && hasLineOfSight(a));
                if (!discs.isEmpty()) prey=discs.getFirst();
                else heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
            }
        }
        if (prey==null) return heading.scale(.02);
        if (!hasLineOfSight(prey)) { prey=null; return Vec3.ZERO; }
        heading=prey.position().subtract(position()).normalize();
        double reach=(getBbWidth()+prey.getBbWidth())*.5+.035;
        if (distanceToSqr(prey)>reach*reach) return heading.scale(.105);
        if (prey.rest>0) {
            clamp=prey.clamp=48;
            for (var player:((ServerLevel)level()).players())
                if (distanceToSqr(player)<36 && player.hasLineOfSight(this)) Wildlife.award(player,"stalemate");
            prey=null;
            rest=165;
        } else {
            prey.hurt(damageSources().mobAttack(this),1);
            retreat=10;
        }
        return Vec3.ZERO;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (rest>0) rest--;
        if (clamp>0) clamp--;
        var move=disc()?forage():ambush();
        entityData.set(TUCK,rest>0 || retreat>0 || clamp>0);
        if (move.horizontalDistanceSqr()>.000001) {
            setYRot((float)Math.toDegrees(Math.atan2(-move.x,move.z)));
            yBodyRot=yHeadRot=getYRot();
        }
        double lift=horizontalCollision && clamp==0?.045:Math.clamp(move.y-.025,-.06,.04);
        if (!level().isWaterAt(BlockPos.containing(position().add(move.x,lift,move.z))) && lift>0) lift=0;
        setDeltaMovement(move.x,lift,move.z);
        move(MoverType.SELF,getDeltaMovement());
    }
}
