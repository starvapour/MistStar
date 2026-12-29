package cn.miststar;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import static cn.miststar.Storage.Part;

// 图纸坐标从正面左下角起算，x 向右、y 向上、z 向后。预览和投影使用同一张用料表。
final class StoragePlan {
    record Slot(BlockPos local,Part part,Direction face) {
        BlockPos locate(BlockPos origin,Direction front,int width) {
            return origin.relative(front.getCounterClockWise(),local.getX()-width/2)
                    .relative(front,-local.getZ()).above(local.getY()-1);
        }
    }

    final Storage.Kind kind;
    final Part unit;
    final int tier,width,depth,height,inner;
    int revision;
    final List<Slot> slots=new ArrayList<>();
    final EnumMap<Part,Block> blocks=new EnumMap<>(Part.class);
    private final Set<BlockPos> ports=new HashSet<>(),cells=new HashSet<>();

    StoragePlan(Storage.Kind kind,int tier) {
        this(kind,tier,switch (kind) { case LIQUID -> 6; case GAS -> 5; default -> 7; },
                kind==Storage.Kind.ITEM?6:5,switch (kind) { case LIQUID -> 6; case GAS -> 7; default -> 5; });
        ports.add(new BlockPos(width-1,1,1));
        ports.add(new BlockPos(width-1,height-2,depth-2));
        fill(true);
    }

    private StoragePlan(Storage.Kind kind,int tier,int width,int depth,int height) {
        this.kind=kind;
        this.unit=Part.valueOf(kind.name());
        this.tier=tier;
        this.width=width;
        this.depth=depth;
        this.height=height;
        inner=(width-2)*(depth-2)*(height-2);
        for (var part:List.of(unit,Part.SHELL,Part.PORT))
            blocks.put(part,BuiltInRegistries.BLOCK.getOptional(Cocoon.id(Storage.id(part,tier))).orElseThrow());
    }

    StoragePlan resize(int x,int z,int y,int grade) {
        var next=new StoragePlan(kind,grade,Math.clamp(x,3,11),Math.clamp(z,3,11),Math.clamp(y,3,16));
        // 改变尺寸时端口仍留在原来的面。缩短的侧壁不会将端口挤到棱上。
        for (var old:ports) {
            var p=new BlockPos(old.getX()==width-1?next.width-1:old.getX(),
                    old.getY()==height-1?next.height-1:old.getY(),
                    old.getZ()==depth-1?next.depth-1:old.getZ());
            if (next.inside(p) && next.normal(p)==normal(old)) next.ports.add(p);
        }
        if (cells.size()==inner) next.fill(true);
        else {
            for (var p:cells) if (next.inside(p) && next.edges(p)==0) next.cells.add(p);
            if (next.cells.isEmpty()) next.cells.add(next.center());
            next.rebuild();
        }
        return next;
    }

    boolean display() { return tier<2 || tier==6; }
    long capacity() { return (long)cells.size()*StorageConfig.unit(kind,tier); }
    long types() { return (long)cells.size()*StorageConfig.types(tier); }
    int count(Part part) {
        if (part==Part.SHELL) return width*depth*height-inner-ports.size();
        if (part==Part.PORT) return ports.size();
        return part==unit?cells.size():0;
    }

    private boolean inside(BlockPos p) {
        return p.getX()>=0 && p.getX()<width && p.getY()>=0 && p.getY()<height && p.getZ()>=0 && p.getZ()<depth;
    }
    private BlockPos center() { return new BlockPos(width/2,1,depth/2); }
    private int edges(BlockPos p) {
        return (p.getX()==0 || p.getX()==width-1?1:0)+(p.getY()==0 || p.getY()==height-1?1:0)
                +(p.getZ()==0 || p.getZ()==depth-1?1:0);
    }
    // 预览从南侧观察，局部深度的正方向是北。
    private Direction normal(BlockPos p) {
        if (edges(p)!=1) return null;
        if (p.getX()==0) return Direction.WEST;
        if (p.getX()==width-1) return Direction.EAST;
        if (p.getY()==0) return Direction.DOWN;
        if (p.getY()==height-1) return Direction.UP;
        return p.getZ()==0?Direction.SOUTH:Direction.NORTH;
    }

    void fill(boolean full) {
        cells.clear();
        if (full) for (int y=1;y<height-1;y++) for (int z=1;z<depth-1;z++) for (int x=1;x<width-1;x++)
            cells.add(new BlockPos(x,y,z));
        else cells.add(center());
        rebuild();
    }

    boolean editable(Slot s) {
        return s.face!=null || s.part==null || s.part==unit && cells.size()>1;
    }

    void toggle(Slot s) {
        if (!editable(s)) return;
        var selected=s.face==null?cells:ports;
        if (!selected.remove(s.local)) selected.add(s.local);
        rebuild();
    }

    private void rebuild() {
        revision++;
        slots.clear();
        for (int y=0;y<height;y++) for (int z=0;z<depth;z++) for (int x=0;x<width;x++) {
            var p=new BlockPos(x,y,z);
            var part=ports.contains(p)?Part.PORT:edges(p)>0?Part.SHELL:cells.contains(p)?unit:null;
            slots.add(new Slot(p,part,normal(p)));
        }
    }

    BlockState state(Slot slot) {
        var state=blocks.get(slot.part).defaultBlockState();
        if (slot.part==unit) return state.setValue(Storage.FACING,Direction.SOUTH);
        if (slot.part==Part.PORT) return state.setValue(Storage.NORMAL,slot.face);
        return state;
    }
}
