package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.VineAnemoneGeometry.*;

/** Optional ordinary-lit draw helper; arguments are visual only. No collision, AI or registration. */
public final class VineAnemoneParts {
    private VineAnemoneParts(){}
    public static void draw(PoseStack stack,VertexConsumer into,float age,float lift,int sceneLight,int overlay) {
        drawFrame(stack,into,sample(age,lift),sceneLight,overlay);
    }
    public static void drawFrame(PoseStack stack,VertexConsumer into,State s,int sceneLight,int overlay) {
        var p=stack.last();
        for(var f:s.mantle())quad(p,into,f,sceneLight,overlay);
        for(var f:s.appendages())quad(p,into,f,sceneLight,overlay);
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Quad f,int l,int o) {
        var n=f.normal();
        emit(p,into,f.a(),n,f.u()+.02f,f.v()+.02f,l,o);
        emit(p,into,f.b(),n,f.u()+f.w()-.02f,f.v()+.02f,l,o);
        emit(p,into,f.c(),n,f.u()+f.w()-.02f,f.v()+f.h()-.02f,l,o);
        if(f.c().equals(f.d()))emit(p,into,f.c(),n,f.u()+f.w()-.02f,f.v()+f.h()-.02f,l,o);
        else emit(p,into,f.d(),n,f.u()+.02f,f.v()+f.h()-.02f,l,o);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,int l,int o){
        float k=SCALE/16;
        into.addVertex(p,q.x()*k,q.y()*k,q.z()*k).setColor(255,255,255,255).setUv(u/ATLAS,v/ATLAS)
            .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
