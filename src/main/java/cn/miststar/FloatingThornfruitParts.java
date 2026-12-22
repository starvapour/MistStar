package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import static cn.miststar.FloatingThornfruitGeometry.*;

public final class FloatingThornfruitParts {
    private FloatingThornfruitParts(){}
    private static final Vec[] NORMALS=MESH.stream().map(Quad::normal).toArray(Vec[]::new);
    public static void draw(PoseStack stack,VertexConsumer into,float ageTicks,float elapsed,int light,int overlay){
        var q=pose(ageTicks);
        stack.pushPose();
        stack.translate(0,q.y()*SCALE/16,0);
        stack.mulPose(Axis.ZP.rotation(q.roll()));
        stack.mulPose(Axis.YP.rotation(q.yaw()));
        stack.mulPose(Axis.XP.rotation(q.pitch()));
        int index=0,active=-1;
        for(var f:MESH){
            if(f.spike()!=active){
                if(active>=0)stack.popPose();
                active=f.spike();
                if(active>=0){
                    var spine=SPIKES.get(active);
                    var foot=spine.foot();
                    float k=SCALE/16;
                    stack.pushPose();
                    stack.rotateAround(fold(spine,elapsed),foot.x()*k,foot.y()*k,foot.z()*k);
                }
            }
            var m=stack.last();
            var n=NORMALS[index++];
            emit(m,into,f.a(),n,f.u()+.5f,f.v()+.5f,light,overlay);
            emit(m,into,f.b(),n,f.u()+f.w()-.5f,f.v()+.5f,light,overlay);
            emit(m,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,light,overlay);
            if(f.c().equals(f.d()))emit(m,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,light,overlay);
            else emit(m,into,f.d(),n,f.u()+.5f,f.v()+f.h()-.5f,light,overlay);
        }
        if(active>=0)stack.popPose();
        stack.popPose();
    }
    private static void emit(PoseStack.Pose p,VertexConsumer v,Vec a,Vec n,float u,float t,int light,int overlay){
        float s=SCALE/16;
        v.addVertex(p,a.x()*s,a.y()*s,a.z()*s).setColor(255,255,255,255).setUv(u/ATLAS,t/ATLAS)
            .setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
