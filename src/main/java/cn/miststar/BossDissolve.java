package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 只在原版二十刻死亡动画中绘制。沿实际人形自下而上褪色，光点走各自的三维轨迹。 */
final class BossDissolve {
    private static final ResourceLocation MASK=Cocoon.id("textures/entity/boss_dissolve.png");
    private static final int HALO=0,STAR=1,FLAME=2,FEATHER=3;
    private final PoseStack.Pose frame;
    private final Vector3f right,up;
    private final VertexConsumer out;

    static <T extends Mob> void render(T actor,EntityModel<T> model,ResourceLocation skin,float partial,
                                      PoseStack pose,MultiBufferSource buffers,double distance) {
        if (actor.isInvisible()) return;
        float t=Math.min(1,(actor.deathTime+partial)/20f);
        if (t>=1) return;
        boolean star=actor instanceof Xinglan;
        pose.pushPose();
        float scale=actor.getScale();
        pose.scale(scale,scale,scale);
        if (t<.77f) {
            var fade=new Fade(buffers.getBuffer(RenderType.entityTranslucentEmissive(skin,false)),pose.last(),t,star);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,actor.yBodyRotO,actor.yBodyRot)));
            pose.scale(-1,-1,1);
            pose.translate(0,-1.501,0);
            model.prepareMobModel(actor,0,0,partial);
            model.setupAnim(actor,0,0,actor.tickCount+partial,0,0);
            model.renderToBuffer(pose,fade,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,-1);
            pose.popPose();
        }
        var effect=new BossDissolve(pose.last(),buffers.getBuffer(RenderType.entityTranslucentEmissive(MASK,false)),actor.isAddedToLevel());
        boolean far=distance>24*24;
        if (star) effect.stars(t,far,-Mth.rotLerp(partial,actor.yBodyRotO,actor.yBodyRot)*Mth.DEG_TO_RAD);
        else effect.fire(t,far);
        pose.popPose();
    }

    // 顶点已变换到视图空间。逆变换只取模型局部高度，俯仰和旋转不会改变消散方向。
    private static final class Fade implements VertexConsumer {
        private final VertexConsumer mesh;
        private final Matrix4f inverse;
        private final float edge;
        private final boolean star;
        private float visible;

        Fade(VertexConsumer mesh,PoseStack.Pose frame,float t,boolean star) {
            this.mesh=mesh;
            inverse=new Matrix4f(frame.pose()).invert();
            edge=3.55f*t-.34f;
            this.star=star;
        }
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            float height=inverse.m01()*x+inverse.m11()*y+inverse.m21()*z+inverse.m31();
            visible=Mth.clamp(.5f+(height-edge)*1.85f,0,1);
            mesh.addVertex(x,y,z);
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {
            float glow=1-visible;
            mesh.setColor((int)(r*(1-glow*(star?.36f:.88f))),(int)(g*(1-.26f*glow)),b,(int)(a*visible));
            return this;
        }
        @Override public VertexConsumer setUv(float u,float v) {mesh.setUv(u,v);return this;}
        @Override public VertexConsumer setUv1(int u,int v) {mesh.setUv1(u,v);return this;}
        @Override public VertexConsumer setUv2(int u,int v) {mesh.setUv2(u,v);return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z) {mesh.setNormal(x,y,z);return this;}
    }

    private BossDissolve(PoseStack.Pose frame,VertexConsumer out,boolean world) {
        this.frame=frame;
        this.out=out;
        right=new Vector3f(1,0,0);
        up=new Vector3f(0,1,0);
        if (world) {
            var view=Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
            right.rotate(view);
            up.rotate(view);
        } else {
            var inverse=new org.joml.Matrix3f(frame.pose()).invert();
            right.mul(inverse).normalize();
            up.mul(inverse).normalize();
        }
    }

    private void sprite(int tile,float x,float y,float z,float w,float h,float angle,int color,float alpha) {
        if (alpha<.035f) return;
        int opacity=(int)(255*Math.min(1,alpha));
        float cos=Mth.cos(angle),sin=Mth.sin(angle);
        for (int i=0;i<4;i++) {
            boolean left=i==0 || i==3,bottom=i<2;
            float a=left?-w:w,b=bottom?-h:h;
            float dx=a*cos-b*sin,dy=b*cos+a*sin;
            out.addVertex(frame,x+dx*right.x+dy*up.x,y+dx*right.y+dy*up.y,z+dx*right.z+dy*up.z)
                    .setColor(color>>16,color>>8&255,color&255,opacity)
                    .setUv((tile+(left?.015625f:.984375f))*.25f,bottom?.984375f:.015625f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(frame,0,0,1);
        }
    }

    // 三束缠绕的长明火。一束有深蓝外焰、浅蓝焰心和卷起的羽光，沿各自的弧线向上飞。
    private void fire(float t,boolean far) {
        float edge=3.55f*t-.34f;
        float glow=Mth.sin(t*Mth.PI);
        sprite(HALO,0,Math.max(0,edge),0,1.22f,1.18f,0,0x196cff,.78f*glow);
        for (int i=0;i<54;i+=far?2:1) {
            int arm=i%3;
            float birth=(i/3)*.031f;
            float age=(t-birth)/.47f;
            if (age<=0 || age>=1) continue;
            float a=Mth.sin(Mth.PI*age);
            float angle=arm*2.0944f+birth*8+age*3.3f;
            float radius=.13f+.28f*a+age*.24f;
            float x=Mth.cos(angle)*radius,z=Mth.sin(angle)*radius;
            float y=.06f+birth*3.1f+age*(.76f+.18f*arm);
            float size=(.65f+.4f*a)*(.88f+.21f*Mth.sin(i*13+t*21));
            float tilt=.55f*Mth.cos(angle);
            sprite(HALO,x,y,z,.38f*size,.56f*size,tilt,0x1260fc,.69f*a);
            sprite(FLAME,x,y,z,.146f*size,.34f*size,tilt,0x209cff,.98f*a);
            sprite(FLAME,x,y-.028f,z,.073f*size,.20f*size,tilt,0xbafaff,a);
        }
        for (int i=0;i<(far?16:48);i++) {
            float age=(t-.49f*((i*31)%47)/47f)/.52f;
            if (age<=0 || age>=1) continue;
            float a=Mth.sin(age*Mth.PI),angle=i*2.4f+age*2.8f;
            float radius=.22f+(.44f+.1f*(i%6))*age;
            float y=.16f+(i*31%47)*.03f+age*(.8f+.18f*(i%4));
            float x=Mth.cos(angle)*radius,z=Mth.sin(angle)*radius;
            sprite(FEATHER,x,y,z,.04f,.109f,angle+.5f,0xa2eaff,a);
            sprite(HALO,x,y,z,.14f,.16f,0,0x349aff,.76f*a);
        }
    }

    // 星之眸亮起，散开的星点由蓝发、外袍和衣摆所在的不同高度出发。
    private void stars(float t,boolean far,float yaw) {
        float claspX=.17f*Mth.sin(yaw),claspZ=.17f*Mth.cos(yaw);
        float pulse=Mth.sin(Math.min(1,t*1.48f)*Mth.PI);
        sprite(HALO,claspX,.913f,claspZ,1.17f,.86f,0,0x648dff,pulse*.73f);
        sprite(STAR,claspX,.913f,claspZ,1.1f*pulse,.29f*pulse,.08f,0xe4feff,pulse);
        sprite(STAR,claspX,.913f,claspZ,.22f*pulse,.75f*pulse,.08f,0xfff4c7,pulse);
        for (int i=0;i<(far?44:144);i++) {
            float height=(i*53%149)/149f;
            float birth=.46f*height;
            float age=(t-birth)/(.54f+.085f*(i%4));
            if (age<=0 || age>=1) continue;
            float angle=i*2.39996f+age*(i%2==0?1.02f:-.76f);
            float radius=.13f+.06f*(i%3)+age*(2-age)*(.27f+(i*31%71)*.013f);
            float x=Mth.cos(angle)*radius,z=Mth.sin(angle)*radius;
            float y=.1f+height*1.68f+age*(.16f+.21f*(i%6))-.19f*age*age;
            float flicker=.73f+.27f*Mth.sin(i*7.2f+age*18);
            float a=Mth.sin(age*Mth.PI)*flicker*Math.min(1,(1-t)*6);
            float size=i%7==0?.125f:i%3==0?.064f:.032f;
            int color=i%5==0?0xffdf91:i%3==0?0x8ceaff:0x98adff;
            sprite(HALO,x,y,z,size*2.4f,size*2.4f,0,color,.9f*a);
            sprite(STAR,x,y,z,size*flicker,size*1.36f*flicker,i*.47f+t,0xfffdf5,1.6f*a);
        }
    }
}
