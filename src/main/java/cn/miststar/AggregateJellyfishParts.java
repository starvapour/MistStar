package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Comparator;
import static cn.miststar.AggregateJellyfishGeometry.*;

/** Optional alpha-capable QUADS with ordinary light. No collision, AI, emission or registration. */
public final class AggregateJellyfishParts {
    private AggregateJellyfishParts(){}
    public static void draw(PoseStack stack,VertexConsumer into,Vec viewTowardEye,float age,float pulse,boolean detailView,int sceneLight,int overlay) {
        var p=stack.last();
        // Caller supplies a local camera direction and an alpha-blending consumer with material-specific depth rules.
        // Stable centroid sorting is a rough client-side aid, not a promise about intersecting NeoForge surfaces.
        var dir=viewTowardEye.unit();
        var faces=detailView?detail(age):sample(age,pulse);
        faces.sort(Comparator.comparingDouble(f->f.depth(dir)));
        for(var f:faces)quad(p,into,f,sceneLight,overlay);
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Quad f,int l,int o) {
        var n=f.normal();
        emit(p,into,f.a(),n,f.u()+.5f,f.v()+.5f,l,o);
        emit(p,into,f.b(),n,f.u()+f.w()-.5f,f.v()+.5f,l,o);
        emit(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,l,o);
        emit(p,into,f.d(),n,f.u()+.5f,f.v()+f.h()-.5f,l,o);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,int l,int o){
        float k=SCALE/16;
        into.addVertex(p,q.x()*k,q.y()*k,q.z()*k).setColor(255,255,255,255).setUv(u/ATLAS,v/ATLAS)
            .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
