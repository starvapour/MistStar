package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** 按已校验的分格样本装配，仅保存整数相对位置和状态名。 */
final class TreeForms {
    private record Cell(int x,int y,int z,String id,String axis,String facing,int distance) {}
    private record Layout(java.util.Map<String,Cell[]> templates) {}
    private final Cell[][] forms;

    TreeForms(String id,String... names) {
        try (var in=TreeForms.class.getResourceAsStream("/assets/miststar/assembly/"+id+".json");
             var reader=new InputStreamReader(Objects.requireNonNull(in,id),StandardCharsets.UTF_8)) {
            var all=new Gson().fromJson(reader,Layout.class).templates;
            forms=new Cell[names.length][];
            for (int i=0;i<names.length;i++) forms[i]=Objects.requireNonNull(all.get(names[i]),names[i]);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    void place(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        var rotation=Rotation.values()[turns];
        for (var c:forms[form]) {
            var state=Shore.block(c.id.substring("miststar:".length())).defaultBlockState();
            if (c.axis!=null) state=state.setValue(RotatedPillarBlock.AXIS,Direction.Axis.byName(c.axis));
            else if (c.facing!=null) state=state.setValue(Chimepipe.FACE,Direction.byName(c.facing)).setValue(Chimepipe.NATURAL,true);
            else if (state.hasProperty(LeavesBlock.DISTANCE)) state=state.setValue(LeavesBlock.DISTANCE,c.distance);
            put.accept(p.offset(new BlockPos(c.x,c.y,c.z).rotate(rotation)),state.rotate(rotation));
        }
    }
}
