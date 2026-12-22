package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.FrostbloodInsectGeometry.*;

final class FrostbloodRenderer extends EntityRenderer<Frostblood> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private static final State BASE=sample(0,0);
    private static final float[][] GROUP={{0,-.138f,1},{-.173f,-.046f,.83f},{.18f,-.022f,.91f},{-.09f,.166f,.8f},{.116f,.18f,.72f}};
    FrostbloodRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(Frostblood e) { return SKIN; }

    @Override public void render(Frostblood mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float t=mob.tickCount+partial;
        float move=Math.min(1,mob.walkAnimation.speed(partial)*4);
        boolean feeding=mob.feeding();
        double distance=mob.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        boolean far=distance>256 && mob.isAddedToLevel();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        for (int i=0;i<(far?3:GROUP.length);i++) {
            float phase=t*.11f+i*2.41f;
            float[] unit=GROUP[i];
            float k=SCALE*unit[2]/16;
            float scatter=feeding?.91f:1.07f;
            float a=feeding?(float)Math.atan2(unit[0],unit[1])+.1f*Mth.sin(phase*3):.36f*Mth.sin(phase)+.48f*(i%3-1);
            pose.pushPose();
            pose.translate(unit[0]*scatter+.013f*Mth.cos(phase),.002,unit[1]*scatter+.023f*Mth.sin(phase));
            pose.mulPose(Axis.YP.rotation(a));
            pose.scale(k,k,k);
            if (feeding) pose.mulPose(Axis.XP.rotation(-.11f+.07f*Mth.sin(phase*3)));
            var m=pose.last();
            box(m,out,0,1,0,5,3.15f,11,0,250,light,overlay);
            box(m,out,0,1.5f,6,3.6f,2.3f,2.6f,0,219,light,overlay);
            box(m,out,0,2.3f,-3.4f,5.45f,2.55f,5.6f,1,272,light,overlay);
            box(m,out,0,1.5f,-7.35f,3.45f,2.65f,3.45f,4,254,light,overlay);
            if (!far) {
                for (int band=0;band<4;band++) {
                    float w=5.45f-.45f*band;
                    box(m,out,0,1.76f,-.06f+band*1.81f,w,2.92f-.22f*band,1.61f,0,band%2==0?252:217,light,overlay);
                }
                box(m,out,0,4.56f,-3.48f,3.2f,.63f,4,1,293,light,overlay);
            }
            for (int side=0;side<2;side++) {
                int s=side*2-1;
                if (!far) {
                    box(m,out,1.7f*s,2.86f,-7.86f,.73f,.89f,1.42f,5,286,light,overlay);
                    var feeler=BASE.feelers().get(side);
                    float tip=feeler.tip().x()+Mth.sin(phase*2+s)*.65f;
                    segment(pose,out,feeler.base().x(),2.8f,-8,tip,2.3f+.54f*Mth.sin(phase+s),-10.9f,.44f,6,261,light,overlay);
                }
                for (int pair=0;pair<3;pair++) {
                    var leg=BASE.legs().get(side*3+pair);
                    float stride=t*.63f+phase+pair*Mth.PI+side*Mth.PI;
                    float f=move+(feeding?.46f:.08f);
                    float shift=Mth.cos(stride)*f*1.14f;
                    float rise=Math.max(0,Mth.sin(stride))*f*.73f;
                    float x=leg.tip().x()*1.11f,z=leg.tip().z()+shift;
                    if (far) {
                        segment(pose,out,1.8f*s,2.3f,leg.base().z(),x,rise,z,.74f,7,244,light,overlay);
                    } else {
                        segment(pose,out,leg.base().x(),2.3f,leg.base().z(),3.44f*s,2.2f+rise,leg.knee().z()+shift*.56f,.78f,7,256,light,overlay);
                        segment(pose,out,3.44f*s,2.2f+rise,leg.knee().z()+shift*.56f,x,rise+.27f,z,.65f,8,245,light,overlay);
                        box(m,out,x,rise,z-.31f,.58f,.4f,1.1f,9,218,light,overlay);
                    }
                }
            }
            pose.popPose();
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
    private static void segment(PoseStack pose,VertexConsumer out,float x,float y,float z,float X,float Y,float Z,
                                float w,int tile,int color,int light,int overlay) {
        float dx=X-x,dy=Y-y,dz=Z-z;
        float h=Mth.sqrt(dx*dx+dz*dz);
        pose.pushPose();
        pose.translate(x,y,z);
        pose.mulPose(Axis.YP.rotation((float)Math.atan2(dx,dz)));
        pose.mulPose(Axis.XP.rotation((float)Math.atan2(h,dy)));
        box(pose.last(),out,0,-w*.22f,0,w,Mth.sqrt(h*h+dy*dy)+w*.44f,w,tile,color,light,overlay);
        pose.popPose();
    }
    private static void box(PoseStack.Pose m,VertexConsumer out,float x,float y,float z,float w,float h,float d,
                            int tile,int tint,int light,int overlay) {
        for (int side=0;side<6;side++) {
            int axis=side/2,sign=side%2==0?1:-1;
            int color=tint*(axis==1?sign>0?255:157:axis==0?216:238)/255;
            int mat=tile;
            for(int k=0;k<4;k++) {
                int a=k==0||k==3?-1:1,b=k<2?-1:1;
                int dx=axis==0?sign:axis==1?b:a*sign;
                int dy=axis==1?sign:axis==0?a*sign:b;
                int dz=axis==2?sign:axis==0?b:a*sign;
                float u=3+mat%7*17+(a>0?13.5f:.5f);
                float v=3+mat/7*19+(b>0?.5f:15.5f);
                out.addVertex(m.pose(),x+dx*w*.5f,y+(dy+1)*h*.5f,z+dz*d*.5f)
                        .setColor(Math.min(255,color*3/5),Math.min(255,color*9/10),Math.min(255,color*5/4),255).setUv(u/128,v/128)
                        .setOverlay(overlay).setLight(light).setNormal(m,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0);
            }
        }
    }
}
