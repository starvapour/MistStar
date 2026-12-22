package cn.miststar;

import net.neoforged.neoforge.common.util.TriState;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class Trileaf extends FlyingMob {
    static final String ID="floating_trileaf",SPECIMEN=ID+"_specimen";
    private static final EntityDataAccessor<Optional<BlockPos>> TREE=SynchedEntityData.defineId(Trileaf.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Direction> SIDE=SynchedEntityData.defineId(Trileaf.class,EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Trileaf.class,EntityDataSerializers.BYTE);
    static final byte FREE=0,SNARED=1,RISING=2;
    private static final int LIFT=120;
    private int liftTicks;
    private double heading;
    private BlockPos snag;
    private boolean underStorm;

    Trileaf(EntityType<? extends Trileaf> type,Level world) {
        super(type,world);
        setNoGravity(true);
        setPersistenceRequired();
        heading=random.nextDouble()*Math.PI*2;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(TREE,Optional.empty()).define(SIDE,Direction.NORTH).define(MODE,FREE);
    }
    @Override public void addAdditionalSaveData(CompoundTag n) {
        super.addAdditionalSaveData(n);
        n.putDouble("TrileafHeading",heading);
        if (anchored()) {
            n.putLong("TrileafLog",tree().asLong());
            n.putInt("TrileafFace",side().get3DDataValue());
        } else if (snag!=null) n.putLong("TrileafBranch",snag.asLong());
        else if (liftTicks>0) n.putInt("TrileafRise",liftTicks);
    }
    @Override public void readAdditionalSaveData(CompoundTag n) {
        super.readAdditionalSaveData(n);
        if (n.contains("TrileafHeading")) heading=n.getDouble("TrileafHeading");
        entityData.set(TREE,Optional.empty());
        clearFlight();
        if (getLeashData()!=null) return;
        if (n.contains("TrileafLog")) {
            var face=Direction.from3DDataValue(n.getInt("TrileafFace"));
            if (face.getAxis().isHorizontal()) {
                entityData.set(SIDE,face);
                entityData.set(TREE,Optional.of(BlockPos.of(n.getLong("TrileafLog"))));
            }
        } else if (n.contains("TrileafBranch")) {
            snag=BlockPos.of(n.getLong("TrileafBranch"));
            entityData.set(MODE,SNARED);
        } else if (n.getInt("TrileafRise")>0) {
            liftTicks=Math.min(n.getInt("TrileafRise"),LIFT);
            entityData.set(MODE,RISING);
        }
    }

    static boolean space(ServerLevelAccessor w,Trileaf plant) {
        var box=plant.getBoundingBox();
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(box.maxX-1e-6,box.maxY-1e-6,box.maxZ-1e-6);
        return !w.isOutsideBuildHeight(lo) && !w.isOutsideBuildHeight(hi) && w.hasChunksAt(lo,hi)
            && w.getWorldBorder().isWithinBounds(lo) && w.getWorldBorder().isWithinBounds(hi)
            && !w.containsAnyLiquid(box) && w.noCollision(plant,box)
            && (!(w instanceof ServerLevel level) || level.getEntities(plant,box,e->e instanceof LivingEntity && !e.isSpectator()).isEmpty());
    }
    static boolean release(ServerLevelAccessor w,BlockPos p) {
        if (w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || !w.isEmptyBlock(p)) return false;
        var plant=Wildlife.TRILEAF.get().create(w.getLevel());
        if (plant==null) return false;
        plant.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
        return space(w,plant) && w.addFreshEntity(plant);
    }

    byte mode(){return entityData.get(MODE);}
    boolean anchored(){return entityData.get(TREE).isPresent();}
    BlockPos tree(){return entityData.get(TREE).orElseThrow();}
    Direction side(){return entityData.get(SIDE);}
    Vec3 knot(){return tree().getCenter().relative(side(),.525);}
    @Override public boolean canBeLeashed(){return !anchored() && super.canBeLeashed();}
    @Override public AABB getBoundingBoxForCulling(){
        var box=super.getBoundingBoxForCulling();
        return anchored() && distanceToSqr(knot())<=121 ? box.minmax(new AABB(tree())):box;
    }
    @Override protected Vec3 getLeashOffset(){return new Vec3(0,.28*getScale(),0);}
    @Override public boolean canChangeDimensions(Level from,Level to){return !anchored() && super.canChangeDimensions(from,to);}
    @Override public void dropLeash(boolean notify,boolean refund){
        boolean attached=isLeashed();
        super.dropLeash(notify,refund);
        if (attached && !isLeashed() && !anchored() && isAlive() && !level().isClientSide) ascend();
    }
    @Override protected void dropCustomDeathLoot(ServerLevel w,DamageSource source,boolean hit){
        super.dropCustomDeathLoot(w,source,hit);
        if (anchored()) untie(true,false);
    }
    private void untie(boolean refund,boolean rise){
        if (!anchored()) return;
        entityData.set(TREE,Optional.empty());
        if (refund) spawnAtLocation(Items.LEAD);
        if (rise) ascend();
    }
    private void clearFlight(){
        liftTicks=0;
        snag=null;
        underStorm=false;
        entityData.set(MODE,FREE);
    }
    private void ascend(){
        clearFlight();
        liftTicks=LIFT;
        entityData.set(MODE,RISING);
        setDeltaMovement(Vec3.ZERO);
    }
    void preview(int state){
        if (level().isClientSide) entityData.set(MODE,(byte)state);
    }

    static boolean tie(Player p,BlockPos log,Direction face){
        if (!(p.level() instanceof ServerLevel w) || !p.getMainHandItem().isEmpty() || p.isSpectator() || !p.mayBuild()
                || face==null || !face.getAxis().isHorizontal() || !w.hasChunkAt(log) || !w.mayInteract(p,log)
                || !w.getBlockState(log).is(BlockTags.LOGS) || !w.hasChunkAt(log.relative(face))
                || !w.getBlockState(log.relative(face)).getCollisionShape(w,log.relative(face)).isEmpty()) return false;
        var knot=log.getCenter().relative(face,.525);
        var plant=w.getEntitiesOfClass(Trileaf.class,new AABB(log).inflate(6),m->m.isAlive() && !m.anchored()
                && m.getLeashHolder()==p && m.distanceToSqr(knot)<=36 && w.mayInteract(p,m.blockPosition())
                && w.hasChunksAt(BlockPos.min(m.blockPosition(),log),BlockPos.max(m.blockPosition(),log))
                && w.clip(new ClipContext(knot,m.position().add(m.getLeashOffset()),ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,m)).getType()==HitResult.Type.MISS)
                .stream().min(Comparator.comparingDouble(m->m.distanceToSqr(knot))).orElse(null);
        if (plant==null) return false;
        plant.clearFlight();
        plant.entityData.set(SIDE,face);
        plant.entityData.set(TREE,Optional.of(log.immutable()));
        plant.dropLeash(true,false);
        plant.playSound(SoundEvents.LEASH_KNOT_PLACE,.7f,1);
        return true;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void transfer(PlayerInteractEvent.RightClickBlock event){
        if (event.getHand()!=InteractionHand.MAIN_HAND || event.getUseBlock()==TriState.FALSE
                || !tie(event.getEntity(),event.getPos(),event.getFace())) return;
        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
    }
    InteractionResult cut(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!stack.is(Items.SHEARS) || !isAlive()) return InteractionResult.PASS;
        var holder=getLeashHolder();
        if (!anchored() && holder==null) return InteractionResult.PASS;
        if (player.isSpectator() || !player.mayBuild() || !level().mayInteract(player,blockPosition())
                || !anchored() && holder!=player && !(holder instanceof LeashFenceKnotEntity)) return InteractionResult.FAIL;
        var anchor=anchored()?tree():holder.blockPosition();
        if (!level().hasChunkAt(anchor) || !level().mayInteract(player,anchor)) return InteractionResult.FAIL;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        boolean refund=!player.hasInfiniteMaterials();
        if (anchored()) untie(refund,true);
        else dropLeash(true,refund);
        if (refund) stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
        playSound(SoundEvents.SHEEP_SHEAR,.7f,1.1f);
        Wildlife.award(player,"cut_the_breeze");
        return InteractionResult.CONSUME;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void sever(PlayerInteractEvent.EntityInteract event){
        if (!(event.getTarget() instanceof Trileaf plant)) return;
        var result=plant.cut(event.getEntity(),event.getHand());
        if (result!=InteractionResult.PASS) {
            event.setCancellationResult(result);
            event.setCanceled(true);
        }
    }

    private boolean touchesBranch(BlockPos q,AABB box){
        var w=level();
        if (!w.hasChunkAt(q)) return false;
        var state=w.getBlockState(q);
        if (!state.is(BlockTags.LEAVES) && !state.is(Miststar.BRANCH.get())) return false;
        var shape=state.getCollisionShape(w,q);
        return !shape.isEmpty() && shape.move(q.getX(),q.getY(),q.getZ()).toAabbs().stream().anyMatch(box::intersects);
    }
    private boolean caught(){
        var box=getBoundingBox().inflate(.018);
        if (snag!=null) {
            if (!level().hasChunkAt(snag) || touchesBranch(snag,box)) return true;
            ascend();
        }
        if (!horizontalCollision && !verticalCollision) return false;
        for (var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))){
            if (q.getY()+1<=getY()+.01 || !touchesBranch(q,box)) continue;
            snag=q.immutable();
            liftTicks=0;
            entityData.set(MODE,SNARED);
            return true;
        }
        return false;
    }
    @Override public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel w) || !isAlive()) return;
        if (anchored()) {
            var log=tree();
            if (!w.hasChunkAt(log)) {setDeltaMovement(Vec3.ZERO);return;}
            if (!w.getBlockState(log).is(BlockTags.LOGS) || distanceToSqr(knot())>100) untie(true,true);
            else {
                var target=knot().relative(side(),.72*getScale()).add(0,1.42+.075*Math.sin(tickCount*.07),0);
                setDeltaMovement(isNoAi()?Vec3.ZERO:target.subtract(position()).scale(.065));
                return;
            }
        }
        if (isNoAi()) return;
        var holder=getLeashHolder();
        if (getLeashData()!=null) {
            clearFlight();
            setDeltaMovement(holder==null?Vec3.ZERO:holder.position().add(0,1.8,0).subtract(position()).scale(.06));
            return;
        }
        if (caught()) {setDeltaMovement(Vec3.ZERO);return;}
        double phase=(tickCount+getId()*31)*.033;
        heading+=horizontalCollision ? Math.PI*.6 : .012*Math.sin(phase*.4);
        boolean ceiling=getBoundingBox().maxY>=w.getMaxBuildHeight()-2;
        double lift=ceiling?-.06:onGround() || isInWater()?.08:.016*Math.cos(phase);
        if (liftTicks>0) {
            if (liftTicks%20==0) underStorm=LocalWeather.ambient(w,blockPosition()).thunder();
            if (!ceiling) lift=underStorm?0:.085+.012*Math.cos(phase*3);
            if (--liftTicks==0 || ceiling) clearFlight();
        }
        double drift=mode()==RISING?.014:.027;
        setDeltaMovement(drift*Math.cos(heading),lift,drift*Math.sin(heading));
        setYRot((float)Math.toDegrees(heading)-90);
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || getLeashData()!=null || anchored() || player.isSpectator() || !isAlive()
                || !level().mayInteract(player,blockPosition())) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SPECIMEN)));
            Wildlife.award(player,"catch_leaf");
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    static final class Specimen extends Item {
        Specimen() { super(new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            if (PlantRemains.dried(ctx.getItemInHand())) return InteractionResult.FAIL;
            var w=ctx.getLevel();
            var p=ctx.getClickedPos().relative(ctx.getClickedFace());
            var player=ctx.getPlayer();
            if (player==null || !w.mayInteract(player,p) || !player.mayUseItemAt(p,ctx.getClickedFace(),ctx.getItemInHand()))
                return InteractionResult.FAIL;
            if (w.isClientSide) return InteractionResult.SUCCESS;
            if (!release((ServerLevelAccessor)w,p)) return InteractionResult.FAIL;
            ctx.getItemInHand().consume(1,player);
            return InteractionResult.CONSUME;
        }
    }
}
