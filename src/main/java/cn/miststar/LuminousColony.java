package cn.miststar;

import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.shapes.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

final class LuminousColony extends Block implements LiquidBlockContainer {
    static final String ID="luminous_colony";
    static final String DUST="luminous_colony_powder";
    static final int LIMIT=24, SPAN=7;
    private static final Direction[] SIDES=Direction.values();
    private static final ResourceLocation CAVE=Cocoon.id("deep_caverns");
    LuminousColony() {
        super(Properties.ofFullCopy(Blocks.GLOW_LICHEN).noCollission().noOcclusion().randomTicks()
                .lightLevel(s->s.getValue(LIT)?12:3));
        registerDefaultState(defaultBlockState().setValue(LIT,true).setValue(FACING,Direction.UP));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(LIT,FACING);
    }
    private static boolean support(BlockState rock) {
        return rock.is(BlockTags.SAND) || rock.is(Blocks.GRAVEL) || rock.is(Blocks.CLAY) || rock.is(BlockTags.DIRT)
                || rock.is(BlockTags.BASE_STONE_OVERWORLD) || rock.is(Blocks.COBBLESTONE) || rock.is(Blocks.BASALT)
                || rock.is(Blocks.STONE_BRICKS) || rock.is(Blocks.MOSSY_STONE_BRICKS);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return support(w.getBlockState(p.relative(s.getValue(FACING).getOpposite())));
    }
    private static boolean source(LevelAccessor w,BlockPos p) {
        var state=w.getBlockState(p);
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }
    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        var world=ctx.getLevel();
        var p=ctx.getClickedPos();
        if (!source(world,p) || !fits(world,p)) return null;
        return defaultBlockState().setValue(FACING,ctx.getClickedFace());
    }

    static final class Powder extends Item {
        Powder() { super(new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var w=ctx.getLevel();
            var p=ctx.getClickedPos().relative(ctx.getClickedFace());
            var player=ctx.getPlayer();
            if (!source(w,p) || !support(w.getBlockState(ctx.getClickedPos()))) return InteractionResult.PASS;
            if (player==null || !player.mayUseItemAt(p,ctx.getClickedFace(),ctx.getItemInHand()) || !w.mayInteract(player,p))
                return InteractionResult.FAIL;
            if (w.isClientSide) return InteractionResult.SUCCESS;
            if (!seed(w,p,ctx.getClickedFace())) return InteractionResult.FAIL;
            if (!player.getAbilities().instabuild) ctx.getItemInHand().shrink(1);
            return InteractionResult.CONSUME;
        }
    }

    // 从候选格同时检查所有接壤的菌群，遇到边界就终止，不请求新区块
    static boolean fits(LevelAccessor w,BlockPos p) {
        var seen=new HashSet<BlockPos>();
        var pending=new ArrayDeque<BlockPos>();
        seen.add(p);
        pending.add(p);
        int x0=p.getX(),y0=p.getY(),z0=p.getZ(),x1=x0,y1=y0,z1=z0;
        while (!pending.isEmpty()) {
            var q=pending.remove();
            for (var d:SIDES) {
                var n=q.relative(d);
                if (seen.contains(n)) continue;
                if (!w.hasChunkAt(n)) return false;
                if (!(w.getBlockState(n).getBlock() instanceof LuminousColony)) continue;
                if (seen.size()>=LIMIT) return false;
                x0=Math.min(x0,n.getX()); x1=Math.max(x1,n.getX());
                y0=Math.min(y0,n.getY()); y1=Math.max(y1,n.getY());
                z0=Math.min(z0,n.getZ()); z1=Math.max(z1,n.getZ());
                if (x1-x0>=SPAN || y1-y0>=SPAN || z1-z0>=SPAN) return false;
                seen.add(n);
                pending.add(n);
            }
        }
        return true;
    }
    static boolean seed(LevelAccessor w,BlockPos p,Direction face) {
        if (!w.hasChunkAt(p) || !source(w,p) || !w.hasChunkAt(p.relative(face.getOpposite()))) return false;
        var s=Shore.block(ID).defaultBlockState().setValue(FACING,face);
        return s.canSurvive(w,p) && fits(w,p) && w.setBlock(p,s,2);
    }

    private static boolean cavern(LevelAccessor w,BlockPos p) {
        return w instanceof WorldGenLevel level && Grove.biomeAt(level,p).is(CAVE);
    }

    static boolean patch(LevelAccessor w,BlockPos p,RandomSource rng) {
        if (p.getY()>w.getSeaLevel()-14) return false;
        // 海床下找封顶水腔，幽窟从地下锚点向上多看一段以覆盖高于锚点的洞顶
        boolean cave=cavern(w,p);
        int top=cave?Math.min(w.getSeaLevel()-14,p.getY()+12):p.getY()-2;
        int lowest=Math.max(w.getMinBuildHeight()+1,top-54);
        for (int y=top;y>=lowest;y--) {
            var q=p.atY(y);
            if (!source(w,q) || !support(w.getBlockState(q.above())) || !source(w,q.below())) continue;
            if (cave && !cavern(w,q)) continue;
            if (!seed(w,q,Direction.DOWN)) continue;
            var patch=new java.util.ArrayList<BlockPos>();
            patch.add(q);
            int size=7+rng.nextInt(8);
            for (int i=0;i<64 && patch.size()<size;i++) {
                var next=patch.get(rng.nextInt(patch.size())).relative(SIDES[rng.nextInt(SIDES.length)]);
                if (next.getY()>top || !source(w,next) || cave && !cavern(w,next)) continue;
                for (var face:SIDES) {
                    if (face==Direction.UP || !seed(w,next,face)) continue;
                    patch.add(next);
                    break;
                }
            }
            return true;
        }
        return false;
    }
    @Override protected FluidState getFluidState(BlockState s) { return Fluids.WATER.getSource(false); }
    @Override public boolean canPlaceLiquid(Player player,BlockGetter w,BlockPos p,BlockState s,Fluid fluid) { return false; }
    @Override public boolean placeLiquid(LevelAccessor w,BlockPos p,BlockState s,FluidState fluid) { return false; }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState near,LevelAccessor w,BlockPos p,BlockPos q) {
        if (d==s.getValue(FACING).getOpposite() && !support(near)) return Blocks.WATER.defaultBlockState();
        w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        return s;
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return switch(s.getValue(FACING)) {
            case UP -> box(1,0,1,15,3,15);
            case DOWN -> box(1,13,1,15,16,15);
            case NORTH -> box(1,1,13,15,15,16);
            case SOUTH -> box(1,1,0,15,15,3);
            case EAST -> box(0,1,1,3,15,15);
            case WEST -> box(13,1,1,16,15,15);
        };
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (!s.getValue(LIT)) {
            if (r.nextInt(5)==0) w.setBlockAndUpdate(p,s.setValue(LIT,true));
            return;
        }
        if (r.nextInt(8)!=0) return;
        var q=p.relative(SIDES[r.nextInt(SIDES.length)]);
        if (!w.hasChunkAt(q) || !source(w,q)) return;
        var normal=s.getValue(FACING);
        if (!w.hasChunkAt(q.relative(normal.getOpposite()))) return;
        if (support(w.getBlockState(q.relative(normal.getOpposite())))) seed(w,q,normal);
        else seed(w,q,SIDES[r.nextInt(SIDES.length)]);
    }
}
