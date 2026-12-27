package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

// 同一束缚腔内的五种稳定聚集形，长度以方块纹素计
final class AggregationField {
    private static final double TAU=2*Math.PI;
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final Vec3 EAST=new Vec3(1,0,0);
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("block/white_concrete");

    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int overlay,steps;
    private final float u,v;
    private final double time;
    private final boolean small;

    static void render(String id,int amount,int tier,float partial,PoseStack stack,MultiBufferSource buffers,
                       int overlay,boolean gui) {
        if (amount<=0 || tier<0) return;
        double time=TankLight.angle(partial);
        var m=stack.last().pose();
        boolean small=gui || m.m30()*m.m30()+m.m31()*m.m31()+m.m32()*m.m32()>144;
        float fraction=(float)amount/HyperParticles.capacity(tier);
        float scale=(float)(gui?.68+.32*Math.cbrt(fraction):.34+.66*Math.cbrt(fraction))/16;
        stack.pushPose();
        stack.translate(.5,.5,.5);
        stack.scale(scale,scale,scale);
        var field=new AggregationField(stack.last(),buffers,overlay,small,time);
        int color=HyperParticles.color(id);
        switch (id) {
            case "hyperkineton" -> field.accelerator(color);
            case "negaton" -> field.redshift(color);
            case "cohesionon" -> field.lattice(color);
            case "baseffecton" -> field.throat(color);
            case "polaron" -> field.link(color);
        }
        field.light(new TankLight(stack.last(),buffers),id,color);
        stack.popPose();
        // 底部一周标示相对储量，中心区域按体积改变
        stack.pushPose();
        stack.translate(.5,.5,.5);
        stack.scale(.0625f,.0625f,.0625f);
        var indicator=new AggregationField(stack.last(),buffers,overlay,small,time);
        indicator.arc(3.15,-3.95,0,0,-Math.PI/2,TAU*Math.max(.025,fraction),.23,color,235);
        stack.popPose();
    }

    private AggregationField(PoseStack.Pose pose,MultiBufferSource buffers,int overlay,boolean small,double time) {
        this.pose=pose;
        this.out=buffers.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
        this.overlay=overlay;
        var white=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        u=white.getU(.5f);
        v=white.getV(.5f);
        this.small=small;
        steps=small?12:36;
        this.time=time;
    }

    private void light(TankLight glow,String id,int color) {
        double pulse=.5+.5*Math.sin(time*4);
        double radius=small?4.35:3.75+.35*pulse;
        glow.halo(Vec3.ZERO,radius,radius,color,small?178:94,small?8:18);
        if (id.equals("polaron")) {
            for (int i=-1;i<=1;i+=2)
                flare(glow,pole().scale(i),color,1.8);
        } else if (id.equals("negaton")) {
            glow.halo(Vec3.ZERO,4.8,.3,0xff2830,156,12);
            for (int i=0;i<3;i++)
                flare(glow,point(2.16,-.5,time*2+i*TAU/3+4.25,.42,-.32),0xff3948,1.2);
        } else if (id.equals("baseffecton")) {
            for (int i=-1;i<=1;i+=2)
                glow.halo(UP.scale(i*3.08),3.5,.46,color,200,12);
            flare(glow,Vec3.ZERO,color,1.72);
        } else {
            flare(glow,Vec3.ZERO,color,2.25+.27*pulse);
            if (!small && id.equals("hyperkineton"))
                for (int i=-1;i<=1;i+=2) flare(glow,point(4.35,0,time*3*i,i*.87,0),color,1);
        }
    }

    private void flare(TankLight glow,Vec3 point,int color,double span) {
        glow.halo(point,span,span,color,157,12);
        glow.halo(point,span*.47,span*.47,0xeaffff,254,8);
        if (!small) {
            glow.halo(point,span*1.68,.13,color,190,8);
            glow.halo(point,.09,span*.86,0xe2ffff,133,8);
        }
    }

    // 超动子在两条倾斜加速轨道上追逐，尾迹逐段变细
    private void accelerator(int cyan) {
        gem(Vec3.ZERO,1.6,2.25,time*2,0x48ffdf,210);
        for (int i=0;i<4;i++) {
            var point=point(1.85,0,time*2+i*Math.PI/2,0,0);
            beam(UP.scale(2.76),point,.09,0x9effff,198);
            beam(UP.scale(-2.76),point,.09,0x9effff,198);
        }
        for (int i=-1;i<=1;i+=2) {
            double head=time*3*i, pitch=i*.87;
            arc(4.35,0,pitch,0,head,TAU,.14,cyan,128);
            for (int k=0;k<(small?2:6);k++) {
                double sweep=small?1.1:.44;
                arc(4.36,0,pitch,0,head-i*(k+1)*sweep,i*sweep,.45-k*.062,
                        k==0?0xe6ffff:cyan,245-k*32);
            }
            gem(point(4.35,0,head,pitch,0),.57,.72,time,0xdcffff,255);
        }
    }

    // 负向子的暗核和两侧向内卷落的红移弧
    private void redshift(int red) {
        gem(Vec3.ZERO,2.16,2.6,-time,0x200722,255);
        for (int i=0;i<3;i++) {
            double start=time*2+i*TAU/3;
            Vec3 last=point(4.92,.58,start,.42,-.32);
            for (int k=1;k<=steps;k++) {
                double f=(double)k/steps;
                Vec3 next=point(4.92-2.87*f,.58-1.08*f,start+f*4.25,.42,-.32);
                beam(last,next,.09+.48*f,f<.78?red:0xff935f,95+(int)(155*f));
                last=next;
            }
        }
        arc(2.6,0,1.25,.44,0,TAU,.28,0xff4b68,249);
        arc(2.7,0,1.25,.44,time,.8,.36,0xffefe4,255);
    }

