package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;

final class CanyonSapling extends Block implements BonemealableBlock {
    static final String ID="canyon_sideways_sapling", SAMPLE=ID+"_observation";
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    private static final ResourceLocation HOME=ResourceLocation.parse("miststar:xundi_rift");
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,CanyonSapling::new));
        Wildlife.item(SAMPLE,()->new BlockItem(Shore.block(ID),new Item.Properties()){
            @Override public int getBurnTime(ItemStack stack,net.minecraft.world.item.crafting.RecipeType<?> type) {
                return Items.OAK_SAPLING.getDefaultInstance().getBurnTime(type);
            }
        });
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    CanyonSapling() {
        super(Properties.of().noCollission().noOcclusion().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.EAST));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return s.setValue(FACE,m.mirror(s.getValue(FACE))); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return switch (s.getValue(FACE)) {
            case EAST -> box(0,5,2,14.5,13,13.5);
            case SOUTH -> box(2.5,5,0,14,13,14.5);
            case WEST -> box(1.5,5,2.5,16,13,14);
            default -> box(2,5,1.5,13.5,13,16);
        };
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var face=s.getValue(FACE);
        var wall=p.relative(face.getOpposite());
        if (!w.hasChunkAt(wall)) return false;
        var rock=w.getBlockState(wall);
        return (rock.is(BlockTags.BASE_STONE_OVERWORLD) || rock.is(BlockTags.TERRACOTTA)
                || rock.is(Blocks.RED_SANDSTONE) || rock.is(Blocks.SANDSTONE))
                && rock.getFluidState().isEmpty() && rock.isFaceSturdy(w,wall,face);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        return d==s.getValue(FACE).getOpposite() && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }

    static BlockState sprout(LevelReader w,BlockPos p,Direction face) {
        if (!face.getAxis().isHorizontal() || w.isOutsideBuildHeight(p) || !w.hasChunkAt(p)
                || !w.getWorldBorder().isWithinBounds(p) || !w.isEmptyBlock(p)) return null;
        var bud=Shore.block(ID).defaultBlockState().setValue(FACE,face);
        return bud.canSurvive(w,p)?bud:null;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return sprout(ctx.getLevel(),ctx.getClickedPos(),ctx.getClickedFace());
    }
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity e,ItemStack stack) {
        if (e instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator() && exposed(w,p))
            Wildlife.award(player,"a_place_on_the_wall");
    }
    @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) {
        return s.is(this) && s.canSurvive(w,p);
    }
    @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return true; }
    @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
        if (w.getBlockState(p)==s && isValidBonemealTarget(w,p,s)) popResource(w,p,new ItemStack(Wildlife.get(SAMPLE)));
    }

    static boolean range(Holder<Biome> b) { return b.is(HOME); }
    private static boolean exposed(LevelReader w,BlockPos p) {
        return !w.isOutsideBuildHeight(p.below(2)) && w.isEmptyBlock(p.below()) && w.isEmptyBlock(p.below(2));
    }
    static BlockState cliff(LevelReader w,BlockPos p,Direction face) {
        var bud=sprout(w,p,face);
        return bud!=null && exposed(w,p) && bud.canSurvive(w,p.below())?bud:null;
    }
    static boolean patch(WorldGenLevel w,BlockPos top) {
        if (w.isOutsideBuildHeight(top) || !w.hasChunkAt(top) || !range(w.getBiome(top))) return false;
        for (var face:Direction.Plane.HORIZONTAL) {
            var rim=top.relative(face);
            for (int i=1;i<=16;i++) {
                var p=rim.below(i);
                if (w.isOutsideBuildHeight(p.below(2)) || !w.hasChunkAt(p) || !w.ensureCanWrite(p) || !w.isEmptyBlock(p)) break;
                var bud=cliff(w,p,face);
                if (bud!=null && range(w.getBiome(p))) return w.setBlock(p,bud,UPDATE_CLIENTS);
            }
        }
        return false;
    }
}
