package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class SpireSkein extends Block {
    static final String ID="spire_skein_tree", WHOLE="spire_skein_whole_specimen_study",
            ROOT="spire_skein_rooted_landmark_study", CUT="spire_skein_tree_section_observation";
    static final IntegerProperty PART=IntegerProperty.create("part",0,463);
    private record Layout(int[][][] templates,int[][][] boxes) {}
    private static final Layout DATA=load();
    private static final VoxelShape[] SHAPES=new VoxelShape[464];
    private static Layout load() {
        try (var in=SpireSkein.class.getResourceAsStream("/assets/miststar/assembly/"+ID+".json");
             var reader=new InputStreamReader(Objects.requireNonNull(in),StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader,Layout.class);
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,SpireSkein::new));
        for (String item:List.of(WHOLE,ROOT,CUT)) Wildlife.item(item,()->new Item(new Item.Properties()));
    }
    SpireSkein() { super(Properties.of().strength(4,8).sound(SoundType.WOOD).noOcclusion()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PART); }
    static int[][] cells(int form) { return DATA.templates[form]; }
    static BlockState state(int part) { return Shore.block(ID).defaultBlockState().setValue(PART,part); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        int i=s.getValue(PART);
        if (SHAPES[i]==null) {
            var shape=Shapes.empty();
            for (var b:DATA.boxes[i]) shape=Shapes.joinUnoptimized(shape,box(b[0],b[1],b[2],b[3],b[4],b[5]),BooleanOp.OR);
            SHAPES[i]=shape.optimize();
        }
        return SHAPES[i];
    }
    private static final int MIN_SPACING=320;
    static boolean modelAnchor(ServerLevel level,BlockPos pos) {
        // 地标中心为空，每株骸的结算位置取模板中的南侧根脚。
        for (var base:Record.get(level).origins) if (pos.equals(base.south(2))) return true;
        return false;
    }

    private static final class Record extends SavedData {
        final List<BlockPos> origins=new ArrayList<>();
        static Record get(ServerLevel w) {
            return w.getDataStorage().computeIfAbsent(new Factory<>(Record::new,(tag,lookup)->{
                var saved=new Record();
                if (tag.contains("Origin")) saved.origins.add(BlockPos.of(tag.getLong("Origin")));
                if (tag.contains("Origins")) {
                    for (long v:tag.getLongArray("Origins")) {
                        var pos=BlockPos.of(v);
                        if (!saved.origins.contains(pos)) saved.origins.add(pos);
                    }
                }
                return saved;
            },null),"miststar_spire_skein");
        }
        boolean tooClose(BlockPos p) {
            long minSq=(long)MIN_SPACING*MIN_SPACING;
            for (var o:origins) {
                long dx=p.getX()-o.getX(),dz=p.getZ()-o.getZ();
                if (dx*dx+dz*dz<minSq) return true;
            }
            return false;
        }
        BlockPos containing(BlockPos p) {
            for (var o:origins) if (within(o,p)) return o;
            return null;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
            long[] arr=new long[origins.size()];
            for (int i=0;i<origins.size();i++) arr[i]=origins.get(i).asLong();
            tag.putLongArray("Origins",arr);
            return tag;
        }
    }

    // 在天荒古地可重复自然生成（不限单世界次数，相互间隔至少 320 格）。只查已加载地表，不为寻找地标强载新区块。
    @SubscribeEvent public static void approach(PlayerTickEvent.Post e) {
        var player=e.getEntity();
        if (player.tickCount%120!=0 || player.isSpectator() || !player.isAlive()
                || !(player.level() instanceof ServerLevel w) || !PlanetEcology.nativeWorld(w)
                || !w.getBiome(player.blockPosition()).is(HookedVine.HOME)) return;
        var dir=Direction.Plane.HORIZONTAL.getRandomDirection(w.random);
        var p=player.blockPosition().relative(dir,40+w.random.nextInt(20)).relative(dir.getClockWise(),w.random.nextInt(49)-24);
        if (Record.get(w).tooClose(p)) return;
        if (!w.hasChunksAt(p.offset(-14,0,-14),p.offset(14,0,14))) return;
        int top=Integer.MIN_VALUE,bottom=Integer.MAX_VALUE;
        for (int x=-12;x<=12;x++) for (int z=-12;z<=12;z++) {
            var q=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.offset(x,0,z));
            var ground=w.getBlockState(q.below());
            if (!w.getBiome(q).is(HookedVine.HOME) || !w.getWorldBorder().isWithinBounds(q)
                    || !(ground.is(BlockTags.SAND) || ground.is(BlockTags.DIRT) || ground.is(BlockTags.BASE_STONE_OVERWORLD)
                    || ground.is(BlockTags.TERRACOTTA) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.SANDSTONE))) return;
            top=Math.max(top,q.getY());
            bottom=Math.min(bottom,q.getY());
            if (top-bottom>6) return;
        }
        var base=new BlockPos(p.getX(),top,p.getZ());
        if (w.isOutsideBuildHeight(base.above(119)) ||
                !w.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        new AABB(base.offset(-12,-6,-12)).expandTowards(24,125,24)).isEmpty()) return;
        establish(w,base);
    }
    static boolean establish(ServerLevel w,BlockPos base) {
        var record=Record.get(w);
        if (record.tooClose(base) || !assemble(w,base,3,null)) return false;
        record.origins.add(base.immutable());
        record.setDirty();
        return true;
    }
    static boolean admin(ServerPlayer player,BlockPos base) {
        int form=player.isShiftKeyDown()?2:player.getOffhandItem().is(Items.PAPER)?1:player.getOffhandItem().is(Items.BRUSH)?3:0;
        return assemble(player.serverLevel(),base,form,player);
    }
    private static boolean clear(ServerLevel w,BlockPos p,Player player) {
        if (!w.hasChunkAt(p) || w.isOutsideBuildHeight(p) || !w.getWorldBorder().isWithinBounds(p)) return false;
        var s=w.getBlockState(p);
        if (player!=null) return s.isAir() && w.mayInteract(player,p);
        return s.isAir() || s.is(Shore.block("line_leaf_grass")) || s.is(Shore.block("dune_pattern_grass"));
    }
    static boolean assemble(ServerLevel w,BlockPos base,int form,Player player) {
        var blocks=new LinkedHashMap<BlockPos,BlockState>();
        for (int[] c:cells(form)) {
            var p=base.offset(c[0],c[1],c[2]);
            if (!clear(w,p,player)) return false;
            if (c[1]==0) {
                var q=p.below();
                if (form==3) while (q.getY()>=base.getY()-6 && clear(w,q,player)) {
                    blocks.put(q,state(0));
                    q=q.below();
                }
                if (!w.getBlockState(q).isFaceSturdy(w,q,Direction.UP)) return false;
            }
            var s=state(c[3]);
            if (player!=null && !w.isUnobstructed(s,p,CollisionContext.empty())) return false;
            blocks.put(p,s);
        }
        for (var cell:blocks.entrySet()) w.setBlock(cell.getKey(),cell.getValue(),UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE);
        return true;
    }
    static boolean within(BlockPos base,BlockPos p) {
        if (base==null) return false;
        int y=p.getY()-base.getY();
        double x=p.getX()-base.getX(),z=p.getZ()-base.getZ();
        return y>=-6 && y<=123 && x*x+z*z<=24*24;
    }
    static boolean near(ServerLevel w,BlockPos p) {
        var base=Record.get(w).containing(p);
        if (base==null) return false;
        var marker=base.offset(-2,0,2);
        return w.hasChunkAt(marker) && w.getBlockState(marker).equals(state(1));
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit) {
        var off=player.getOffhandItem();
        boolean whole=stack.is(Items.PAPER) && off.is(Items.BRUSH);
        if (hand!=InteractionHand.MAIN_HAND || !whole && !(stack.is(Items.BRUSH) && off.is(Items.PAPER)) || s.getValue(PART)>=5)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel level) {
            var base=Record.get(level).containing(p);
            if (base==null) return ItemInteractionResult.FAIL;
            String note=whole?WHOLE:p.getY()<base.getY()+4?ROOT:CUT;
            (whole?stack:off).consume(1,player);
            (whole?off:stack).hurtAndBreak(1,player,whole?EquipmentSlot.OFFHAND:EquipmentSlot.MAINHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(note)));
            if (note.equals(WHOLE)) Wildlife.award(player,"one_skein");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