    // 聚位子的深蓝节点锁在同一个八面体上
    private void lattice(int blue) {
        var pole=UP.scale(4.25).zRot(.37f).yRot((float)time);
        for (int i=0;i<4;i++) {
            Vec3 a=point(4.25,0,i*TAU/4,0,.37).yRot((float)time);
            Vec3 b=point(4.25,0,(i+1)*TAU/4,0,.37).yRot((float)time);
            beam(a,b,.18,0x93dcff,240);
            for (int sign=-1;sign<=1;sign+=2) {
                Vec3 end=pole.scale(sign);
                beam(a,end,.23,blue,255);
                face(a,b,end,end,blue,48+12*i);
            }
            gem(a,.48,.66,time,0xccfaff,255);
        }
        gem(pole,.48,.7,time,0xccfaff,255);
        gem(pole.scale(-1),.48,.7,time,0xccfaff,255);
        gem(Vec3.ZERO,1.44,1.86,-time,0x92ebff,255);
    }

    // 基效子的两端开口由扭曲的经线相连
    private void throat(int violet) {
        int n=small?4:9;
        for (int i=-1;i<=1;i+=2) {
            arc(3.48,i*3.08,0,0,0,TAU,.22,violet,234);
            arc(3.47,i*3.08,0,0,i*time*2,1.87,.36,0xffdeff,245);
        }
        for (int i=0;i<n;i++) {
            double angle=i*TAU/n+time;
            var last=point(3.48,-3.08,angle-1.45,0,0);
            int count=small?5:12;
            for (int k=1;k<=count;k++) {
                double y=2.0*k/count-1;
                var next=point(1.05+2.43*y*y,3.08*y,angle+1.45*y,0,0);
                beam(last,next,.16,Math.abs(y)<.32?0xecaaff:0x9b54ff,195);
                last=next;
            }
        }
        gem(Vec3.ZERO,.85,1.02,time,0xffebff,255);
    }

    // 极荷子的对极节点间有成束的双向脉冲
    private Vec3 pole() {
        return EAST.scale(3.04).zRot(.53f).yRot((float)(.42*Math.sin(time)));
    }

    private void link(int gold) {
        var axis=pole();
        for (int i=-1;i<=1;i+=2)
            gem(axis.scale(i),1.09,1.43,time*i,0xfff4ac,255);
        for (int i=0;i<(small?3:6);i++) {
            double a=time+i*TAU/(small?3:6);
            var mid=point(4,0,a,0,0).zRot(1.57f+.53f).yRot((float)(.42*Math.sin(time)));
            var left=axis.scale(-.7).add(mid.scale(.68));
            var right=axis.scale(.7).add(mid.scale(.68));
            beam(axis,right,.18,gold,228);
            beam(right,mid,.14,gold,198);
            beam(mid,left,.14,gold,198);
            beam(left,axis.scale(-1),.18,gold,228);
            double f=(time*2/TAU+i*.25)%1;
            var spark=f<.25?axis.lerp(right,4*f):f<.5?right.lerp(mid,4*f-1)
                    :f<.75?mid.lerp(left,4*f-2):left.lerp(axis.scale(-1),4*f-3);
            gem(spark,.34,.43,time,0xfffad0,255);
        }
    }

    private static Vec3 point(double r,double y,double angle,double pitch,double roll) {
        return new Vec3(r*Math.cos(angle),y,r*Math.sin(angle)).xRot((float)pitch).zRot((float)roll);
    }
    private void arc(double r,double y,double pitch,double roll,double start,double sweep,double width,int color,int alpha) {
        int count=Math.max(1,(int)Math.ceil(steps*Math.abs(sweep)/TAU));
        Vec3 last=point(r,y,start,pitch,roll);
        for (int k=1;k<=count;k++) {
            Vec3 next=point(r,y,start+sweep*k/count,pitch,roll);
            beam(last,next,width,color,alpha);
            last=next;
        }
    }
    private void gem(Vec3 c,double r,double h,double angle,int color,int alpha) {
        Vec3 high=c.add(0,h,0),low=c.add(0,-h,0);
        Vec3 last=c.add(point(r,0,angle,0,0));
        for (int i=1;i<=4;i++) {
            var next=c.add(point(r,0,angle+i*Math.PI/2,0,0));
            face(last,high,next,last,i%2==0?color:shade(color),alpha);
            face(next,low,last,next,i%2==1?shade(color):color,alpha);
            last=next;
        }
    }
    private static int shade(int c) { return ((c&0xfefefe)>>1)+((c&0xfcfcfc)>>2); }

    private void beam(Vec3 p,Vec3 q,double width,int color,int alpha) {
        var delta=q.subtract(p).normalize();
        var a=delta.cross(Math.abs(delta.y)<.9?UP:EAST).normalize().scale(width*(small?.86:.5));
        var b=delta.cross(a);
        face(p.add(a),q.add(a),q.subtract(a),p.subtract(a),color,alpha);
        face(p.add(b),q.add(b),q.subtract(b),p.subtract(b),color,alpha);
    }
    private void face(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int rgb,int alpha) {
        int color=(alpha<<24)|rgb;
        vertex(a,color);
        vertex(b,color);
        vertex(c,color);
        vertex(d,color);
    }
    private void vertex(Vec3 vtx,int color) {
        out.addVertex(pose,(float)vtx.x,(float)vtx.y,(float)vtx.z).setColor(color)
                .setUv(u,v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose,0,1,0);
    }
}
