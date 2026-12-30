package cn.miststar;

import com.google.common.base.Suppliers;
import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** 按已校验的分格样本装配，保留各朝向的相对坐标和状态。 */
final class TreeForms {
    private record Cell(int x,int y,int z,String id,String axis,String facing,int distance) {}
    private record Layout(java.util.Map<String,Cell[]> templates) {}
    private record Part(int x,int y,int z,BlockState state) {}
    private final List<Supplier<Part[][]>> forms=new ArrayList<>();

    TreeForms(String id,String... names) {
        try (var in=TreeForms.class.getResourceAsStream("/assets/miststar/assembly/"+id+".json");
             var reader=new InputStreamReader(Objects.requireNonNull(in,id),StandardCharsets.UTF_8)) {
            var all=new Gson().fromJson(reader,Layout.class).templates;
            for (var name:names) {
                var cells=Objects.requireNonNull(all.get(name),name);
                // 注册阶段只读取样本，首次使用该树形时再解析方块并向各生成线程共享结果
                forms.add(Suppliers.memoize(()->orient(cells)));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static Part[][] orient(Cell[] cells) {
        var rotations=Rotation.values();
        var parts=new Part[rotations.length][cells.length];
        for (int i=0;i<cells.length;i++) {
            var c=cells[i];
            var pos=new BlockPos(c.x,c.y,c.z);
            var state=Shore.block(c.id.substring("miststar:".length())).defaultBlockState();
            if (c.axis!=null) state=state.setValue(RotatedPillarBlock.AXIS,Direction.Axis.byName(c.axis));
            else if (c.facing!=null) state=state.setValue(Chimepipe.FACE,Direction.byName(c.facing)).setValue(Chimepipe.NATURAL,true);
            else if (state.hasProperty(LeavesBlock.DISTANCE)) state=state.setValue(LeavesBlock.DISTANCE,c.distance);
            for (var rotation:rotations) {
                var at=pos.rotate(rotation);
                parts[rotation.ordinal()][i]=new Part(at.getX(),at.getY(),at.getZ(),state.rotate(rotation));
            }
        }
        return parts;
    }

    void place(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        for (var part:forms.get(form).get()[turns]) put.accept(p.offset(part.x,part.y,part.z),part.state);
    }
}
