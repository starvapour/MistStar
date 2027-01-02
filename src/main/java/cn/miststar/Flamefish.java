package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class Flamefish extends AbstractFish {
    private static final DustParticleOptions MIST = new DustParticleOptions(new Vector3f(1F, 0.12F, 0.04F), 0.75F);
    private BlockPos home;
    private BlockPos alarm;
    private int remaining;
    private Vec3 scatter=Vec3.ZERO;
    private int scattering;

    Flamefish(EntityType<? extends Flamefish> type, Level level) {
        super(type, level);
        moveControl = new SmoothSwimmingMoveControl(this, 65, 18, 0.025F, 0.1F, false);
    }

    @Override
    public ItemStack getBucketItemStack() { return new ItemStack(Miststar.FISH_BUCKET.get()); }

    @Override
    protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }

    @Override
    protected void registerGoals() {
        // 不区分来源，离开海树后恢复自由游动。
        goalSelector.addGoal(4, new RandomSwimmingGoal(this, 0.85, 40) {
            @Override
            public boolean canUse() { return home == null && remaining == 0 && scattering == 0 && super.canUse(); }
            @Override public boolean canContinueToUse() {
                return home == null && remaining == 0 && scattering == 0 && super.canContinueToUse(); }
        });
    }

    static AttributeSupplier attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 4).add(Attributes.MOVEMENT_SPEED, 0.8).build();
    }

    @Override
    protected PathNavigation createNavigation(Level level) { return new WaterBoundPathNavigation(this, level); }

    static int gather(ServerLevel level, BlockPos branch, boolean admin) {
        if (!admin && (!PlanetEcology.nativeWorld(level) || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !level.hasNearbyAlivePlayer(branch.getX(), branch.getY(), branch.getZ(), 32))) return 0;
        // 相邻海树共享鱼群额度，按水域而非按每根枝条补群
        var school=new java.util.ArrayList<Flamefish>(6);
        level.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(Flamefish.class),
                new AABB(branch).inflate(14),fish->true,school,6);
        int nearby=school.size();
        if (nearby>=6) return 0;
        int count = Math.min(6 - nearby, 3 + level.random.nextInt(3));
        int added = 0;
        for (int i = 0; i < 24 && added < count; i++) {
            BlockPos pos = i==0 ? branch : branch.offset(level.random.nextInt(7)-3, level.random.nextInt(4)-1, level.random.nextInt(7)-3);
            if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(Blocks.WATER)) continue;
            var fish = Miststar.FISH.get().create(level);
            if (fish == null) break;
            if (seaTree(level,branch)) fish.home = branch.immutable();
            fish.moveTo(pos.getX()+0.5, pos.getY()+0.3, pos.getZ()+0.5, level.random.nextFloat()*360, 0);
            if (level.noCollision(fish) && level.isUnobstructed(fish) && level.addFreshEntity(fish)) added++;
        }
        return added;
    }

    static boolean seaTree(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && seaTree(level.getBlockState(pos));
    }

    private static boolean seaTree(BlockState block) {
        return block.is(Miststar.TREE.get()) || block.is(Miststar.BRANCH.get()) || block.is(Miststar.POD.get());
    }

    private static boolean water(ServerLevel level,BlockPos pos) {
        return level.hasChunkAt(pos) && level.isWaterAt(pos);
    }

    // 搜索半径固定。按原版顺序一次筛出球内偏移，等距离目标的先后不变
    private static final byte[] TREE_OFFSETS=treeOffsets();

    private static byte[] treeOffsets() {
        var offsets=new byte[17*11*17*3];
        int length=0;
        for (var p:BlockPos.withinManhattan(BlockPos.ZERO,8,5,8)) {
            if (!BlockPos.ZERO.closerThan(p,9)) continue;
            offsets[length++]=(byte)p.getX();
            offsets[length++]=(byte)p.getY();
            offsets[length++]=(byte)p.getZ();
        }
        return java.util.Arrays.copyOf(offsets,length);
    }

    boolean nearTree() { return home!=null; }

    void locateTree(ServerLevel world) {
        var center = blockPosition();
        if (home!=null && center.closerThan(home,12) && seaTree(world,home)) return;
        if (home!=null) navigation.stop();
        home=null;
        long sections=AiSearch.sections(world,center,8,5,Flamefish::seaTree);
        if (sections==0) return;
        var p=new BlockPos.MutableBlockPos();
        for (int i=0;i<TREE_OFFSETS.length;i+=3) {
            p.setWithOffset(center,TREE_OFFSETS[i],TREE_OFFSETS[i+1],TREE_OFFSETS[i+2]);
            if (!AiSearch.contains(sections,p) || !seaTree(world,p)) continue;
            if (!water(world,p) && !water(world,p.north()) && !water(world,p.south())
                    && !water(world,p.east()) && !water(world,p.west())) continue;
            home=p.immutable();
            navigation.stop();
            break;
        }
    }

    static void alert(ServerLevel level, BlockPos pos) {
        alert(level.getEntitiesOfClass(Flamefish.class, new AABB(pos).inflate(12)),pos);
    }

    private static void alert(java.util.List<Flamefish> school,BlockPos pos) {
        boolean sounded = false;
        for (var fish : school) {
            if (!sounded && fish.remaining == 0 && fish.isInWater() && !fish.isSilent()) {
                fish.playSound(WildSound.ALARM.sound(),.75F,1);
                sounded = true;
            }
            fish.alarm = pos.immutable();
            fish.remaining = 120;
            fish.scattering = 0;
            fish.navigation.stop();
        }
    }

    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        var from=hit.getSourcePosition();
        if (!(level() instanceof ServerLevel world) || from==null || !isInWater() || isNoAi() || remaining>0) return true;
        // 守林鱼群在受袭处结阵，离树个体短暂散开，避免把入侵者引到新树
        if (home!=null && home.closerThan(blockPosition(),10) && seaTree(world,home)) {
            var school=EcologyLink.nearby(this,Flamefish.class,12,fish->fish.isInWater() && !fish.isNoAi()
                    && fish.home!=null && fish.home.closerThan(home,10) && fish.remaining==0,6);
            if (isAlive()) school.add(this);
            alert(school,blockPosition());
        } else if (isAlive()) {
            scatter=position().subtract(from).normalize().scale(.24);
            scattering=15;
            navigation.stop();
        }
        return true;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!isInWater()) return;
        var server = (ServerLevel)level();
        if (scattering>0) {
            scattering--;
            if (water(server,BlockPos.containing(position().add(scatter.scale(2))))) setDeltaMovement(scatter);
            else scattering=0;
            return;
        }
        if (remaining==0 && (tickCount+getId())%60==0) locateTree(server);
        // 同一棵树的鱼共享游动方向，个体相位与距离有偏差
        if (remaining > 0) {
            remaining--;
            if (remaining > 0 && remaining <= 80 && remaining % 5 == 0 && distanceToSqr(Vec3.atCenterOf(alarm)) < 9) {
                server.sendParticles(MIST, getX(), getY()+0.1, getZ(), 5, 0.4, 0.25, 0.4, 0.01);
                for (var player : server.getEntitiesOfClass(Player.class, getBoundingBox().inflate(1.5))) {
                    if (player.isInWater() && !player.isCreative() && !player.isSpectator() && hasLineOfSight(player))
                        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0));
                }
            }
        }
        if (remaining==0 && home==null) return;
        if ((tickCount+getId()) % 24 != 0 && (!navigation.isDone() || (tickCount+getId()) % 8 != 0)) return;
        var center = remaining > 0 ? alarm : home;
        double phase = server.getGameTime()*0.023 + (getId()%7)*0.38;
        double radius = remaining > 0 ? 1.25 : 2.5 + random.nextDouble()*1.8;
        double y = center.getY() + (remaining > 0 ? 0.4 : random.nextDouble()*3-1);
        var dest = BlockPos.containing(center.getX()+0.5 + Math.cos(phase)*radius, y,
                center.getZ()+0.5 + Math.sin(phase)*radius);
        if (server.hasChunkAt(dest) && server.getBlockState(dest).is(Blocks.WATER))
            navigation.moveTo(dest.getX()+0.5, dest.getY()+0.3, dest.getZ()+0.5, remaining > 0 ? 1.4 : 0.85);
    }

    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (isEffectiveAi() && isInWater()) {
            moveRelative(getSpeed(), input);
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9));
        } else super.travel(input);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home != null) tag.putLong("SeaBranch", home.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SeaBranch")) home = BlockPos.of(tag.getLong("SeaBranch"));
    }
}
