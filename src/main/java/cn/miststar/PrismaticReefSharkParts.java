package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.PrismaticReefSharkGeometry.*;

/** Optional ordinary-lit draw helper; arguments are visual only. No collision, AI or registration. */
public final class PrismaticReefSharkParts {
    private PrismaticReefSharkParts(){}
    public static void draw(PoseStack stack,VertexConsumer into,float age,float stroke, Vec toLight,Vec toObserver,float externalShare,float lightViewPhase,int sceneLight,int overlay) {
        drawFrame(stack,into,sample(age,stroke),toLight,toObserver,externalShare,lightViewPhase,sceneLight,overlay);
    }
    public static void drawFrame(PoseStack stack,VertexConsumer into,State s,Vec toLight,Vec toObserver,
                                 float externalShare,float lightViewPhase,int sceneLight,int overlay) {
        var p=stack.last();
        for(var f:s.faces())quad(p,into,f,skinTint(f,toLight,toObserver,externalShare,lightViewPhase),sceneLight,overlay);
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Quad f,Tint tint,int l,int o) {
        Vec n=f.normal();
        float u=f.u()+Math.signum(f.w())*.01f, U=f.u()+f.w()-Math.signum(f.w())*.01f;
        float v=f.v()+.01f, V=f.v()+f.h()-.01f;
        emit(p,into,f.a(),n,u,v,tint,l,o);
        emit(p,into,f.b(),n,U,v,tint,l,o);
        emit(p,into,f.c(),n,U,V,tint,l,o);
        emit(p,into,f.d(),n,u,V,tint,l,o);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,Tint tint,int l,int o){
        float k=SCALE/16;
        into.addVertex(p,q.x()*k,q.y()*k,q.z()*k).setColor(Math.round(255*tint.red()),Math.round(255*tint.green()),Math.round(255*tint.blue()),255).setUv(u/ATLAS,v/ATLAS)
            .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
