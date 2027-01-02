package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Chapter 558. A single stationary point of light represents a whole colony. */
final class GreenBeacon extends WaterAnimal {
    static final String ID="green_beacon_colony", DROP=ID+"_light_cluster", FOLIO="green_beacon_individual_study_folio";
    static DeferredHolder<EntityType<?>, EntityType<GreenBeacon>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    private boolean individual;
    static void register() {
        TYPE=Wildlife.animal(ID,GreenBeacon::new,.92f,.25f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(FOLIO,()->new Item(new Item.Properties()));
    }
    GreenBeacon(EntityType<? extends GreenBeacon> type,Level level) {
        super(type,level);
        setNoGravity(true);
        setPersistenceRequired();
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<96*96; }
    void preview(int form) { if (!isAddedToLevel()) individual=form==1; }
    boolean individual() { return individual; }
    static boolean clear(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && w.getBlockState(p).is(Blocks.WATER) && w.getFluidState(p).isSource()
                && w.getBlockState(p.above()).isAir();
    }
    static boolean wide(LevelReader w,BlockPos p) {
        for (int x=-4;x<=4;x++) for (int z=-4;z<=4;z++)
            if (!clear(w,p.offset(x,0,z))) return false;
        return true;
    }
    static boolean habitat(EntityType<GreenBeacon> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!clear(w,p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        var biome=w.getBiome(p);
        if (!(biome.is(SHELF) || biome.is(DrapeWorm.ABYSS) || biome.is(RIVER))
                || !w.canSeeSky(p.above()) || !w.isWaterAt(p.below()) || !wide(w,p)) return false;
        return w.getEntitiesOfClass(GreenBeacon.class,new AABB(p).inflate(40,6,40),Entity::isAlive).isEmpty();
    }
    static float glow(long dayTime,long clock,long key) {
        int time=Math.floorMod(dayTime,24000);
        if (time<11600 || time>=23600) return 0;
        float night=Math.min(1,Math.min(time-11600,23600-time)/800f);
        int phase=Math.floorMod(clock+key,80);
        float flash=phase<3?1:phase<10?(10-phase)/7f:0;
        return night*(.19f+.035f*(float)Math.sin(phase*.22)+.79f*flash);
    }
    float emission() {
        if (!isAddedToLevel()) return glow(18000,tickCount,0);
        if (!clear(level(),blockPosition())) return 0;
        return glow(level().getDayTime(),level().getGameTime(),blockPosition().asLong()>>12);
    }
    @Override public void travel(Vec3 input) {
        setDeltaMovement(Vec3.ZERO);
        if (!isEffectiveAi()) return;
        var p=blockPosition();
        var w=level();
        if (!w.isWaterAt(p)) {
            move(MoverType.SELF,new Vec3(0,-.1,0));
            return;
        }
        double target=p.getY()+w.getFluidState(p).getHeight(w,p)-.125*getScale();
        if (w.isWaterAt(p.above())) target=p.getY()+1.12;
        double dy=Math.clamp(target-getY(),-.12,.12);
        if (Math.abs(dy)>1e-5 && w.noCollision(this,getBoundingBox().move(0,dy,0)))
            move(MoverType.SELF,new Vec3(0,dy,0));
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        ItemStack stack=player.getItemInHand(hand);
        if (!stack.is(Items.PAPER) || !clear(level(),blockPosition())) return super.mobInteract(player,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (emission()<=0) return InteractionResult.PASS;
        stack.consume(1,player);
        player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(FOLIO)));
        if (player instanceof ServerPlayer sp && player.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat)
            Wildlife.award(sp,"fixed_light");
        return InteractionResult.CONSUME;
    }
}
