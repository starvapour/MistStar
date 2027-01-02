package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.shapes.*;

/** 第 670 章客树，宿主独立着地，客树的木质枝干从树皮侧面向外生长。 */
final class Hostwood {
    static final String ID="hostwood_tree", SAMPLE=ID+"_branch_segment", CUT=ID+"_cutting";
    private static final String PAIR="hostwood_host_canopy_pair";
    static final String LOG=PAIR+"_log", BOARD=PAIR+"_planks", HOST=PAIR+"_host_leaf", GUEST=PAIR+"_guest_leaf";

    static void register() {
        Miststar.FEATURES.register(ID,()->new Shore(ID));
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG))));
        Shore.parts.put(BOARD,Miststar.BLOCKS.register(BOARD,()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        for (var key:List.of(HOST,GUEST))
            Shore.parts.put(key,Miststar.BLOCKS.register(key,()->new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES))));
        for (var key:List.of(LOG,BOARD,HOST,GUEST))
            Wildlife.item(key,()->new BlockItem(Shore.block(key),new Item.Properties()));
        for (var key:HostwoodCell.ids())
            Shore.parts.put(key,Miststar.BLOCKS.register(key,()->new HostwoodCell(key)));
        Shore.parts.put(CUT,Miststar.BLOCKS.register(CUT,Cutting::new));
        Wildlife.item(SAMPLE,()->new BlockItem(Shore.block(CUT),new Item.Properties()) {
            @Override public String getDescriptionId() { return "item.miststar."+SAMPLE; }
        });
    }

    private record Cell(int[] pos,String id,String axis) {}
    private record Scene(int[] guest_origin,Cell[] cells) {}
    private record Layout(Scene[] scenes) {}
    private record Tree(BlockPos graft,Map<BlockPos,BlockState> parts) {}

    private static final class Forms {
        static final List<Tree> TREES=load();
        private static BlockPos pos(int[] v) { return new BlockPos(v[0],v[1],v[2]); }
        private static List<Tree> load() {
            String path="/assets/miststar/assembly/"+PAIR+".json";
            try (var stream=Hostwood.class.getResourceAsStream(path);
                 var reader=new InputStreamReader(Objects.requireNonNull(stream,path),StandardCharsets.UTF_8)) {
                return Arrays.stream(new Gson().fromJson(reader,Layout.class).scenes).map(Forms::prepare).toList();
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        private static Tree prepare(Scene scene) {
            var tree=new LinkedHashMap<BlockPos,BlockState>();
            var queue=new ArrayDeque<BlockPos>();
            for (var c:scene.cells) {
                var p=pos(c.pos);
                var state=Shore.block(ResourceLocation.parse(c.id).getPath()).defaultBlockState();
                if (c.axis!=null) state=state.setValue(RotatedPillarBlock.AXIS,Direction.Axis.byName(c.axis));
                tree.put(p,state);
                if (!state.hasProperty(LeavesBlock.DISTANCE)) queue.add(p);
            }
            // 组合包没有叶距，从两棵树的全部木质段同时向外计算一次
            while (!queue.isEmpty()) {
                var p=queue.remove();
                int distance=tree.get(p).getOptionalValue(LeavesBlock.DISTANCE).orElse(0)+1;
                for (var side:Direction.values()) {
                    var q=p.relative(side);
                    var leaf=tree.get(q);
                    if (leaf!=null && leaf.getOptionalValue(LeavesBlock.DISTANCE).orElse(0)>distance) {
                        tree.put(q,leaf.setValue(LeavesBlock.DISTANCE,distance));
                        queue.add(q);
                    }
                }
            }
            return new Tree(pos(scene.guest_origin),tree);
        }
    }

    static void structure(BlockPos origin,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        var rotation=Rotation.values()[turns];
        Forms.TREES.get(form).parts.forEach((p,s)->put.accept(origin.offset(p.rotate(rotation)),s.rotate(rotation)));
    }

    static boolean grow(WorldGenLevel w,BlockPos origin,int form,int turns) {
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(origin,form,turns,plan::put);
        for (var p:plan.keySet()) {
            if (w.isOutsideBuildHeight(p) || !w.ensureCanWrite(p)) return false;
            var old=w.getBlockState(p);
            if (!old.isAir() && !old.is(BlockTags.REPLACEABLE_BY_TREES)) return false;
            if (p.getY()==origin.getY() && !w.getBlockState(p.below()).is(BlockTags.DIRT)) return false;
        }
        plan.forEach((p,s)->w.setBlock(p,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE));
        return true;
    }

    static boolean sprout(ServerLevel w,BlockPos root,int form) {
        return plan(w,root,form,w);
    }

    private static boolean plan(LevelReader w,BlockPos root,int form,ServerLevel target) {
        var cutting=w.getBlockState(root);
        if (!cutting.is(Shore.block(CUT)) || !cutting.canSurvive(w,root)) return false;
        var face=cutting.getValue(HostwoodCell.FACING);
        var rotation=Rotation.values()[Math.floorMod(face.get2DDataValue()-Direction.EAST.get2DDataValue(),4)];
        var tree=Forms.TREES.get(form);
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        // 以插枝为原点，仅取客树自身格子，整株能放下才替换插枝
        for (var entry:tree.parts.entrySet()) {
            var s=entry.getValue();
            if (!(s.getBlock() instanceof HostwoodCell) && !s.is(Shore.block(GUEST))) continue;
            var p=root.offset(entry.getKey().subtract(tree.graft).rotate(rotation));
            if (w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || !p.equals(root) && !w.isEmptyBlock(p)) return false;
            plan.put(p,s.rotate(rotation));
        }
        if (target!=null) plan.forEach((p,s)->target.setBlock(p,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE));
        return true;
    }

    private static final class Cutting extends Block implements BonemealableBlock {
        Cutting() {
            super(Properties.ofFullCopy(Blocks.OAK_SAPLING));
            registerDefaultState(defaultBlockState().setValue(HostwoodCell.FACING,Direction.EAST));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(HostwoodCell.FACING); }
        @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(HostwoodCell.FACING,r.rotate(s.getValue(HostwoodCell.FACING))); }
        @Override protected BlockState mirror(BlockState s,Mirror m) { return rotate(s,m.getRotation(s.getValue(HostwoodCell.FACING))); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return switch (s.getValue(HostwoodCell.FACING)) {
                case EAST -> box(0,3,3,13,15,13);
                case SOUTH -> box(3,3,0,13,15,13);
                case WEST -> box(3,3,3,16,15,13);
                default -> box(3,3,3,13,15,16);
            };
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            var side=context.getClickedFace();
            return side.getAxis().isHorizontal()?defaultBlockState().setValue(HostwoodCell.FACING,side):null;
        }
        @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
            var out=s.getValue(HostwoodCell.FACING);
            var support=p.relative(out.getOpposite());
            for (int y=0;y<2;y++) for (int z=0;z<2;z++) {
                var q=support.above(y).relative(out.getClockWise(),z);
                var bark=w.getBlockState(q);
                if (!bark.is(BlockTags.LOGS) || bark.getOptionalValue(RotatedPillarBlock.AXIS).orElse(Direction.Axis.Y)!=Direction.Axis.Y
                        || !bark.isFaceSturdy(w,q,out)) return false;
            }
            return true;
        }
        @Override protected BlockState updateShape(BlockState s,Direction side,BlockState neighbor,LevelAccessor w,BlockPos p,BlockPos q) {
            return canSurvive(s,w,p)?s:Blocks.AIR.defaultBlockState();
        }
        @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity placer,ItemStack item) {
            if (w instanceof ServerLevel && placer instanceof Player player) Wildlife.award(player,"living_graft");
        }
        @Override protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,
                BlockState s,Level w,BlockPos p,net.minecraft.world.entity.player.Player player,
                net.minecraft.world.InteractionHand hand,net.minecraft.world.phys.BlockHitResult hit) {
            if (stack.is(net.minecraft.world.item.Items.BONE_MEAL) && !isValidBonemealTarget(w,p,s)) {
                if (!w.isClientSide) player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.miststar.growth_blocked"),true);
                return net.minecraft.world.ItemInteractionResult.sidedSuccess(w.isClientSide);
            }
            return super.useItemOn(stack,s,w,p,player,hand,hit);
        }

        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) {
            return plan(w,p,0,null) || plan(w,p,1,null);
        }
        @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return r.nextFloat()<.45f; }
        @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
            int form=r.nextInt(2);
            if (!sprout(w,p,form)) sprout(w,p,1-form);
        }
        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (!canSurvive(s,w,p)) w.destroyBlock(p,true);
            else if (r.nextInt(14)==0 && w.getMaxLocalRawBrightness(p.above())>=9) performBonemeal(w,r,p,s);
        }
    }
}
