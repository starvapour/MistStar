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

/** Chapter 89. One mobile patch of intertwined rootless seaweeds. */
final class AlgaRaft extends WaterAnimal {
    static final String ID="alga_raft_patch", DROP=ID+"_observation", STUDY="ridgeback_fish_algae_nursery_juvenile";
    static DeferredHolder<EntityType<?>, EntityType<AlgaRaft>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    static void register() {
        TYPE=Wildlife.animal(ID,AlgaRaft::new,1.875f,.25f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(STUDY,()->new Item(new Item.Properties()));
    }
    AlgaRaft(EntityType<? extends AlgaRaft> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<64*64; }

    static boolean clear(LevelReader w,BlockPos p) {
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1)))
            if (!w.hasChunkAt(q) || !w.getBlockState(q).is(Blocks.WATER)
                    || !w.getFluidState(q).isSource() || !w.getBlockState(q.above()).isAir()) return false;
        return true;
    }
    static boolean habitat(EntityType<AlgaRaft> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!clear(w,p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        var b=w.getBiome(p);
        return (b.is(SHELF) || b.is(DrapeWorm.ABYSS)) && w.canSeeSky(p.above()) && w.isWaterAt(p.below())
                && w.getEntitiesOfClass(AlgaRaft.class,new AABB(p).inflate(24,5,24),Entity::isAlive).isEmpty();
    }
    boolean nursery() {
        var p=blockPosition();
        return isAlive() && level().isWaterAt(p) && level().isWaterAt(p.below())
                && level().getBlockState(p.above()).isAir() && getY()-p.getY()>.55;
    }
    private boolean waterUnder(AABB next,int y) {
        for (var q:BlockPos.betweenClosed(BlockPos.containing(next.minX,y,next.minZ),
                BlockPos.containing(Math.nextDown(next.maxX),y,Math.nextDown(next.maxZ))))
            if (!level().hasChunkAt(q) || !level().isWaterAt(q)) return false;
        return true;
    }
    @Override public void travel(Vec3 input) {
        setDeltaMovement(Vec3.ZERO);
        if (!isEffectiveAi()) return;
        var p=blockPosition();
        var w=level();
        if (!w.isWaterAt(p)) {
            move(MoverType.SELF,new Vec3(0,-.12,0));
            return;
        }
        var state=w.getFluidState(p);
        double target=w.isWaterAt(p.above())?p.getY()+1.12:p.getY()+state.getHeight(w,p)-getBbHeight()/2;
        double dy=Math.clamp(target-getY(),-.12,.12);
        if (Math.abs(dy)>1e-5) move(MoverType.SELF,new Vec3(0,dy,0));
        if (Math.abs(dy)>.02 || (tickCount+getId())%4!=0) return;
        // A slow shared surface current in still water. Local flowing water takes precedence.
        Vec3 flow=state.isSource()?Vec3.ZERO:state.getFlow(w,p).multiply(1,0,1);
        double phase=(w.getGameTime()%96000)*Math.PI/48000;
        var step=flow.horizontalDistanceSqr()>.0001?flow.normalize().scale(.14):
                new Vec3(.023*Math.cos(phase),0,.023*Math.sin(phase));
        var box=getBoundingBox().move(step);
        if (waterUnder(box,p.getY()) && w.noCollision(this,box)) move(MoverType.SELF,step);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!stack.is(Items.PAPER) || !nursery()) return super.mobInteract(player,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        var area=getBoundingBox().expandTowards(0,-2,0);
        if (level().getEntitiesOfClass(Ridgeback.class,area,
                f->f.isAlive() && f.fry() && f.isInWater() && player.hasLineOfSight(f)).isEmpty()) return InteractionResult.PASS;
        stack.consume(1,player);
        player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(STUDY)));
        if (player instanceof ServerPlayer sp) Wildlife.award(sp,"floating_nursery");
        return InteractionResult.CONSUME;
    }
}
