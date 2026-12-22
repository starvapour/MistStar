package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.*;

/** 第 670 章的木质客树枝段。每格独立，接触关系不参与破坏或邻格更新。 */
final class HostwoodCell extends Block {
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    private record Placement(String id,int[][] selectionBoxes) {}
    private record Layout(Placement[] placements) {}
    private static final Map<String,VoxelShape[]> SHAPES=load();
    private static final List<String> IDS=List.copyOf(SHAPES.keySet());
    private final VoxelShape[] shapes;

    static List<String> ids() { return IDS; }

    HostwoodCell(String id) {
        super(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion().forceSolidOff());
        shapes=Objects.requireNonNull(SHAPES.get(id),id);
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.EAST));
    }

    private static Map<String,VoxelShape[]> load() {
        var result=new LinkedHashMap<String,VoxelShape[]>();
        String path="/assets/miststar/assembly/hostwood_tree.json";
        try (var stream=HostwoodCell.class.getResourceAsStream(path);
             var reader=new InputStreamReader(Objects.requireNonNull(stream,path),StandardCharsets.UTF_8)) {
            for (var cell:new Gson().fromJson(reader,Layout.class).placements) {
                var id=ResourceLocation.parse(cell.id);
                if (!id.getNamespace().equals("miststar") || result.containsKey(id.getPath()) || cell.selectionBoxes.length==0)
                    throw new IllegalStateException("Invalid hostwood cell "+id);
                result.put(id.getPath(),CellShapes.rotations(cell.id,cell.selectionBoxes));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return result;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACING,r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return rotate(s,m.getRotation(s.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return shapes[s.getValue(FACING).get2DDataValue()];
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return getShape(s,w,p,c);
    }
    @Override public ItemStack getCloneItemStack(LevelReader w,BlockPos p,BlockState s) {
        return new ItemStack(Wildlife.get(Hostwood.SAMPLE));
    }
    @Override public ItemStack getCloneItemStack(BlockState s,HitResult target,LevelReader w,BlockPos p,Player player) {
        return getCloneItemStack(w,p,s);
    }
}
