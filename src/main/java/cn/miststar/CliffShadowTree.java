package cn.miststar;

import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class CliffShadowTree extends Block {
    static final String ID="cliff_shadow_tree",SAMPLE=ID+"_fiber_sample";
    private static final String REGROWTH="miststar_cliff_fiber_ticks";
    private static final ResourceLocation BARRENS=ResourceLocation.parse("miststar:tianhuang_barrens");
    private static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    private static final IntegerProperty PANEL=IntegerProperty.create("panel",0,13);
    private static final VoxelShape SOUTH=box(0,0,0,16,16,1),NORTH=box(0,0,15,16,16,16);
    private static final VoxelShape EAST=box(0,0,0,1,16,16),WEST=box(15,0,0,16,16,16);

    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,CliffShadowTree::new));
        Wildlife.item(SAMPLE,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    private CliffShadowTree() {
        super(Properties.of().strength(.8f).sound(SoundType.WOOD).noOcclusion().noCollission()
                .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH).setValue(PANEL,0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE,PANEL); }
    @Override public boolean isLadder(BlockState s,LevelReader w,BlockPos p,LivingEntity e) { return true; }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return switch (s.getValue(FACE)) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> SOUTH;
        };
    }

    // 自下而上编排，底行只有居中的两块主干，左侧主干为全株原点
    private static int offset(int i) { return i<2?i:(i+2)%4-1; }
    private static BlockPos panel(BlockPos root,Direction face,int i) {
        return root.relative(face.getCounterClockWise(),offset(i)).above((i+2)/4);
    }
    static BlockPos root(BlockPos p,BlockState s) {
        int i=s.getValue(PANEL);
        return p.relative(s.getValue(FACE).getCounterClockWise(),-offset(i)).below((i+2)/4);
    }
    static void structure(BlockPos root,Direction face,BiConsumer<BlockPos,BlockState> put) {
        var s=Shore.block(ID).defaultBlockState().setValue(FACE,face);
        for (int i=0;i<14;i++) put.accept(panel(root,face,i),s.setValue(PANEL,i));
    }

    private static boolean rock(LevelReader w,BlockPos p,Direction face) {
        var wall=p.relative(face.getOpposite());
        var s=w.getBlockState(wall);
        return (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(BlockTags.TERRACOTTA)) && s.isFaceSturdy(w,wall,face);
    }

    private static boolean fits(LevelAccessor w,BlockPos root,Direction face,Player player) {
        if (face.getAxis().isVertical() || !rock(w,root,face)) return false;
        int anchors=0;
        for (int i=0;i<14;i++) {
            var p=panel(root,face,i);
            if (w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || !w.isEmptyBlock(p)) return false;
            if (w instanceof WorldGenLevel gen && !gen.ensureCanWrite(p)) return false;
            if (player!=null && (!player.mayBuild() || !player.level().mayInteract(player,p)
                    || !player.level().getWorldBorder().isWithinBounds(p))) return false;
            if (rock(w,p,face)) anchors++;
        }
        return anchors>=2;
    }

    static boolean place(LevelAccessor w,BlockPos root,Direction face,Player player) {
        if (!fits(w,root,face,player)) return false;
        structure(root,face,(p,s)->w.setBlock(p,s,UPDATE_CLIENTS));
        return true;
    }

    static boolean wild(WorldGenLevel w,BlockPos surface) {
        // 从崖顶向下寻找暴露的岩层，枝冠可以越过小段岩缝
        for (int depth=1;depth<=16;depth++) {
            var wall=surface.below(depth);
            for (var face:Direction.Plane.HORIZONTAL) {
                var p=wall.relative(face);
                if (w.isEmptyBlock(p) && w.getBiome(p).is(BARRENS) && place(w,p,face,null)) return true;
            }
        }
        return false;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        var face=c.getClickedFace();
        return fits(c.getLevel(),c.getClickedPos(),face,c.getPlayer())?defaultBlockState().setValue(FACE,face):null;
    }

    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity e,ItemStack stack) {
        if (!(w instanceof ServerLevel server)) return;
        structure(p,s.getValue(FACE),(q,part)->{
            if (!p.equals(q)) w.setBlock(q,part,UPDATE_CLIENTS);
        });
        int left=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt(REGROWTH);
        if (left>0) HarvestTempo.start(server,p,Math.min(left,HarvestTempo.Cycle.TOUGH.max));
        else HarvestTempo.get(server).clear(p);
    }

    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if (s.getValue(PANEL)==0 && d==s.getValue(FACE).getOpposite() && !rock(w,p,s.getValue(FACE)))
            return Blocks.AIR.defaultBlockState();
        return s;
    }

    @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
        super.onRemove(s,w,p,next,moving);
        if (w.isClientSide || next.is(this)) return;
        // 先移除主根，再按部位和朝向清除同株其余部分
        var face=s.getValue(FACE);
        if (s.getValue(PANEL)!=0) {
            var base=root(p,s);
            if (w.getBlockState(base)==defaultBlockState().setValue(FACE,face)) w.removeBlock(base,false);
            return;
        }
        structure(p,face,(q,part)->{
            if (w.getBlockState(q)==part) w.removeBlock(q,false);
        });
    }

    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder params) {
        // 玩家拆任一部位都按整株掉落，计时仍取该部位原先所属的树根
        var lootState=params.getOptionalParameter(LootContextParams.THIS_ENTITY) instanceof Player?s.setValue(PANEL,0):s;
        var drops=super.getDrops(lootState,params);
        var origin=params.getParameter(LootContextParams.ORIGIN);
        int left=HarvestTempo.ticks(params.getLevel(),root(BlockPos.containing(origin),s),this);
        if (left>0) for (var stack:drops) if (stack.is(asItem()))
            CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt(REGROWTH,left));
        return drops;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                        InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.SHEARS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var base=root(p,s);
        if (!player.mayBuild() || !w.mayInteract(player,p) || !w.mayInteract(player,base)) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server && w.hasChunkAt(base) && w.getBlockState(base).is(this)
                && !HarvestTempo.waiting(server,base,this,player,"message.miststar.harvest.plant.cliff")) {
            HarvestTempo.start(server,base,HarvestTempo.Cycle.TOUGH);
            server.playSound(null,p,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.7f,1.2f);
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SAMPLE)));
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
