package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.BonecrackerBirdGeometry.*;

public final class BonecrackerBirdParts {
    private BonecrackerBirdParts(){}
    // 啄食按相位共享网格，图鉴和成群渲染不逐帧重建顶点
    private static final State[] POSES=new State[12];
    public static void draw(PoseStack stack,VertexConsumer into,float age,boolean meal,boolean flying,int sceneLight,int overlay) {
        int phase=meal?Math.min(11,Math.round(9+2*(float)Math.sin(age*1.55))):0;
        if (POSES[phase]==null) POSES[phase]=sample(phase,phase/11f);
        for (var unit:POSES[phase].parts()) {
            int id=unit.id();
            boolean wing=flying && (id>=12 && id<=18 || id>=36 && id<=42);
            if (wing) {
                int side=id<35?-1:1;
                float x=side*2.43f*SCALE/16,y=-9.60f*SCALE/16,z=-4.46f*SCALE/16;
                stack.pushPose();
                stack.translate(x,y,z);
                stack.mulPose(com.mojang.math.Axis.ZP.rotation(side*.56f*(float)Math.sin(age*.76)));
                stack.mulPose(com.mojang.math.Axis.YP.rotation(side*1.13f));
                stack.translate(-x,-y,-z);
            }
            for (var face:unit.mesh()) quad(stack.last(),into,face,sceneLight,overlay);
            if (wing) stack.popPose();
        }
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Quad f,int l,int o) {
        var n=f.normal();
        emit(p,into,f.a(),n,f.u()+.5f,f.v()+.5f,l,o);
        emit(p,into,f.b(),n,f.u()+f.w()-.5f,f.v()+.5f,l,o);
        emit(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,l,o);
        if(f.c().equals(f.d()))emit(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,l,o);
        else emit(p,into,f.d(),n,f.u()+.5f,f.v()+f.h()-.5f,l,o);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,int l,int o){
        float k=SCALE/16;
        into.addVertex(p,q.x()*k,q.y()*k,q.z()*k).setColor(255,255,255,255).setUv(u/ATLAS,v/ATLAS)
            .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
