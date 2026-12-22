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

/** Chapters 43 and 51. A mobile volume of plankton, not a human-sized cell. */
final class Noctiluca extends WaterAnimal {
    static final String ID="noctiluca_microbe",DROP=ID+"_observation",FOLIO=ID+"_littoral_waterscape_observation";
    static DeferredHolder<EntityType<?>, EntityType<Noctiluca>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private boolean study;
    static void register() {
        TYPE=Wildlife.animal(ID,Noctiluca::new,1.375f,.375f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(FOLIO,()->new Item(new Item.Properties()));
    }
    Noctiluca(EntityType<? extends Noctiluca> type,Level level) {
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
    void preview(int form) { if (!isAddedToLevel()) study=form==1; }
    boolean magnified() { return study && !isAddedToLevel(); }
    static boolean clear(LevelReader w,BlockPos p) {
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1)))
            if (!w.hasChunkAt(q) || !w.isWaterAt(q)) return false;
        return true;
    }
    static boolean habitat(EntityType<Noctiluca> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!clear(w,p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        var biome=w.getBiome(p);
        return (biome.is(SHELF) || biome.is(DrapeWorm.ABYSS)) && w.getBlockState(p).is(Blocks.WATER)
                && p.getY()<w.getSeaLevel() && w.canSeeSkyFromBelowWater(p)
                && w.getEntitiesOfClass(Noctiluca.class,new AABB(p).inflate(24,128,24),Entity::isAlive).isEmpty();
    }
    static boolean rising(long time) {
        int t=Math.floorMod(time,24000);
        return t>=11700 && t<23300;
    }
    static float power(long time,int blockLight) {
        if (!rising(time)) return 0;
        int t=Math.floorMod(time,24000);
        return Math.min(1,Math.min(t-11700,23300-t)/900f)*Math.clamp((12-blockLight)/7f,0f,1f);
    }
    boolean surface() {
        return level().isWaterAt(blockPosition()) && level().getBlockState(blockPosition().above()).isAir()
                && getY()-blockPosition().getY()>.5;
    }
    float emission() {
        if (!isAddedToLevel()) return study?0:1;
        return surface()?power(level().getDayTime(),level().getBrightness(LightLayer.BLOCK,blockPosition())):0;
    }
    private boolean room(AABB box) {
        var w=level();
        for (var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ))))
            if (!w.hasChunkAt(q) || !w.isWaterAt(q)) return false;
        return w.noCollision(this,box);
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
        if ((getId()+tickCount)%3==0) drift(rising(w.getDayTime()));
    }
    void drift(boolean up) {
        var w=level();
        var p=blockPosition();
        double top=p.getY()+w.getFluidState(p).getHeight(w,p)-getBbHeight()*.68;
        double target=up?(w.isWaterAt(p.above())?p.getY()+1.25:top):
                (w.isWaterAt(p.below())?p.getY()-.2:p.getY()+.09);
        double dy=Math.clamp(target-getY(),-.18,.18);
        if (Math.abs(dy)>1e-5 && room(getBoundingBox().move(0,dy,0))) move(MoverType.SELF,new Vec3(0,dy,0));
        double angle=(tickCount+getId()*31)*.0035;
        var step=new Vec3(.019*Math.cos(angle),0,.019*Math.sin(angle));
        if (room(getBoundingBox().move(step))) move(MoverType.SELF,step);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!stack.is(Items.PAPER) || emission()<=0) return super.mobInteract(player,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        stack.consume(1,player);
        player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(FOLIO)));
        if (player instanceof ServerPlayer sp) Wildlife.award(sp,"violet_tide");
        return InteractionResult.CONSUME;
    }
}
