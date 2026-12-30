package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.phys.shapes.*;

final class Grove {
    private static final net.minecraft.resources.ResourceLocation FOREST=net.minecraft.resources.ResourceLocation.parse("miststar:moonlight_forest");
    static final String MOON="common_moonprayer_tree", LIGHT="longlight_tree_living", ELDER="moonprayer_ancestor";
    static final String SEED=MOON+"_seed", SAPLING=LIGHT+"_sapling", LEAF="moonprayer_tree_leaf";
    static final BooleanProperty MATURE=BooleanProperty.create("mature");
    static final List<String> TIMBER=List.of(Frontier.SAND,Frontier.GLOW,ThawTree.ID,Ironbark.ID,"rain_canopy_tree","sea_salt_tree");
    static final List<String> TREES=List.of(MOON,LIGHT,ELDER,DawnMist.ID,Chimepipe.ID,DreamPollen.ID,Needlewood.ID);
    static String source(String name) {
        if (name.equals(LEAF)) return ELDER;
        if (name.equals(Heartbind.RESIN)) return MOON;
        for (var tree:TREES) if (name.startsWith(tree+"_")) return tree;
        return "";
    }

    static void register() {
        SpireTree.register();
        Shore.parts.put(SpireTree.SEED,Miststar.BLOCKS.register(SpireTree.SEED,()->new Sprout(SpireTree.ID)));
        StasisTree.register();
        Shore.parts.put(StasisTree.SEED,Miststar.BLOCKS.register(StasisTree.SEED,()->new Sprout(StasisTree.ID)));
        Ghostface.register();
        Shore.parts.put(Ghostface.SEED,Miststar.BLOCKS.register(Ghostface.SEED,()->new Sprout(Ghostface.ID)));
        Needlewood.register();
        Shore.parts.put(Needlewood.SEED,Miststar.BLOCKS.register(Needlewood.SEED,()->new Sprout(Needlewood.ID)));
        DreamPollen.register();
        Shore.parts.put(DreamPollen.SEED,Miststar.BLOCKS.register(DreamPollen.SEED,()->new Sprout(DreamPollen.ID)));
        Chimepipe.register();
        Shore.parts.put(DawnMist.SEED,Miststar.BLOCKS.register(DawnMist.SEED,()->new Sprout(DawnMist.ID)));
        Shore.parts.put(DewBranch.ID,Miststar.BLOCKS.register(DewBranch.ID,DewBranch::new));
        Miststar.FEATURES.register(DawnMist.ID,()->new Shore(DawnMist.ID));
        Wildlife.item(DawnMist.DEW,()->new Item(new Item.Properties()));
        for (var tree:List.of(MOON,LIGHT)) {
            var key=tree+"_sapling";
            Shore.parts.put(key,Miststar.BLOCKS.register(key,()->new Sprout(tree)));
            Wildlife.item(tree.equals(MOON)?SEED:key,()->new BlockItem(Shore.block(key),new Item.Properties()));
        }
        for (var tree:List.of(Frontier.SAND,"sea_salt_tree")) {
            var key=tree+"_leaves";
            Shore.parts.put(key,Miststar.BLOCKS.register(key,()->new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES))));
            Wildlife.item(key,()->new BlockItem(Shore.block(key),new Item.Properties()));
        }
        for (var id:TIMBER) {
            boolean iron=id.equals(Ironbark.ID);
            for (String suffix:List.of("_log","_planks")) {
                var key=id+suffix;
                Shore.parts.put(key,Miststar.BLOCKS.register(key,()->{
                    boolean log=suffix.equals("_log");
                    var settings=Properties.ofFullCopy(iron?Blocks.STONE:log?Blocks.OAK_LOG:Blocks.OAK_PLANKS);
                    if (iron) settings.strength(5,6);
                    return log?new RotatedPillarBlock(settings):new Block(settings);
                }));
                Wildlife.item(key,()->new BlockItem(Shore.block(key),new Item.Properties()));
            }
        }
        Wildlife.item(Heartbind.SEGMENT,Heartbind.Cutting::new);
        Wildlife.item(Heartbind.RESIN,()->new GlowInkSacItem(new Item.Properties()));
        Wildlife.item(LEAF,()->new Item(new Item.Properties()) {
            @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
                var stack=player.getItemInHand(hand);
                if (!player.hasEffect(MobEffects.POISON)) return InteractionResultHolder.pass(stack);
                if (!level.isClientSide && player.removeEffect(MobEffects.POISON)) stack.consume(1,player);
                return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
            }
        });
        for (var tree:TREES) {
            if (!tree.equals(DreamPollen.ID)) Shore.parts.put(tree+"_leaves",Miststar.BLOCKS.register(tree+"_leaves",()->tree.equals(DawnMist.ID)?new DawnMist():new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES))));
            Shore.parts.put(tree+"_log",Miststar.BLOCKS.register(tree+"_log",()->tree.equals(Needlewood.ID)?new Needlewood():tree.equals(MOON)?new Heartbind(Properties.ofFullCopy(Blocks.OAK_LOG)):new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG))));
            Shore.parts.put(tree+"_planks",Miststar.BLOCKS.register(tree+"_planks",()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        }
        Shore.parts.put(ELDER+"_panel",Miststar.BLOCKS.register(ELDER+"_panel",()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Miststar.FEATURES.register("mixed_grove",()->new Shore("mixed_grove"));
    }

    static boolean part(String key) {
        if (key.equals(MOON+"_sapling") || key.equals(SAPLING)) return true;
        for (var tree:TIMBER) if (key.equals(tree+"_log") || key.equals(tree+"_planks") || key.equals(tree+"_leaves")) return true;
        return false;
    }

    // 按树冠计算叶距时的顺序保留相对坐标和状态，每株的树脂、根脚和地形适配仍在投放时处理
    private static Map<BlockPos,BlockState> layout(Crown tree) {
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        tree.send(plan::put);
        return Collections.unmodifiableMap(plan);
    }

    private static final class Ordinary {
        static final List<Map<BlockPos,BlockState>> MOONS=build(MOON),LIGHTS=build(LIGHT);
        private static List<Map<BlockPos,BlockState>> build(String id) {
            var plans=new ArrayList<Map<BlockPos,BlockState>>();
            for (int form=0;form<3;form++) {
                var tree=new Crown(id);
                tree.ordinary(BlockPos.ZERO,id,form);
                plans.add(layout(tree));
            }
            return List.copyOf(plans);
        }
    }

    private static final class Elder {
        static final Map<BlockPos,BlockState> PLAN=build();
        static final List<BlockPos> ROOTS=PLAN.keySet().stream().filter(p->p.getY()==0).toList();
        static final List<BlockPos> BASE=PLAN.keySet().stream().filter(p->p.getY()<12).toList();
        private static Map<BlockPos,BlockState> build() {
            var tree=new Crown(ELDER);
            tree.ancestor();
            return layout(tree);
        }
    }
    static void structure(String id,int form,BlockPos p,BiConsumer<BlockPos,BlockState> put) {
        if (SpireTree.ID.equals(id)) {
            SpireTree.structure(p,form,0,put);
            return;
        }
        if (StasisTree.ID.equals(id)) {
            StasisTree.structure(p,form,0,put);
            return;
        }
        if (Ghostface.ID.equals(id)) {
            Ghostface.structure(p,form,0,put);
            return;
        }
        if (Needlewood.ID.equals(id)) {
            Needlewood.structure(p,form,0,put);
            return;
        }
        if (DreamPollen.ID.equals(id)) {
            DreamPollen.structure(p,form,0,put);
            return;
        }
        if (Chimepipe.ID.equals(id)) {
            Chimepipe.structure(p,form,0,put);
            return;
        }
        if (DawnMist.ID.equals(id)) {
            DawnMist.structure(p,form,0,put);
            return;
        }
        if (ELDER.equals(id)) {
            Elder.PLAN.forEach((at,state)->put.accept(p.offset(at),state));
            return;
        }
        if ((MOON.equals(id) || LIGHT.equals(id)) && form>=0 && form<3) {
            var plans=MOON.equals(id)?Ordinary.MOONS:Ordinary.LIGHTS;
            plans.get(form).forEach((at,state)->put.accept(p.offset(at),state));
            return;
        }
        var tree=new Crown(id);
        tree.ordinary(p,id,form);
        tree.send(put);
    }

    // 外支撑遇到缓坡时延伸至土层，遇到已有建筑则取消整株
    static boolean anchor(LevelReader w,BlockPos p,Map<BlockPos,BlockState> plan) {
        return anchor(w,p,plan,true);
    }

    private static boolean clearForTree(BlockState state,boolean wild) {
        return state.isAir() || state.is(BlockTags.REPLACEABLE_BY_TREES)
                || wild && state.getBlock() instanceof NativeMeadow.Grass;
    }

    private static boolean anchor(LevelReader w,BlockPos p,Map<BlockPos,BlockState> plan,boolean wild) {
        var log=Shore.block(ELDER+"_log").defaultBlockState();
        for (var root:Elder.ROOTS) {
            var foot=p.offset(root);
            while (foot.getY()<p.getY()+5 && w.getBlockState(foot).is(BlockTags.DIRT)) {
                if (plan.remove(foot)!=log) return false;
                foot=foot.above();
            }
            var site=w.getBlockState(foot);
            if (plan.get(foot)!=log || site.is(BlockTags.DIRT) || !site.getFluidState().isEmpty()) return false;
            // 低侧从原根逐格续同种直木，只有新脚底需要世界中的实体支撑
            for (int i=0;i<6;i++) {
                var under=w.getBlockState(foot.below());
                if (!clearForTree(under,wild) || under.hasBlockEntity() || !under.getFluidState().isEmpty()) break;
                foot=foot.below();
                if (plan.putIfAbsent(foot,log)!=null) return false;
            }
            var floor=w.getBlockState(foot.below());
            if (floor.is(BlockTags.LEAVES) || !floor.getFluidState().isEmpty()
                    || !floor.isFaceSturdy(w,foot.below(),Direction.UP)) return false;
        }
        return true;
    }

    static boolean grow(WorldGenLevel w,BlockPos p,String id,int form) {
        return grow(w,p,id,form,false);
    }

    static boolean grow(WorldGenLevel w,BlockPos p,String id,int form,boolean wild) {
        var soil=w.getBlockState(p.below());
        if (!soil.is(BlockTags.DIRT) && !(DreamPollen.ID.equals(id) && DreamPollen.sand(soil))
                && !(Chimepipe.ID.equals(id) && Chimepipe.ledge(w,p))) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        if (DawnMist.ID.equals(id)) DawnMist.structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        else if (SpireTree.ID.equals(id)) SpireTree.structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        else if (StasisTree.ID.equals(id)) StasisTree.structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        else if (Ghostface.ID.equals(id)) Ghostface.structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        else if (Needlewood.ID.equals(id)) Needlewood.structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        else if (DreamPollen.ID.equals(id)) DreamPollen.structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        else if (Chimepipe.ID.equals(id)) Chimepipe.structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        else structure(id,form,p,plan::put);
        if (wild && MOON.equals(id) && Heartbind.bearsResin(p) && !(w.getBlockState(p).getBlock() instanceof Sprout))
            Heartbind.naturalSeep(plan,p);
        boolean elder=ELDER.equals(id);
        if (elder && !anchor(w,p,plan,wild)) return false;
        for (var pos:plan.keySet()) {
            if (w.isOutsideBuildHeight(pos) || !w.ensureCanWrite(pos)) return false;
            var old=w.getBlockState(pos);
            if (pos.equals(p) && old.getBlock() instanceof Sprout sprout && id.equals(sprout.id)) continue;
            if (!clearForTree(old,wild)) return false;
            if (!elder && pos.getY()==p.getY() && !w.getBlockState(pos.below()).isFaceSturdy(w,pos.below(),Direction.UP)) return false;
        }
        plan.forEach((at,state)->w.setBlock(at,state,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        return true;
    }

    // 两轴分别平移四区块网格，每组只在中央四块中选一处，相邻候选至少间隔三块
    static boolean elderSite(long seed,ChunkPos chunk) {
        long shift=RandomSupport.mixStafford13(seed*14831L+7853);
        int x=chunk.x+(int)(shift&3), z=chunk.z+(int)((shift>>>32)&3);
        long pick=RandomSupport.mixStafford13(Math.floorDiv(x,4)*104729L+Math.floorDiv(z,4)*15485863L+seed*59149L);
        return Math.floorMod(x,4)==1+(pick&1) && Math.floorMod(z,4)==1+((pick>>>32)&1);
    }

    // 自然树只限制树脚，树冠可以越过林缘
    // 区块装饰边缘的群系抖动还能偏出一个采样格，直接从同一种子的气候取值。
    static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biomeAt(WorldGenLevel w,BlockPos p) {
        if (!(w instanceof net.minecraft.server.level.WorldGenRegion)) return w.getBiome(p);
        return w.getBiomeManager().withDifferentSource(w::getUncachedNoiseBiome).getBiome(p);
    }

    // 邻区先长出的环树也算成活。核对土上连续的自然树干和树冠，不把散木算作一株。
    private static boolean ringTree(WorldGenLevel w,BlockPos top) {
        var leaf=Shore.block(MOON+"_leaves");
        boolean crown=false;
        for (int i=1;i<=12;i++) {
            var q=top.below(i);
            var state=w.getBlockState(q);
            if (state.is(leaf) && !state.getValue(LeavesBlock.PERSISTENT)) crown=true;
            if (crown && state.getBlock() instanceof Heartbind && state.getValue(Heartbind.BAND)==1
                    && w.getBlockState(q.below()).is(BlockTags.DIRT)) {
                var second=w.getBlockState(q.above());
                return second.getBlock() instanceof Heartbind && second.getValue(Heartbind.BAND)==2;
            }
        }
        return false;
    }

    // 野生祖树在原中心一格内找空隙，先查根盘，避开已有树干，整株通过才落地。
    private static boolean wildElder(WorldGenLevel w,Heightmap.Types height,BlockPos mid) {
        candidate: for (var center:BlockPos.withinManhattan(mid,1,0,1)) {
            var foot=w.getHeightmapPos(height,center);
            if (w.getBlockState(foot.below()).getBlock() instanceof NativeMeadow.Grass) foot=foot.below();
            if (!biomeAt(w,foot).is(FOREST) || !w.getBlockState(foot.below()).is(BlockTags.DIRT)) continue;
            for (var rel:Elder.BASE) {
                var old=w.getBlockState(foot.offset(rel));
                if (!clearForTree(old,true) && !(rel.getY()<5 && old.is(BlockTags.DIRT))) continue candidate;
            }
            if (grow(w,foot,ELDER,0,true)) return true;
        }
        return false;
    }

    static boolean populate(WorldGenLevel w,BlockPos origin,RandomSource random) {
        var height=w instanceof ServerLevel?Heightmap.Types.WORLD_SURFACE:Heightmap.Types.WORLD_SURFACE_WG;
        var chunk=new ChunkPos(origin);
        var mid=chunk.getMiddleBlockPosition(0);
        boolean grove=random.nextInt(5)==0;
        int made=0, existing=0;
        for (int i=0;i<(grove?9:4);i++) {
            if (grove && i==4) continue;
            int x=grove?(i%3-1)*16:(i%2*2-1)*4+random.nextInt(3)-1;
            int z=grove?(i/3-1)*16:(i/2*2-1)*4+random.nextInt(3)-1;
            var foot=w.getHeightmapPos(height,mid.offset(x,0,z));
            if (grove && w.getBlockState(foot.below()).getBlock() instanceof NativeMeadow.Grass) foot=foot.below();
            var id=grove || random.nextInt(5)<3?MOON:LIGHT;
            int form=random.nextInt(3);
            if (!Grove.biomeAt(w,foot).is(FOREST)) continue;
            // 密植会跨区块。不能抢占邻区预留给祖树的中心柱。
            if (grove && elderSite(w.getSeed(),new ChunkPos(foot))) continue;
            if (grow(w,foot,id,form,true)) made++;
            else if (grove && ringTree(w,foot)) existing++;
        }
        if (grove && made+existing>=6 && random.nextInt(4)==0 && elderSite(w.getSeed(),chunk)
                && wildElder(w,height,mid)) return true;
        return made>0;
    }

    private static final class Sprout extends BushBlock implements BonemealableBlock {
        final String id;
        @Override protected com.mojang.serialization.MapCodec<? extends BushBlock> codec() {
            return com.mojang.serialization.MapCodec.unit(this);
        }
        @Override protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,BlockState s,Level w,BlockPos p,
                net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand,net.minecraft.world.phys.BlockHitResult hit) {
            if (StasisTree.ID.equals(id) && stack.is(net.minecraft.world.item.Items.SHEARS))
                return StasisTree.shape(stack,w,p,player,hand);
            return super.useItemOn(stack,s,w,p,player,hand,hit);
        }
        Sprout(String id) { super(Properties.ofFullCopy(Blocks.OAK_SAPLING)); this.id=id; }
        @Override protected boolean mayPlaceOn(BlockState soil,BlockGetter w,BlockPos p) {
            return super.mayPlaceOn(soil,w,p) || DreamPollen.ID.equals(id) && DreamPollen.sand(soil);
        }
        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return true; }
        @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return r.nextFloat()<.45f; }
        @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
            int start=r.nextInt(3);
            for (int i=0;i<3;i++) if (grow(w,p,id,(start+i)%3)) {
                NativeMeadow.treeGrown(w,p,r);
                if (LIGHT.equals(id)) GlowdanceInsect.colonize(w,p);
                return;
            }
        }
        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (r.nextInt(14)==0 && w.getMaxLocalRawBrightness(p.above())>=9) performBonemeal(w,r,p,s);
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
            return box(2,0,2,14,13,14);
        }
    }
}
