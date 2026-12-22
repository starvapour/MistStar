package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import static cn.miststar.WindTubeKnotGeometry.*;

/** Optional client drawing only. Supply a normal, scene-lit QUADS consumer for TEXTURE. */
public final class WindTubeKnotParts {
    private WindTubeKnotParts(){}
    public static void draw(PoseStack stack,VertexConsumer into,float age,float sway,int light,int overlay){
        drawMesh(stack,into,MESH,age,sway,light,overlay);
        for(var f:cuffs(age,sway))quad(stack.last(),into,f,light,overlay);
    }
    static void drawMesh(PoseStack stack,VertexConsumer into,java.util.List<Quad> mesh,float age,float sway,int light,int overlay){
        float scale=SCALE/16;
        for(var g:DUCTS){
            var a=pose(g.index(),age,sway);var p=a.pivot();
            stack.pushPose();
            stack.translate(p.x()*scale,p.y()*scale,p.z()*scale);
            stack.mulPose(Axis.ZP.rotation(a.roll()));
            stack.mulPose(Axis.YP.rotation(a.yaw()));
            stack.mulPose(Axis.XP.rotation(a.pitch()));
            stack.translate(-p.x()*scale,-p.y()*scale,-p.z()*scale);
            for(var f:mesh)if(f.duct()==g.index()){
                quad(stack.last(),into,f,light,overlay);
            }
            stack.popPose();
        }
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Quad f,int light,int overlay){
        Vec n=f.normal();
        write(p,into,f.a(),n,f.u()+.5f,f.v()+.5f,light,overlay);
        write(p,into,f.b(),n,f.u()+f.w()-.5f,f.v()+.5f,light,overlay);
        write(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,light,overlay);
        write(p,into,f.d(),n,f.u()+.5f,f.v()+f.h()-.5f,light,overlay);
    }
    private static void write(PoseStack.Pose p,VertexConsumer in,Vec v,Vec n,float u,float t,int light,int overlay){
        float k=SCALE/16;
        in.addVertex(p,v.x()*k,v.y()*k,v.z()*k).setColor(255,255,255,255).setUv(u/ATLAS,t/ATLAS)
          .setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
