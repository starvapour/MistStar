package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.RockbedDiscStarfishGeometry.*;

public final class RockbedDiscStarfishParts {
    private RockbedDiscStarfishParts() {}

    private static final int STEPS=8;
    private static final Surface[][] FRAMES=new Surface[STEPS*2][];
    private record Surface(Face face,V normal,float u,float v,float right,float bottom,boolean triangle) {
        Surface(Face f) {
            this(f,f.normal(),(f.u()+.5f)/ATLAS,(f.v()+.5f)/ATLAS,
                    (f.u()+f.w()-.5f)/ATLAS,(f.v()+f.h()-.5f)/ATLAS,f.tri());
        }
    }

    private static Surface[] frame(int phase,int offset) {
        int slot=phase+offset;
        if (FRAMES[slot]==null) {
            var pose=sample(phase*CYCLE/(float)STEPS,offset==0?0:1);
            var surfaces=new java.util.ArrayList<Surface>();
            for (var part:pose.parts()) for (var face:part.faces()) surfaces.add(new Surface(face));
            FRAMES[slot]=surfaces.toArray(Surface[]::new);
        }
        return FRAMES[slot];
    }

    public static void draw(PoseStack stack,VertexConsumer into,float age,float tuck,int light,int overlay) {
        var p=stack.last();
        // 同一姿态内各帧拓扑相同，末帧接回首帧，法线和纹理坐标仅在首次采样时计算
        float phase=(age%CYCLE)*STEPS/CYCLE;
        int index=(int)Math.floor(phase);
        float t=phase-index;
        int offset=tuck>.5f?STEPS:0;
        var start=frame(Math.floorMod(index,STEPS),offset);
        var end=frame(Math.floorMod(index+1,STEPS),offset);
        for (int i=0;i<start.length;i++) {
            var a=start[i];
            var b=end[i];
            float nx=lerp(a.normal.x(),b.normal.x(),t);
            float ny=lerp(a.normal.y(),b.normal.y(),t);
            float nz=lerp(a.normal.z(),b.normal.z(),t);
            float inv=1f/(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            nx*=inv;
            ny*=inv;
            nz*=inv;
            emit(p,into,a.face.a(),b.face.a(),t,nx,ny,nz,a.u,a.v,light,overlay);
            emit(p,into,a.face.b(),b.face.b(),t,nx,ny,nz,a.right,a.v,light,overlay);
            emit(p,into,a.face.c(),b.face.c(),t,nx,ny,nz,a.right,a.bottom,light,overlay);
            emit(p,into,a.face.d(),b.face.d(),t,nx,ny,nz,a.triangle?a.right:a.u,a.bottom,light,overlay);
        }
    }

    private static float lerp(float a,float b,float t) { return a+(b-a)*t; }

    private static void emit(PoseStack.Pose p,VertexConsumer into,V a,V b,float t,float nx,float ny,float nz,float u,float v,int l,int o) {
        float k=BLOCK_PER_UNIT;
        into.addVertex(p,lerp(a.x(),b.x(),t)*k,lerp(a.y(),b.y(),t)*k,lerp(a.z(),b.z(),t)*k)
                .setColor(255,255,255,255).setUv(u,v).setOverlay(o).setLight(l).setNormal(p,nx,ny,nz);
    }
}
