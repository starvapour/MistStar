package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

// 沿用原版加色混合，保留前方支架的深度
final class TankLight {
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final Vec3 right,up;
    private final boolean small,gui;

    TankLight(PoseStack.Pose pose,MultiBufferSource buffers) {
        this(pose,buffers,pose.pose(),false,false);
    }

    private TankLight(PoseStack.Pose pose,MultiBufferSource buffers,Matrix4f p,boolean gui,boolean small) {
        this.pose=pose;
        this.small=small;
        this.gui=gui;
        out=buffers.getBuffer(RenderType.dragonRays());
        right=new Vec3(p.m00(),p.m10(),p.m20()).normalize();
        up=new Vec3(p.m01(),p.m11(),p.m21()).normalize().scale(gui?-1:1);
    }

    static double angle(float partial) {
        var level=Minecraft.getInstance().level;
        return ((level==null?0:level.getGameTime()%2400L)+partial)*Math.PI/60;
    }

    static void suspend(boolean gas,int tier,float partial,PoseStack.Pose pose,MultiBufferSource buffers,boolean gui) {
        var p=pose.pose();
        boolean small=gui || p.m30()*p.m30()+p.m31()*p.m31()+p.m32()*p.m32()>144;
        // 世界镜头的旋转在全局视图矩阵里，物品栏还要反转屏幕的纵轴
        var view=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(p);
        var light=new TankLight(pose,buffers,view,gui,small);
        double t=angle(partial);
        var lift=light.right.cross(light.up).scale(1.65);
        if (tier==4) {
            light.ring(lift,gas?2.5:3,gas?11:12,small?4:8,t,58);
            light.ring(lift,gas?23.5:29,gas?11:12,small?4:8,-t,58);
            return;
        }
        light.ring(lift,3.35,9,small?4:12,t,132);
        light.ring(lift,gas?26.5:28.45,gas?6.5:10.5,4,-t,92);
        for (int side=-1;side<=1;side+=2) {
            if (gas) light.flare(lift.add(0,30.38,2*side),t,180);
            for (int sign=-1;sign<=1;sign+=2) {
                light.flare(lift.add(sign*(gas?3:6),3.4,side*(gas?9:12)),t,143);
                if (!gas) light.flare(lift.add(sign*5,28.88,side*5),-t,150);
            }
            if (!gui) light.plume(gas,side,t);
        }
    }

    // 光晕中心固定在上下环带，亮度沿圆周缓慢传递
    private void ring(Vec3 lift,double y,double radius,int count,double time,int strength) {
        for (int i=0;i<count;i++) {
            double a=i*2*Math.PI/count;
            flare(lift.add(radius*Math.cos(a),y,radius*Math.sin(a)),time+a,strength);
        }
    }

    private void flare(Vec3 point,double phase,int strength) {
        int alpha=(int)(strength*(.78+.22*Math.sin(2*phase+point.y)));
        // 背包只照亮罐口，光晕不超出小图标的侧缘
        if (gui) halo(point,3.1,1.6,0x539dff,alpha,6);
        else if (small) halo(point,5.35,2.35,0x539dff,alpha,6);
        else {
            halo(point,5.35,2.35,0x246bff,alpha,8);
            halo(point,2.70,1.15,0xa1e4ff,alpha,6);
        }
    }

    // 能脉的两束薄雾贴着投影外沿向上卷动，让出正面的视窗和量管
    private void plume(boolean gas,int side,double time) {
        double width=(gas?11.2:11.9)*(1+.38*Math.abs(right.x*right.z));
        var middle=new Vec3(0,16,0).subtract(right.cross(up).scale(4));
        double phase=side*3.2+(gas?2.8:0);
        int count=small?6:22;
        Vec3 last=null;
        int before=0;
        for (int i=0;i<=count;i++) {
            double f=(double)i/count,y=30*f-15;
            double bend=1.20*Math.sin(y*.56-2*time+phase)+.56*Math.sin(y*1.48-3*time+phase);
            double peak=Math.sin(Math.PI*f)*(.69+.28*Math.sin(y*.81-time+phase));
            var point=middle.add(up.scale(y)).add(right.scale(side*(width+1.14+bend)));
            int alpha=(int)(peak*145);
            if (last!=null) {
                ribbon(last,point,3.75,0x164eff,before,alpha);
                if (!small) ribbon(last,point,.45,0x8addff,before,alpha);
            }
            last=point;
            before=alpha;
        }
        if (small) return;
        for (int i=0;i<13;i++) {
            double offset=Math.sin(i*8.4+side*11.17);
            double h=(i*7.43+side*3+31+time*31/(5*Math.PI))%31;
            double radius=.09+.12*Math.abs(offset);
            double x=width+1.7+3.1*offset+.6*Math.cos(h*.71+time);
            var p=middle.add(up.scale(h-15)).add(right.scale(side*x));
            int alpha=(int)(214*Math.sin(h*Math.PI/31)*Math.max(0,Math.sin(offset*14+time)));
            if (alpha>0) halo(p,radius,radius,0x88d8ff,alpha,4);
        }
    }

    private void ribbon(Vec3 a,Vec3 b,double width,int rgb,int start,int end) {
        edge(a,-width,0,rgb);
        vertex(a,rgb,start);
        vertex(b,rgb,end);
        edge(a,-width,0,rgb);
        vertex(b,rgb,end);
        edge(b,-width,0,rgb);
        vertex(a,rgb,start);
        edge(a,width,0,rgb);
        edge(b,width,0,rgb);
        vertex(a,rgb,start);
        edge(b,width,0,rgb);
        vertex(b,rgb,end);
    }

    void halo(Vec3 point,double horizontal,double vertical,int rgb,int alpha,int sides) {
        double x=horizontal,y=0;
        for (int i=1;i<=sides;i++) {
            double a=2*Math.PI*i/sides;
            vertex(point,rgb,alpha);
            edge(point,x,y,rgb);
            x=horizontal*Math.cos(a);
            y=vertical*Math.sin(a);
            edge(point,x,y,rgb);
        }
    }

    private void edge(Vec3 p,double x,double y,int rgb) {
        out.addVertex(pose,(float)(p.x+right.x*x+up.x*y),(float)(p.y+right.y*x+up.y*y),
                (float)(p.z+right.z*x+up.z*y)).setColor(rgb);
    }

    private void vertex(Vec3 p,int rgb,int alpha) {
        out.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor((alpha<<24)|rgb);
    }
}
