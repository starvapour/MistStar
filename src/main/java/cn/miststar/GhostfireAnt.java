package cn.miststar;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

final class GhostfireAnt extends PathfinderMob {
    static final String ID="emerald_glint_ant", DROP=ID+"_observation", NEST=ID+"_nest";
    private static final EntityDataAccessor<Integer> FUSE=SynchedEntityData.defineId(GhostfireAnt.class,EntityDataSerializers.INT);
    private Vec3 destination=Vec3.ZERO;
    private BlockPos home;
    boolean maskOff;

    GhostfireAnt(EntityType<? extends GhostfireAnt> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(FUSE,0);
    }
    int fuse() { return entityData.get(FUSE); }
    void preview(int form) { maskOff=form==1; entityData.set(FUSE,form==2?8:0); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Coil",fuse());
        tag.putDouble("RollX",destination.x);
        tag.putDouble("RollZ",destination.z);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(FUSE,Math.clamp(tag.getInt("Coil"),0,22));
        destination=new Vec3(tag.getDouble("RollX"),0,tag.getDouble("RollZ"));
    }

    static boolean habitat(EntityType<GhostfireAnt> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.hasChunkAt(p) || !w.isEmptyBlock(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                || !w.noCollision(type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)))) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND) && w.canSeeSky(p)
                && w.getEntitiesOfClass(GhostfireAnt.class,new AABB(p).inflate(12),Entity::isAlive).size()<6;
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,1,40) {
            @Override public boolean canUse() { return fuse()==0 && super.canUse(); }
            @Override public boolean canContinueToUse() { return fuse()==0 && super.canContinueToUse(); }
        });
    }
    private static boolean vulnerable(LivingEntity e) {
        return e.isAlive() && !e.isSpectator() && !(e instanceof GhostfireAnt) && !(e instanceof Player p && p.isCreative());
    }
    private void alert(LivingEntity threat) {
        if (fuse()!=0 || !vulnerable(threat) || !isAlive() || isNoAi()) return;
        destination=new Vec3(threat.getX(),0,threat.getZ());
        getNavigation().stop();
        entityData.set(FUSE,1);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel && source.getEntity() instanceof LivingEntity e) alert(e);
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || player.isSpectator()) return super.mobInteract(player,hand);
        if (!level().isClientSide) alert(player);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel w) || !isAlive() || isNoAi()) return;
        if (fuse()>0) {
            int next=fuse()+1;
            entityData.set(FUSE,next);
            if (next>=22) { burst(w); return; }
            getNavigation().stop();
            var d=destination.subtract(getX(),0,getZ());
            double length=d.horizontalDistance();
            var move=next>8 && length>.05?d.scale(Math.min(.18,length)/length):Vec3.ZERO;
            setDeltaMovement(move.x,getDeltaMovement().y,move.z);
            if (move.lengthSqr()>0) setYRot((float)Math.toDegrees(Math.atan2(-move.x,move.z)));
            return;
        }
        if ((tickCount+getId())%20!=0) return;
        if (home==null || !w.hasChunkAt(home) || !w.getBlockState(home).is(Shore.block(NEST)) || !blockPosition().closerThan(home,9))
            home=BlockPos.findClosestMatch(blockPosition(),5,2,p->w.hasChunkAt(p) && w.getBlockState(p).is(Shore.block(NEST)))
                    .map(BlockPos::immutable).orElse(null);
        if (home!=null) {
            var center=Vec3.atCenterOf(home);
            var intruder=w.getNearestPlayer(center.x,center.y,center.z,1.6,true);
            if (intruder!=null && vulnerable(intruder) && hasLineOfSight(intruder)
                    && w.getEntitiesOfClass(GhostfireAnt.class,new AABB(home).inflate(8),m->m.fuse()>0).isEmpty()) {
                alert(intruder);
                return;
            }
            if (distanceToSqr(center)>16) { getNavigation().moveTo(center.x,center.y,center.z,1); return; }
        }
        // Outcrops are a visual foraging target. Never remove or turn ore into a portable resource.
        if (random.nextInt(5)==0) {
            for (var p:BlockPos.withinManhattan(blockPosition(),3,1,3)) {
                if (w.hasChunkAt(p) && (w.getBlockState(p).is(BlockTags.REDSTONE_ORES) || w.getBlockState(p).is(BlockTags.COPPER_ORES))) {
                    getNavigation().moveTo(p.getX()+.5,p.getY()+1,p.getZ()+.5,.8);
                    break;
                }
            }
        }
    }

    private record Pulse(BlockPos pos,long until) {}
    private static final Map<ServerLevel,ArrayDeque<Pulse>> PULSES=new WeakHashMap<>();
    static boolean pulse(ServerLevel w,BlockPos p) {
        var events=PULSES.get(w);
        if (events==null) return false;
        events.removeIf(a->a.until<=w.getGameTime() || !w.hasChunkAt(a.pos));
        for (var a:events) if (a.pos.distSqr(p)<=16) return true;
        return false;
    }
    void burst(ServerLevel w) {
        var center=position().add(0,.05,0);
        w.sendParticles(ParticleTypes.FLASH,center.x,center.y,center.z,1,0,0,0,0);
        w.sendParticles(ParticleTypes.EXPLOSION,center.x,center.y,center.z,3,.16,.06,.16,.02);
        w.playSound(null,blockPosition(),SoundEvents.GENERIC_EXPLODE.value(),SoundSource.HOSTILE,.75f,1.32f);
        if (PlanetEcology.nativeWorld(w)) {
            var events=PULSES.computeIfAbsent(w,k->new ArrayDeque<>());
            if (events.size()>=16) events.removeFirst();
            events.addLast(new Pulse(blockPosition(),w.getGameTime()+60));
        }
        // Deliberate defence only. No chain detonation, fire or terrain damage.
        for (var victim:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(2.5),GhostfireAnt::vulnerable)) {
            double distance=distanceTo(victim);
            if (distance>=2.5 || !hasLineOfSight(victim)) continue;
            var strength=1-distance/2.5;
            // 半格内承受完整爆心伤害，向外线性衰减，击退仍按原距离。
            float damage=(float)(14*Math.min(1,(2.5-distance)/2));
            if (victim.hurt(damageSources().mobAttack(this),damage))
                victim.knockback(.65*strength,getX()-victim.getX(),getZ()-victim.getZ());
        }
        discard();
    }

    static final class Mound extends Block {
        static final net.minecraft.world.level.block.state.properties.BooleanProperty VEILED=
                net.minecraft.world.level.block.state.properties.BooleanProperty.create("veiled");
        Mound() {
            super(Properties.of().strength(.65f).sound(SoundType.ROOTED_DIRT).noOcclusion().noLootTable());
            registerDefaultState(defaultBlockState().setValue(VEILED,false));
        }
        @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,BlockState> b) {
            b.add(VEILED);
        }
        @Override protected ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,BlockState s,Level w,
                BlockPos p,Player player,InteractionHand hand,BlockHitResult hit) {
            if (!s.getValue(VEILED) || !stack.is(net.minecraft.world.item.Items.SHEARS))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p) || w.getBlockState(p)!=s)
                return ItemInteractionResult.FAIL;
            if (!w.isClientSide && w.setBlock(p,s.setValue(VEILED,false),UPDATE_CLIENTS)) {
                stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                player.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(Wildlife.get(CoastalFlora.TUFT)));
                w.playSound(null,p,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.6f,.78f);
                Wildlife.award(player,"red_threads");
            }
            return ItemInteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return Shapes.or(box(1,0,1,15,3,15),box(3,3,3,13,6,13),box(6,6,6,10,8,10));
        }
        @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
            return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
        }
        @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
            return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
        }
    }
    static void register() {
        Shore.parts.put(NEST,Miststar.BLOCKS.register(NEST,Mound::new));
        Miststar.FEATURES.register(NEST,()->new Shore(NEST));
    }
    static boolean nest(WorldGenLevel w,BlockPos p) {
        var bed=w.getBlockState(p.below());
        if (!w.ensureCanWrite(p) || !w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND) || !w.isEmptyBlock(p)
                || !(bed.is(BlockTags.DIRT) || bed.is(BlockTags.BASE_STONE_OVERWORLD) || bed.is(Blocks.GRAVEL)
                || bed.is(Blocks.BASALT) || bed.is(BlockTags.TERRACOTTA) || bed.is(BlockTags.SAND))) return false;
        var nest=Shore.block(NEST).defaultBlockState().setValue(Mound.VEILED,true);
        return nest.canSurvive(w,p) && w.setBlock(p,nest,Block.UPDATE_CLIENTS);
    }
}
