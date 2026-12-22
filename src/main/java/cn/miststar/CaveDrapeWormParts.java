package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.CaveDrapeWormGeometry.*;

/** Optional client drawing. The cave and water from the illustrations do not exist in the asset. */
public final class CaveDrapeWormParts {
    private CaveDrapeWormParts(){}
    // 两种摆幅各26帧，复用顶点，避免每个个体每帧重算截面。
    private static final java.util.Map<Integer,java.util.List<Face>> FRAMES=new java.util.HashMap<>();
    private static java.util.List<Face> frame(float age,float sway) {
        int k=Math.floorMod((int)(age/4),26)+(sway==1?26:0);
        return FRAMES.computeIfAbsent(k,i->jointed(i%26*4,i>=26?1:.72f));
    }
    /** Supply an already oriented mounting frame with the held surface at local Z=0.
        The selected sway is only an art parameter, not liquid movement or behavior.
        Skin and held rim use ordinary provided light and the matte base texture. */
    public static void render(PoseStack stack,VertexConsumer out,int light,int overlay,float age,float sway){
        var p=stack.last();
        for(var q:frame(age,sway)){
            var c=q.b().p().minus(q.a().p()).cross(q.c().p().minus(q.a().p()));
            if(c.len()<1e-8)continue;
            var n=p.normal().transform(new Vector3f((float)c.x(),(float)c.y(),(float)c.z())).normalize();
            vertex(p,out,q.a(),n,light,overlay);vertex(p,out,q.b(),n,light,overlay);
            vertex(p,out,q.c(),n,light,overlay);vertex(p,out,q.d(),n,light,overlay);
        }
    }
    private static void vertex(PoseStack.Pose m,VertexConsumer o,Point p,Vector3f normal,int light,int overlay){
        float k=SCALE/16;
        o.addVertex(m.pose(),(float)p.p().x()*k,(float)p.p().y()*k,(float)p.p().z()*k)
            .setColor(255,255,255,255).setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(normal.x(),normal.y(),normal.z());
    }
}
