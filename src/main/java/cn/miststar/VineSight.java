package cn.miststar;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class VineSight {
    private VineSight() {}

    // 惑心藤的方体最长伸出树干 1.08 像素，焠金藤在峋铁树干本格内
    private static final double OVERHANG=1.08/16;

    // 模型的局部旋转仅绕 Y 轴，逆转射线可直接检验原方体，避免把旋转后的包围盒认成藤
    private record Part(AABB box,Vec3 pivot,float undo) {
        private Vec3 local(Vec3 p) {
            return undo==0?p:p.subtract(pivot).yRot(undo).add(pivot);
        }
        double distance(Vec3 from,Vec3 to) {
            var a=local(from);
            if (box.contains(a)) return 0;
            var hit=box.clip(a,local(to));
            return hit.isPresent()?a.distanceToSqr(hit.get()):Double.POSITIVE_INFINITY;
        }
    }

    // 直接读取随包发布的八段方块模型，首次遇到缠藤时解析一次，专服无需客户端渲染类
    private static final class Models {
        static final Part[][] HEART={null,load("heartbind_vine_band_01"),load("heartbind_vine_band_02"),
                load("heartbind_vine_band_03"),load("heartbind_vine_band_04"),load("heartbind_vine_band_05")};
        static final Part[][] WIRE={null,load("forgewire_vine_wrap_lower"),
                load("forgewire_vine_wrap_middle"),load("forgewire_vine_wrap_upper")};

        private static Vec3 pos(JsonArray a) {
            return new Vec3(a.get(0).getAsDouble()/16,a.get(1).getAsDouble()/16,a.get(2).getAsDouble()/16);
        }

        private static Part[] load(String name) {
            try (var stream=VineSight.class.getResourceAsStream("/assets/miststar/models/block/"+name+".json");
                 var in=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
                var elements=JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("elements");
                var result=new Part[elements.size()];
                for (int i=0;i<result.length;i++) {
                    var e=elements.get(i).getAsJsonObject();
                    var box=new AABB(pos(e.getAsJsonArray("from")),pos(e.getAsJsonArray("to")));
                    var r=e.getAsJsonObject("rotation");
                    result[i]=r==null?new Part(box,Vec3.ZERO,0):new Part(box,pos(r.getAsJsonArray("origin")),
                            (float)Math.toRadians(-r.get("angle").getAsDouble()));
                }
                return result;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    // 止于首个实体或方块表面，只查短线段经过的已加载格，邻格伸出的藤也必须与同一条射线相交
    static String before(Level w,Vec3 from,Vec3 limit) {
        var d=limit.subtract(from);
        int n=Mth.ceil(Math.max(Math.abs(d.y),Math.max(Math.abs(d.x),Math.abs(d.z))));
        double best=from.distanceToSqr(limit);
        String key=null;
        LevelChunk chunk=null;
        Vec3 a=from;
        for (int i=1;i<=n;i++) {
            Vec3 b=i==n?limit:from.lerp(limit,(double)i/n);
            int x0=Mth.floor(Math.min(a.x,b.x)-OVERHANG),x1=Mth.floor(Math.max(a.x,b.x)+OVERHANG);
            int z0=Mth.floor(Math.min(a.z,b.z)-OVERHANG),z1=Mth.floor(Math.max(a.z,b.z)+OVERHANG);
            int y0=Mth.floor(Math.min(a.y,b.y)),y1=Mth.floor(Math.max(a.y,b.y));
            for (int x=x0;x<=x1;x++) for (int z=z0;z<=z1;z++) {
                if (chunk==null || chunk.getPos().x!=x>>4 || chunk.getPos().z!=z>>4)
                    chunk=w.getChunkSource().getChunkNow(x>>4,z>>4);
                if (chunk==null) continue;
                for (int y=y0;y<=y1;y++) {
                    if (w.isOutsideBuildHeight(y)) continue;
                    var section=chunk.getSection(w.getSectionIndex(y));
                    if (section.hasOnlyAir()) continue;
                    var state=section.getBlockState(x&15,y&15,z&15);
                    boolean heart=state.getBlock() instanceof Heartbind && Heartbind.covered(state);
                    if (!heart && !(state.getBlock() instanceof Forgewire && Forgewire.covered(state))) continue;
                    var parts=heart?Models.HEART[state.getValue(Heartbind.BAND)]:Models.WIRE[state.getValue(Forgewire.WRAP)];
                    var start=from.subtract(x,y,z);
                    var end=limit.subtract(x,y,z);
                    for (var part:parts) {
                        double distance=part.distance(start,end);
                        if (distance<best) {
                            best=distance;
                            key=heart?Heartbind.ID:Forgewire.ID;
                        }
                    }
                }
            }
            if (key!=null && best<=from.distanceToSqr(b)) break;
            a=b;
        }
        return key;
    }
}
