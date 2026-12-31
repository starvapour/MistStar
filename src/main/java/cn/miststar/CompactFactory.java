package cn.miststar;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// 机头为局部原点，七档共用一套外表面与取光位置
final class CompactFactory {
    private final String[] textures=new String[7];
    private final AABB[] bounds=new AABB[4];
    private final Cell[] cells;
    private final boolean hasWheel,wind;

    static Map<String,float[][]> load() {
        try (var file=Minecraft.getInstance().getResourceManager().openAsReader(Cocoon.id("compact_lines.json"))) {
            return new Gson().fromJson(file,new TypeToken<Map<String,float[][]>>(){});
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private record Cell(BlockPos offset,Face[] faces) {}

    private record Face(Direction side,float x,float y,float z,float X,float Y,float Z,
                        float u0,float v0,float u1,float v1,boolean rotor,boolean blade) {
        Face(String id,float[] p) {
            // 轴座与转轮共用净空标记。按简模的叶片厚度分出可拆部分，保留贯通的轴头。
            this(Direction.from3DDataValue((int)p[0]),p[1],p[2],p[3],p[4],p[5],p[6],p[7],p[8],p[9],p[10],p[11]!=0,
                    p[11]!=0 && (id.equals("line_wind")?p[3]>=45/32f && p[6]<=51/32f:p[1]>=38/32f && p[4]<=60/32f));
        }

        BlockPos sample() {
            return BlockPos.containing((x+X)*.5-side.getStepX()*.001,(y+Y)*.5-side.getStepY()*.001,
                    (z+Z)*.5-side.getStepZ()*.001);
        }

        boolean hidden(Vec3 eye) {
            return switch (side) {
                case WEST -> eye.x>x+.001;
                case EAST -> eye.x<x-.001;
                case DOWN -> eye.y>y+.001;
                case UP -> eye.y<y-.001;
                case NORTH -> eye.z>z+.001;
                case SOUTH -> eye.z<z-.001;
            };
        }
    }

    CompactFactory(String id,float[][] faces) {
        wind=id.equals("line_wind");
        hasWheel=wind || id.equals("line_hydro");
        for (int i=0;i<textures.length;i++) textures[i]=id+"_"+i;
        var groups=new LinkedHashMap<BlockPos,List<Face>>();
        var box=new AABB(0,0,0,1,1,1);
        for (var data:faces) {
            var f=new Face(id,data);
            groups.computeIfAbsent(f.sample(),pos->new ArrayList<>()).add(f);
            box=box.minmax(new AABB(f.x,f.y,f.z,f.X,f.Y,f.Z));
        }
        cells=groups.entrySet().stream().map(e->new Cell(e.getKey(),e.getValue().toArray(Face[]::new))).toArray(Cell[]::new);
        // 按成型外缘切换整机，靠近镜阵远端时机头也维持正常精度
        for (var face:Direction.Plane.HORIZONTAL) {
            var right=face.getCounterClockWise();
            bounds[face.get2DDataValue()]=new AABB(
                    .5+(box.minX-.5)*right.getStepX()+(box.minZ-.5)*face.getStepX(),box.minY,
                    .5+(box.minX-.5)*right.getStepZ()+(box.minZ-.5)*face.getStepZ(),
                    .5+(box.maxX-.5)*right.getStepX()+(box.maxZ-.5)*face.getStepX(),box.maxY,
                    .5+(box.maxX-.5)*right.getStepZ()+(box.maxZ-.5)*face.getStepZ());
        }
    }

    int range(BlockPos pos,Direction face) {
        return MachineDetail.range(bounds[face.get2DDataValue()].move(pos));
    }

    void draw(PoseStack.Pose frame,VertexConsumer out,Vec3 eye,Factories.Anchor anchor,Direction front,
              int tier,int light,int overlay,boolean clear,int installed) {
        var sprite=CompactModels.sprite(textures[tier]);
        var wheel=hasWheel && clear && installed>=2 && installed<=5 && installed!=tier
                ?CompactModels.sprite(textures[installed]):sprite;
        // 叶片本身在各档简化表面使用了同一块浅色底材，沿用精细机组的涂层色。
        int finish=wind?switch (installed) {
            case 3 -> 0xffffdda5;
            case 4 -> 0xffbadff6;
            case 5 -> 0xffbca6ef;
            default -> -1;
        }:hasWheel?switch (installed) {
            case 4 -> 0xffa7de60;
            case 5 -> 0xff4af497;
            default -> -1;
        }:-1;
        if (eye!=null) {
            // 整机只有平移和水平旋转，转置旋转矩阵可将观察点还原到局部坐标
            var m=frame.pose();
            double x=eye.x-m.m30(),y=eye.y-m.m31(),z=eye.z-m.m32();
            eye=new Vec3(m.m00()*x+m.m01()*y+m.m02()*z,m.m10()*x+m.m11()*y+m.m12()*z,
                    m.m20()*x+m.m21()*y+m.m22()*z);
        }
        var pos=new BlockPos.MutableBlockPos();
        var right=front.getCounterClockWise();
        for (var cell:cells) {
            int lit=-1;
            for (var f:cell.faces) {
                if (!clear && f.rotor || installed==0 && f.blade || eye!=null && f.hidden(eye)) continue;
                // 仅提交到画面的格子才取光，跨区块时不加载远端
                if (lit<0) {
                    lit=light;
                    if (anchor!=null) {
                        var offset=cell.offset;
                        pos.set(anchor.getBlockPos()).move(right,offset.getX()).move(front,offset.getZ())
                                .move(Direction.UP,offset.getY());
                        var state=Factories.loaded(anchor.getLevel(),pos);
                        if (state!=null) lit=LevelRenderer.getLightColor(anchor.getLevel(),state,pos);
                    }
                }
                CompactDraw.face(frame,out,f.blade?wheel:sprite,f.side,f.x,f.y,f.z,f.X,f.Y,f.Z,f.u0,f.v0,f.u1,f.v1,lit,overlay,f.blade?finish:-1);
            }
        }
        if (!hasWheel && installed>=0 && (eye==null || eye.z>1))
            CompactFittings.scale(frame,out,24,27,installed,light,overlay);
    }
}
