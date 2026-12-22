package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class Chimepipe extends Block {
    static final String ID="chimepipe_tree", LOG=ID+"_log", LEAVES=ID+"_leaves", PIPE=ID+"_tube";
    static final String[] TUBES={ID+"_tubes_amber",ID+"_tubes_jade",ID+"_tubes_rose"};
    static final BooleanProperty NATURAL=BooleanProperty.create("natural");
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape[] SHAPES=shapes();
    private final float pitch;

    static void register() {
        Miststar.FEATURES.register(ID,()->new Shore(ID));
        for (int i=0;i<TUBES.length;i++) {
            float pitch=new float[]{.79f,1,1.19f}[i];
            Shore.parts.put(TUBES[i],Miststar.BLOCKS.register(TUBES[i],()->new Chimepipe(pitch)));
        }
        Wildlife.item(PIPE,()->new Item(new Item.Properties()) {
            @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
                if (!w.isClientSide) {
                    float note=player.isShiftKeyDown()?.79f:player.getXRot()<-20?1.19f:1;
                    w.playSound(null,player.blockPosition(),WildSound.CHIMEPIPE.sound(),SoundSource.PLAYERS,.48f,note);
                    player.getCooldowns().addCooldown(this,12);
                }
                return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),w.isClientSide);
            }
        });
    }

    private static final TreeForms FORMS=new TreeForms(ID,"fan","fork","spiral");
    static void structure(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        FORMS.place(p,form,turns,put);
    }

    static boolean ledge(LevelReader w,BlockPos p) {
        var rock=w.getBlockState(p.below());
        return p.getY()>79 && w.getBiome(p).is(TianmingValley.ID)
                && (rock.is(BlockTags.BASE_STONE_OVERWORLD) || rock.is(Blocks.SMOOTH_BASALT) || rock.is(Blocks.CALCITE));
    }

    static boolean grow(WorldGenLevel w,BlockPos p,RandomSource random) {
        // 朝谷口的外沿落种，谷底石滩和已生星盘的岩面留空
        if (w.getBiome(p).is(TianmingValley.ID)) {
            if (p.getY()<80 || !w.isEmptyBlock(p)) return false;
            boolean rim=false;
            for (var side:Direction.Plane.HORIZONTAL) {
                if (!w.getBiome(p.relative(side,9)).is(TianmingValley.ID)) { rim=true; break; }
            }
            if (!rim) return false;
        } else if (random.nextInt(15)!=0) return false;
        return Grove.grow(w,p,ID,random.nextInt(3));
    }

    private static VoxelShape[] shapes() {
        var result=new VoxelShape[4];
        VoxelShape shape=Shapes.or(box(3.9,3.2,6,5.8,16,8),box(7.1,1.6,10.4,9.1,16,12.4),box(11.1,5.4,4.5,13.2,16,6.5));
        for (int i=0;i<4;i++) {
            result[i]=shape;
            var next=Shapes.empty();
            for (var b:shape.toAabbs()) next=Shapes.or(next,Shapes.box(1-b.maxZ,b.minY,b.minX,1-b.minZ,b.maxY,b.maxX));
            shape=next;
        }
        return result;
    }

    private Chimepipe(float pitch) {
        super(Properties.of().strength(.25f).noOcclusion().noCollission().sound(SoundType.BAMBOO));
        this.pitch=pitch;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH).setValue(NATURAL,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE,NATURAL); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACE,ctx.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state,Rotation r) { return state.setValue(FACE,r.rotate(state.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState state,Mirror m) { return rotate(state,m.getRotation(state.getValue(FACE))); }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter w,BlockPos p,CollisionContext c) {
        return SHAPES[state.getValue(FACE).get2DDataValue()];
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader w,BlockPos p) {
        return w.getBlockState(p.above()).isFaceSturdy(w,p.above(),Direction.DOWN);
    }
    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState adjacent,LevelAccessor w,BlockPos p,BlockPos other) {
        return side==Direction.UP && !canSurvive(state,w,p)?Blocks.AIR.defaultBlockState():state;
    }
    static boolean live(LevelReader w,BlockPos p) {
        var pipe=w.getBlockState(p);
        if (!(pipe.getBlock() instanceof Chimepipe) || !pipe.getValue(NATURAL) || !w.getBlockState(p.above()).is(Shore.block(LOG))) return false;
        var leaf=w.getBlockState(p.above(2));
        if (!leaf.is(Shore.block(LEAVES)) || leaf.getValue(LeavesBlock.PERSISTENT)) return false;
        for (var d:Direction.Plane.HORIZONTAL) if (w.isEmptyBlock(p.relative(d))) return true;
        return false;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (w instanceof ServerLevel server) {
            server.playSound(null,p,WildSound.CHIMEPIPE.sound(),SoundSource.BLOCKS,.52f,pitch);
            if (live(w,p)) Wildlife.award(player,"wind_singer");
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r) {
        if (r.nextInt(w.isRaining()?13:29)!=0 || !w.isEmptyBlock(p.below())) return;
        w.playLocalSound(p,WildSound.CHIMEPIPE.sound(),SoundSource.BLOCKS,.23f,pitch*(.97f+.06f*r.nextFloat()),false);
    }
}
