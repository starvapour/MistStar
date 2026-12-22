package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.CascadeBarMouthGeometry.*;

/** Optional visual helper. The caller supplies ordinary lit skin and separately depth-tested mouth-only buffers. */
public final class CascadeBarMouthParts {
    private CascadeBarMouthParts(){}
    public static void drawSkin(PoseStack stack,VertexConsumer into,State state,int sceneLight,int overlay) {
        var p=stack.last();
        for(var f:state.faces()){
            var n=f.normal();
            skin(p,into,f.a(),n,f.u()+.5f,f.v()+.5f,sceneLight,overlay);
            skin(p,into,f.b(),n,f.u()+f.w()-.5f,f.v()+.5f,sceneLight,overlay);
            skin(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,sceneLight,overlay);
            if(f.c().equals(f.d()))skin(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,sceneLight,overlay);
            else skin(p,into,f.d(),n,f.u()+.5f,f.v()+f.h()-.5f,sceneLight,overlay);
        }
    }
    public static void drawMouthStars(PoseStack stack,VertexConsumer depthTested,State state,int overlay) {
        var p=stack.last();
        final int MAX_PACKED_LIGHT=0x00F000F0;
        for(var spot:state.stars()){
            var n=spot.b().sub(spot.a()).cross(spot.c().sub(spot.a())).unit();
            // This lighting override is local to these oral quads, never the skin or the scene.
            float u=(4*spot.hue()+.5f)/16f,up=(4*spot.hue()+3.5f)/16f;
            float v=.5f/16f,vp=3.5f/16f;
            emit(p,depthTested,spot.a(),n,u,v,MAX_PACKED_LIGHT,overlay);
            emit(p,depthTested,spot.b(),n,u,vp,MAX_PACKED_LIGHT,overlay);
            emit(p,depthTested,spot.c(),n,up,vp,MAX_PACKED_LIGHT,overlay);
            emit(p,depthTested,spot.d(),n,up,v,MAX_PACKED_LIGHT,overlay);
        }
    }
    private static void skin(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,int light,int overlay){
        emit(p,into,q,n,u/ATLAS,v/ATLAS,light,overlay);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,int light,int overlay){
        float k=SCALE/16;
        into.addVertex(p,q.x()*k,q.y()*k,q.z()*k).setColor(255,255,255,255).setUv(u,v)
            .setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
