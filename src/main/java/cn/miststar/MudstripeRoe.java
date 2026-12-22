package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Short-lived clutch. The four cords share one stone face and yield one existing strand item. */
final class MudstripeRoe extends Entity {
    static final String ID="mudstripe_shore_roe", ITEM="mudstripe_fish_roe_strand";
    static final int SETTLE=32, LIFE=2400;
    static DeferredHolder<EntityType<?>, EntityType<MudstripeRoe>> TYPE;
    private static final EntityDataAccessor<Long> BORN=SynchedEntityData.defineId(MudstripeRoe.class,EntityDataSerializers.LONG);

    static void register() {
        TYPE=Miststar.ENTITIES.register(ID,()->EntityType.Builder.<MudstripeRoe>of(MudstripeRoe::new,MobCategory.MISC)
                .sized(.46f,.5f).noSummon().noSave().clientTrackingRange(4).updateInterval(10).build("miststar:"+ID));
    }
    MudstripeRoe(EntityType<? extends MudstripeRoe> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(BORN,0L); }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}

    // All four locations use exact multiples of 1/16. The spawn position determines wall and box on both sides.
    static Vec3 at(BlockPos rock,Direction face) {
        return Vec3.atCenterOf(rock).relative(face,.5625).add(0,-.25,0);
    }
    private boolean alongX() { return Math.abs(getX()-Math.rint(getX()))<.25; }
    Direction face() {
        if (alongX()) return getX()>Math.rint(getX())?Direction.EAST:Direction.WEST;
        return getZ()>Math.rint(getZ())?Direction.SOUTH:Direction.NORTH;
    }
    @Override protected AABB makeBoundingBox() {
        double x=alongX()?.0625:.23,z=alongX()?.23:.0625;
        return new AABB(getX()-x,getY(),getZ()-z,getX()+x,getY()+.5,getZ()+z);
    }
    private BlockPos support() { return blockPosition().relative(face().getOpposite()); }
    static boolean available(ServerLevel w,BlockPos rock,Direction face) {
        var air=rock.relative(face);
        if (!w.hasChunkAt(rock) || !w.hasChunkAt(air) || !w.getWorldBorder().isWithinBounds(rock)
                || !w.getWorldBorder().isWithinBounds(air) || w.isOutsideBuildHeight(rock)) return false;
        var stone=w.getBlockState(rock);
        return stone.is(BlockTags.BASE_STONE_OVERWORLD) && stone.isFaceSturdy(w,rock,face)
                && stone.getFluidState().isEmpty() && w.isEmptyBlock(air) && w.isWaterAt(air.below());
    }
    static boolean room(ServerLevel w,BlockPos rock,Direction face) {
        if (!available(w,rock,face)) return false;
        var near=w.getEntitiesOfClass(MudstripeRoe.class,new AABB(rock).inflate(8),Entity::isAlive);
        return near.size()<2 && near.stream().noneMatch(e->rock.equals(e.support()) || e.blockPosition().equals(rock.relative(face)));
    }
    static boolean attach(ServerLevel w,BlockPos rock,Direction face) {
        if (!room(w,rock,face)) return false;
        var roe=TYPE.get().create(w);
        if (roe==null) return false;
        roe.setPos(at(rock,face));
        roe.entityData.set(BORN,w.getGameTime());
        return w.noCollision(roe) && w.addFreshEntity(roe);
    }
    long age() { return level().getGameTime()-entityData.get(BORN); }
    private boolean intact(ServerLevel w) {
        return age()>=0 && age()<LIFE && available(w,support(),face())
                && position().distanceToSqr(at(support(),face()))<1.e-8;
    }
    @Override public void tick() {
        super.tick();
        if (level() instanceof ServerLevel w && !intact(w)) discard();
    }
    @Override public boolean isPickable() { return isAlive() && age()>=SETTLE; }
    @Override public InteractionResult interact(Player player,InteractionHand hand) {
        if (!isPickable() || player.isSpectator() || !player.mayBuild() || !player.getItemInHand(hand).isEmpty())
            return InteractionResult.PASS;
        if (level() instanceof ServerLevel w) {
            if (player.level()!=w || !intact(w) || !w.mayInteract(player,support()) || !player.canInteractWithEntity(this,0)
                    || !player.hasLineOfSight(this)) return InteractionResult.FAIL;
            discard();
            player.setItemInHand(hand,new ItemStack(Wildlife.get(ITEM)));
            Wildlife.award(player,"stone_beads");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
