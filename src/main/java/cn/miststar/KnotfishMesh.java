package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.KnotfishGeometry.*;

final class KnotfishMesh {
    static final String TEXTURE="miststar:textures/entity/knotfish.png";
    private final KnotfishGeometry shape=new KnotfishGeometry();
    private final Vector3f[] corners=new Vector3f[8];
    private final Vector3f normal=new Vector3f(),edge=new Vector3f();
    private PoseStack.Pose pose;
    private VertexConsumer out;
    private int light,overlay;

    KnotfishMesh() {
        for (int i=0;i<corners.length;i++) corners[i]=new Vector3f();
    }

    // 摆设只取活体的同一套关节，不包含岩尖
    static void render(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,float wrap,float tick,float motion) {
        new KnotfishMesh().draw(pose,out,light,overlay,wrap,tick,motion);
    }

    void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,float wrap,float tick,float motion) {
        this.pose=pose;
        this.out=out;
        this.light=light;
        this.overlay=overlay;
        shape.pose(wrap,tick,motion);
        int u=0;
        for (int i=0;i<COUNT;i++) {
            int d=length(i),h=height(i),w=width(i);
            box(i,-w*.5f,-h*.5f,0,w,h,d,0,0,0,true);
            panel(0,4,6,2,u,0,d,h);
            panel(5,1,3,7,u+d,0,-d,h);
            panel(4,0,1,5,u+d,4,-d,w);
            panel(2,6,7,3,u,8,d,w);
            if (i==0) panel(1,0,2,3,0,12,4,4);
            if (i==COUNT-1 || w>width(i+1)) panel(4,5,7,6,w==4?5:w==3?10:14,12,w,h);
            u+=d;
        }
        // 舌根在口线内往复滑动，双叉始终各自露出
        float tongue=-.6f-.8f*shape.probe;
        box(0,-.4f,.44f,tongue,.8f,.35f,1.55f,0,0,0,false);
        detail(10,10,2,1);
        for (int s=-1;s<=1;s+=2) {
            box(0,s<0?-2.5f:1.9f,-1.9f,1,.6f,3.35f,3.45f,0,0,0,false);
            detail(0,5,4,4);
            box(0,s<0?-.93f:.55f,.46f,tongue-1.25f,.38f,.31f,1.4f,-s*.51f,0,0,false);
            detail(10,10,2,1);
            // 收紧时胸鳍向后合拢
            float spread=.72f+shape.flutter;
            box(1,s<0?-1.32f-spread:1.32f,.12f,.36f,spread,.52f,2.3f,-s*.35f,.31f,s*.48f,false);
            detail(14,19,4,3);
            box(14,-.38f,s*.49f-.6f,.9f,.76f,1.2f,3.5f,0,s*shape.tail,0,false);
            detail(34,39,4,3);
        }
        box(5,-.42f,-2.55f,.17f,.84f,1.4f,3.5f,0,.31f,0,false);
        detail(24,29,4,3);
        this.pose=null;
        this.out=null;
    }

    private void box(int segment,float x,float y,float z,float w,float h,float d,
                     float sweep,float slope,float roll,boolean joint) {
        for (int k=0;k<8;k++) {
            int a=k&1,b=(k>>1)&1,c=(k>>2)&1;
            shape.vertex(corners[k],segment,x+w*a+sweep*c,y+h*b+slope*c+roll*(a-.5f),z+d*c,joint);
        }
    }

    private void detail(int u,int edgeU,int w,int h) {
        panel(0,4,6,2,u,18,w,h);
        panel(5,1,3,7,u+w,18,-w,h);
        panel(4,0,1,5,edgeU+w,18,-w,h);
        panel(2,6,7,3,edgeU,18,w,h);
        panel(1,0,2,3,edgeU,18,w,h);
        panel(4,5,7,6,edgeU,18,w,h);
    }

    private void panel(int a,int b,int c,int d,int u,int v,int w,int h) {
        corners[b].sub(corners[a],normal);
        corners[d].sub(corners[a],edge);
        normal.cross(edge).normalize();
        emit(a,u,v);
        emit(b,u+w,v);
        emit(c,u+w,v+h);
        emit(d,u,v+h);
    }

    private void emit(int index,int u,int v) {
        Vector3f p=corners[index];
        out.addVertex(pose,p.x,p.y,p.z).setColor(255,255,255,255).setUv(u/64f,v/32f)
                .setOverlay(overlay).setLight(light).setNormal(pose,normal.x,normal.y,normal.z);
    }
}
