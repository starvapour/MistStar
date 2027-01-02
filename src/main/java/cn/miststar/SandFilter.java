package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class SandFilter extends WaterAnimal {
    static final String ID="sand_filter_mollusk", MEMBRANE=ID+"_membrane";
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(SandFilter.class,EntityDataSerializers.BYTE);
    static final byte CRUISE=0, SIFT=1, LIGHT=2, BRAKE=3;
    private int escape,full,over,turnAge;
    private Vec3 heading=Vec3.ZERO;

    SandFilter(EntityType<? extends SandFilter> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,CRUISE);
    }
    byte mode() { return entityData.get(MODE); }
    private void mode(byte value) { entityData.set(MODE,value); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().expandTowards(0,1.5,0); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==MODE && mode()==BRAKE) turnAge=tickCount;
    }
    float roll(float partial) {
        if (!isAddedToLevel()) {
            float t=(tickCount%140+partial)/140;
            return t<.4f?0:t<.62f?(t-.4f)/.22f:t<.84f?1:(1-t)/.16f;
        }
        if (mode()!=BRAKE) return 0;
        // The delivered pose makes half a revolution. Stop midway, then settle.
        float t=Math.min(1,(tickCount-turnAge+partial)/18f);
        return .43f*(float)Math.sin(Math.PI*t);
    }
    static boolean habitat(EntityType<SandFilter> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (p.getY()>w.getSeaLevel()-12 || !w.getBiome(p).is(DrapeWorm.ABYSS) || !w.isWaterAt(p.above())) return false;
        for (int h=0;h<4;h++) {
            var q=p.below(h);
            if (!w.isWaterAt(q)) return h>=2 && w.getBlockState(q).is(BlockTags.SAND)
                    && (reason!=MobSpawnType.NATURAL || !AbyssBed.poor(w,q.above()));
        }
        return false;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return super.checkSpawnRules(w,reason) && (reason!=MobSpawnType.NATURAL || !(w instanceof ServerLevel s)
                || s.getEntitiesOfClass(SandFilter.class,getBoundingBox().inflate(24),Entity::isAlive).size()<2);
    }
    static boolean edible(ItemStack stack) {
        var key=BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key.getNamespace().equals("miststar") && (key.getPath().endsWith("_leaves")
                || key.getPath().equals("ribbonweed") || key.getPath().equals("giant_sphere_alga_root_net"));
    }
    private void eat() {
        full=300;
        heal(2);
        playSound(SoundEvents.FISH_SWIM,.5f,.7f);
        ((ServerLevel)level()).sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),6,.42,.08,.42,.03);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!edible(stack) || !isInWater() || full>0 || !isAlive() || escape>0) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            stack.consume(1,player);
            eat();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private void brake(Entity from) {
        var away=from==null?heading.reverse():position().subtract(from.position());
        heading=away.multiply(1,0,1).normalize();
        if (heading.lengthSqr()<.01) heading=Vec3.directionFromRotation(0,getYRot()+180);
        escape=58;
        over=0;
        mode(BRAKE);
        setDeltaMovement(Vec3.ZERO);
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && !level().isClientSide && isInWater() && escape<=40) brake(hit.getEntity());
        return true;
    }
    private boolean light(Player p) {
        return p.isAlive() && !p.isSpectator() && p.isInWater() && Math.abs(p.getY()-getY())<3
                && (p.isHolding(Wildlife.get(LuminousColony.DUST)) || p.isHolding(Wildlife.get(PlantMaterials.material(LuminousColony.ID))))
                && hasLineOfSight(p);
    }
    private void steer() {
        var w=(ServerLevel)level();
        for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(2),
                e->e!=this && e.isAlive() && e.isInWater() && !e.isSpectator() && (e instanceof Player || e.getBbHeight()>=1)
                        && (e.isSprinting() || e.getDeltaMovement().lengthSqr()>.09) && hasLineOfSight(e))) {
            brake(e);
            return;
        }
        var lamp=w.getNearestPlayer(getX(),getY(),getZ(),8,e->e instanceof Player p && light(p));
        Vec3 glow=lamp==null?null:lamp.position();
        if (glow==null && w.getBrightness(LightLayer.BLOCK,blockPosition())>=6) {
            for (var p:BlockPos.withinManhattan(blockPosition(),3,1,3)) {
                if (!w.hasChunkAt(p)) continue;
                var b=w.getBlockState(p);
                if (b.getBlock() instanceof LuminousColony && b.getLightEmission()>5) {
                    glow=Vec3.atCenterOf(p);
                    break;
                }
            }
        }
        if (glow!=null) {
            var toward=glow.subtract(position()).multiply(1,0,1);
            if (toward.lengthSqr()<=6.25) {
                mode(LIGHT);
                w.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),3,.4,.05,.4,.01);
                return;
            }
            heading=toward.normalize();
        } else if (full==0 && w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            for (var food:w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(.25),
                    e->e.isInWater() && !e.hasPickUpDelay() && e.getOwner()==null && edible(e.getItem()))) {
                food.getItem().shrink(1);
                if (food.getItem().isEmpty()) food.discard();
                eat();
                break;
            }
        }
        var bed=w.getBlockState(blockPosition().below());
        mode(glow==null && bed.is(BlockTags.SAND) && getY()-getBlockY()<.5?SIFT:CRUISE);
        if (mode()==SIFT) w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bed),
                getX(),getY()+.03,getZ(),3,.48,.02,.48,.015);
        if (heading.lengthSqr()<.01 || glow==null && (tickCount+getId())%100==0)
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
        var ahead=BlockPos.containing(position().add(heading.scale(1.28)));
        if (!w.hasChunkAt(ahead)) { heading=heading.reverse(); return; }
        var id=BuiltInRegistries.BLOCK.getKey(w.getBlockState(ahead).getBlock());
        if (id.getNamespace().equals("miststar") && id.getPath().startsWith("anchorgrass"))
            heading=new Vec3(-heading.z,0,heading.x);
        if (!w.getEntitiesOfClass(CurrentAnimal.class,getBoundingBox().expandTowards(heading.scale(1.15)),
                e->e.tube() && e.isAlive()).isEmpty()) over=26;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) {
            if (isEffectiveAi()) { escape=0; mode(CRUISE); }
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if (full>0) full--;
        if (over>0) over--;
        if (escape>0) {
            if (--escape==40) mode(CRUISE);
        } else if ((tickCount+getId())%10==0) steer();
        if (mode()==BRAKE) { setDeltaMovement(Vec3.ZERO); return; }
        if ((mode()==SIFT || mode()==LIGHT) && tickCount%160==0) heal(1);
        if (horizontalCollision) {
            heading=new Vec3(-heading.z,0,heading.x);
            over=16;
        }
        double speed=escape>0?.103:mode()==LIGHT?0:mode()==SIFT?.019:.035;
        double dy=over>0?.066:level().isWaterAt(blockPosition().below())?-.072:Math.clamp(getBlockY()+.13-getY(),-.055,.035);
        if (dy>0 && !level().isWaterAt(blockPosition().above())) dy=0;
        var motion=heading.scale(speed).add(0,dy,0);
        if (!level().isWaterAt(BlockPos.containing(position().add(motion)))) motion=Vec3.ZERO;
        setYRot((float)Math.toDegrees(Math.atan2(-heading.x,heading.z)));
        yHeadRot=yBodyRot=getYRot();
        setDeltaMovement(motion);
        move(MoverType.SELF,motion);
    }
    static final class Membrane extends Item {
        Membrane() { super(new Properties().durability(16)); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            var gravel=p.getOffhandItem();
            if (hand!=InteractionHand.MAIN_HAND || !p.isUnderWater() || !gravel.is(Items.GRAVEL))
                return InteractionResultHolder.pass(stack);
            if (!w.isClientSide) {
                gravel.consume(1,p);
                p.getInventory().placeItemBackInInventory(new ItemStack(Items.SAND));
                p.getInventory().placeItemBackInInventory(new ItemStack(Items.FLINT));
                stack.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
                w.playSound(null,p.blockPosition(),SoundEvents.GRAVEL_BREAK,SoundSource.PLAYERS,.65f,1.2f);
                p.getCooldowns().addCooldown(this,10);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
