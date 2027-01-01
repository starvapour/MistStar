package cn.miststar;

import java.util.ArrayList;
import java.util.HashSet;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Chapters 92, 189, 419: a water-filled mat, carried passively on feet. */
final class SeafloorVelvet extends Block implements LiquidBlockContainer {
    static final String ID="seafloor_velvet_colony",DROP=ID+"_droplet_observation",
            SECTION=ID+"_eroded_reef_section",FOLIO="seafloor_velvet_individual_exhibit_folio";
    static final IntegerProperty FORM=IntegerProperty.create("form",0,3);
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,SeafloorVelvet::new));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
        Wildlife.item(DROP,Droplet::new);
        Wildlife.item(SECTION,()->new Item(new Item.Properties()));
        Wildlife.item(FOLIO,()->new Item(new Item.Properties()));
    }
    SeafloorVelvet() {
        super(Properties.of().noCollission().noOcclusion().instabreak().sound(SoundType.WET_GRASS)
                .pushReaction(PushReaction.DESTROY).lightLevel(s->s.getValue(FORM)==1?3:0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FORM); }
    static BlockState mat(int form) { return Shore.block(ID).defaultBlockState().setValue(FORM,form); }
    @Override public ItemStack getCloneItemStack(LevelReader w,BlockPos p,BlockState s) {
        return new ItemStack(Wildlife.get(DROP));
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return box(0,0,0,16,2,16);
    }
    @Override protected boolean skipRendering(BlockState s,BlockState neighbor,Direction side) {
        return side.getAxis().isHorizontal() && neighbor.is(this) || super.skipRendering(s,neighbor,side);
    }
    @Override protected FluidState getFluidState(BlockState s) { return Fluids.WATER.getSource(false); }
    @Override public boolean canPlaceLiquid(Player player,BlockGetter w,BlockPos p,BlockState s,Fluid fluid) { return false; }
    @Override public boolean placeLiquid(LevelAccessor w,BlockPos p,BlockState s,FluidState fluid) { return false; }
    static boolean bed(BlockState b) {
        return b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Blocks.GRAVEL) || b.is(Blocks.COBBLESTONE)
                || b.is(Blocks.MOSSY_COBBLESTONE) || b.is(Blocks.CALCITE) || b.is(Blocks.BASALT) || b.is(Blocks.TUFF);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) { return bed(w.getBlockState(p.below())); }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState near,LevelAccessor w,BlockPos p,BlockPos q) {
        if (d==Direction.DOWN && !bed(near)) return Blocks.AIR.defaultBlockState();
        w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        return s;
    }
    private static boolean free(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && !w.isOutsideBuildHeight(p) && w.getBlockState(p).is(Blocks.WATER)
                && w.getFluidState(p).isSource() && bed(w.getBlockState(p.below()));
    }
    static boolean place(LevelAccessor w,BlockPos p,int form) {
        return free(w,p) && w.setBlock(p,mat(form),UPDATE_CLIENTS);
    }
    private static int healthy(LevelReader w,BlockPos p) {
        if (w.getBiome(p).is(DrapeWorm.ABYSS)) return 1;
        return (p.getX()+p.getZ() & 2)==0?0:2;
    }
    static boolean conductive(LevelReader w,BlockPos source,BlockPos target) {
        if (target.getY()>source.getY() || source.getY()-target.getY()>StormBell.REACH
                || source.distSqr(target)>StormBell.REACH*StormBell.REACH) return false;
        var start=net.minecraft.world.phys.Vec3.atCenterOf(source);
        var end=net.minecraft.world.phys.Vec3.atCenterOf(target);
        int n=Math.max(1,(int)Math.ceil(start.distanceTo(end)*3));
        for (int i=0;i<=n;i++) {
            var q=BlockPos.containing(start.lerp(end,(double)i/n));
            if (!w.hasChunkAt(q) || !w.isWaterAt(q) || !w.getBlockState(q).getCollisionShape(w,q).isEmpty()) return false;
        }
        return true;
    }
    static boolean patch(WorldGenLevel w,BlockPos p,RandomSource r) {
        return p.getY()<=w.getSeaLevel()-3 && spread(w,p,r);
    }
    static boolean spread(WorldGenLevel w,BlockPos p,RandomSource r) {
        if (!w.hasChunkAt(p)) return false;
        var habitat=w.getBiome(p).is(SHELF)?SHELF:DrapeWorm.ABYSS;
        int size=7+r.nextInt(4);
        var colony=new ArrayList<BlockPos>(size);
        var edge=new ArrayList<BlockPos>();
        var seen=new HashSet<BlockPos>();
        edge.add(p);
        seen.add(p);
        // Expand along shared edges of one submerged rock shelf without jumping gaps
        while (!edge.isEmpty() && colony.size()<size) {
            var q=edge.remove(r.nextInt(edge.size()));
            if (!w.ensureCanWrite(q) || !free(w,q) || !w.isWaterAt(q.above()) || !w.getBiome(q).is(habitat)) continue;
            colony.add(q);
            for (var side:Direction.Plane.HORIZONTAL) {
                var next=q.relative(side);
                if (p.distSqr(next)<=9 && seen.add(next)) edge.add(next);
            }
        }
        // Reject isolated pockets before the first write
        if (colony.size()<4) return false;
        for (var q:colony) w.setBlock(q,mat(healthy(w,q)),UPDATE_CLIENTS);
        return true;
    }
    private static boolean collect(ServerLevel w,BlockPos p,Player player,String item) {
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)
                || !(w.getBlockState(p).getBlock() instanceof SeafloorVelvet colony)
                || w.getBlockState(p).getValue(FORM)==3 || !w.setBlock(p,mat(3),UPDATE_CLIENTS)) return false;
        w.scheduleTick(p,colony,1200);
        player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(item)));
        return true;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (s.getValue(FORM)==3 && s.canSurvive(w,p)) w.setBlock(p,mat(healthy(w,p)),UPDATE_CLIENTS);
    }
    // 踏过即尝试采样。同一次潜行驻足只提示一次，成功采到后继续站着也不报冷却。
    private static final class Step {
        long pos;
        int tick=Integer.MIN_VALUE;
    }
    private static final java.util.Map<Player,Step> STEPS=new java.util.WeakHashMap<>();
    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
        if (!(w instanceof ServerLevel server) || !(e instanceof Player player) || player.isCreative() || player.isSpectator()
                || !player.isShiftKeyDown() || !player.onGround() || !player.getMainHandItem().isEmpty()
                || Math.abs(player.getY()-p.getY())>.13 || !w.isWaterAt(BlockPos.containing(player.getEyePosition()))) return;
        if (p.equals(player.blockPosition())) {
            var step=STEPS.computeIfAbsent(player,k->new Step());
            boolean fresh=step.pos!=p.asLong() || step.tick<player.tickCount-1;
            step.pos=p.asLong();
            step.tick=player.tickCount;
            if (fresh && s.getValue(FORM)==3 && player.mayBuild() && w.mayInteract(player,p))
                HarvestAnimal.notice(player,"message.miststar.harvest.plant.velvet");
        }
        if (s.getValue(FORM)!=3) collect(server,p,player,DROP);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                        InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.BRUSH) && !stack.is(Items.PAPER)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.mayBuild() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (s.getValue(FORM)==3) {
            HarvestAnimal.notice(player,"message.miststar.harvest.plant.velvet");
            return ItemInteractionResult.FAIL;
        }
        boolean brush=stack.is(Items.BRUSH);
        if (w instanceof ServerLevel server && collect(server,p,player,brush?SECTION:FOLIO)) {
            if (brush) stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            else stack.consume(1,player);
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
    static final class Droplet extends Item {
        Droplet() { super(new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var w=ctx.getLevel();
            var p=ctx.getClickedPos().above();
            var actor=ctx.getPlayer();
            if (actor==null || ctx.getClickedFace()!=Direction.UP || !actor.mayBuild() || !w.hasChunkAt(p)
                    || !w.mayInteract(actor,p) || !actor.mayUseItemAt(p,Direction.UP,ctx.getItemInHand())
                    || !bed(w.getBlockState(p.below())) || !w.getBlockState(p).is(Blocks.WATER)
                    || !w.getFluidState(p).isSource()) return InteractionResult.PASS;
            if (w.isClientSide) return InteractionResult.SUCCESS;
            if (!place(w,p,3)) return InteractionResult.FAIL;
            w.scheduleTick(p,Shore.block(ID),1200);
            ctx.getItemInHand().consume(1,actor);
            if (actor instanceof ServerPlayer sp && !actor.isCreative() && actor.isUnderWater()) Wildlife.award(sp,"carry_the_reef");
            return InteractionResult.CONSUME;
        }
    }
}
