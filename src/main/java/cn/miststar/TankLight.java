package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

// 利用三角形顶点渐变把光限制在罐体内，沿用原版加色混合，保留前方支架的深度
final class TankLight {
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final Vec3 right,up;

    TankLight(PoseStack.Pose pose,MultiBufferSource buffers) {
        this.pose=pose;
        out=buffers.getBuffer(RenderType.dragonRays());
        var p=pose.pose();
        right=new Vec3(p.m00(),p.m10(),p.m20()).normalize();
        up=new Vec3(p.m01(),p.m11(),p.m21()).normalize();
    }

    static double angle(float partial) {
        var level=Minecraft.getInstance().level;
        return ((level==null?0:level.getGameTime()%2400L)+partial)*Math.PI/60;
    }

    static void suspend(boolean gas,int tier,float partial,PoseStack stack,MultiBufferSource buffers) {
        if (tier<3) return;
        double t=angle(partial);
        stack.pushPose();
        stack.scale(.0625f,.0625f,.0625f);
        var light=new TankLight(stack.last(),buffers);
        for (int i=0;i<4;i++) {
            double phase=2*t+i*Math.PI*.5;
            if (!gas) {
                var point=new Vec3(i<2?1.5:14.5,0,(i&1)==0?1.5:14.5);
                double span=tier==3?2:4;
                light.conduit(point.add(0,8-span,0),point.add(0,8+span,0),phase,0x33daff,tier);
            } else {
                double h=tier==3?3:4;
                for (int sign=-1;sign<=1;sign+=2) {
                    var c=new Vec3(8,8+sign*h,8);
                    var a=new Vec3(-2.5,0,7.25).yRot((float)(i*Math.PI/2));
                    var b=new Vec3(2.5,0,7.25).yRot((float)(i*Math.PI/2));
                    light.conduit(c.add(a),c.add(b),sign*phase,0xab81ff,tier);
                }
            }
        }
        stack.popPose();
    }

    private void conduit(Vec3 a,Vec3 b,double phase,int color,int tier) {
        var delta=b.subtract(a);
        Vec3 axis=delta.normalize();
        var n=axis.cross(right.cross(up)).normalize();
        if (n.lengthSqr()<.01) return;
        Vec3 edge=n.scale(.38);
        Vec3 center=n.scale(tier==3?.066:.09);
        for (int sign=-1;sign<=1;sign+=2) {
            var rim=edge.scale(sign);
            var strip=center.scale(sign);
            panel(a,b,strip,color,175,155);
            panel(a.add(strip),b.add(strip),rim.subtract(strip),color,145,0);
        }
        double f=.5+.39*Math.sin(phase);
        Vec3 focus=a.add(delta.scale(f));
        halo(focus,.46,.46,0xf0ffff,215,8);
        if (tier==4) halo(a.add(delta.scale(1-f)),.33,.33,color,222,8);
    }

    private void panel(Vec3 a,Vec3 b,Vec3 r,int rgb,int left,int right) {
        var c=b.add(r);
        var d=a.add(r);
        boolean reverse=b.subtract(a).cross(r).dot(this.right.cross(up))<0;
        vertex(a,rgb,left);
        vertex(reverse?c:b,rgb,reverse?right:left);
        vertex(reverse?b:c,rgb,reverse?left:right);
        vertex(a,rgb,left);
        vertex(reverse?d:c,rgb,right);
        vertex(reverse?c:d,rgb,right);
    }

    void halo(Vec3 point,double horizontal,double vertical,int rgb,int alpha,int sides) {
        Vec3 x=right.scale(horizontal);
        Vec3 y=up.scale(vertical);
        Vec3 previous=point.add(x);
        for (int i=1;i<=sides;i++) {
            double a=2*Math.PI*i/sides;
            var next=point.add(x.scale(Math.cos(a))).add(y.scale(Math.sin(a)));
            vertex(point,rgb,alpha);
            vertex(previous,rgb,0);
            vertex(next,rgb,0);
            previous=next;
        }
    }

    private void vertex(Vec3 p,int rgb,int alpha) {
        out.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor((alpha<<24)|rgb);
    }
}
