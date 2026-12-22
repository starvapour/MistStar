package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.SnowdiscQuadrupedGeometry.*;

final class WhiplashRenderer extends EntityRenderer<Whiplash> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    // 只取一次交付模型的中性鞭肢曲线，逐帧按关节摆动。
    private static final java.util.List<Whip> WHIPS=SnowdiscQuadrupedGeometry.atSeconds(-1).whips();
    WhiplashRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius=.43f; }
    @Override public ResourceLocation getTextureLocation(Whiplash mob) { return SKIN; }

    @Override public void render(Whiplash mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float t=mob.tickCount+partial, stage=mob.elapsed()+partial;
        boolean climb=mob.mode()==Whiplash.CLIMB,slide=mob.mode()==Whiplash.SLIDE,leap=mob.mode()==Whiplash.LEAP;
        float swing=mob.mode()==Whiplash.SWEEP?Mth.sin(Mth.clamp(stage/10,0,1)*Mth.PI):0;
        float curl=climb?Mth.clamp(stage/6,0,1):0;
        float walk=mob.walkAnimation.position(partial)*.76f;
        float speed=Math.min(1,mob.walkAnimation.speed(partial)*2);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.scale(.0625f,.0625f,.0625f);
        pose.translate(0,11.3f+Mth.sin(t*.13f)*.17f-(slide?2:0)-2.4f*curl,0);
        pose.mulPose(Axis.XP.rotationDegrees(-90*curl+(leap? -13:0)));
        pose.mulPose(Axis.ZP.rotationDegrees(180*curl));
        pose.translate(0,-11.3f,0);
        var m=pose.last();
        box(m,out,0,9,-.5f,7.5f,5.9f,14,FUR,255,light,overlay);
        box(m,out,0,8.2f,-.1f,6.25f,2,11.8f,CHEST,233,light,overlay);
        box(m,out,0,9.5f,4.7f,8.1f,5.8f,4.8f,SNOW,224,light,overlay);
        box(m,out,0,11.5f,6.3f,6.25f,4.9f,4.3f,CHEST,248,light,overlay);
        box(m,out,0,12.7f,9.2f,5.6f,4.4f,4.5f,FUR,252,light,overlay);
        box(m,out,0,13.1f,12.1f,3.6f,2.3f,3.7f,SNOW,255,light,overlay);
        box(m,out,0,14,13.88f,2.6f,1.04f,.78f,NOSE,245,light,overlay);
        box(m,out,0,12.4f-.65f*swing,12.1f,3.2f,.82f,3.25f,CHEST,210,light,overlay);
        for (int side:new int[]{-1,1}) {
            float x=side*1.96f;
            // Pale cheek tufts and the dark band below the eye continue onto the flank.
            box(m,out,side*2.68f,13.1f,9.63f,.65f,1.84f,3.4f,CHEST,255,light,overlay);
            box(m,out,side*2.72f,14.62f,10.11f,.53f,1.46f,2.21f,NOSE,232,light,overlay);
            box(m,out,side*3.02f,14.8f,10.43f,.19f,.94f,1.24f,EYE,255,light,overlay);
            box(m,out,side*3.12f,14.85f,10.67f,.16f,.82f,.52f,PUPIL,215,light,overlay);
            box(m,out,side*2.32f,16.04f,10.18f,1.5f,.61f,3.14f,SHADOW,239,light,overlay);
            box(m,out,side*2.7f,12.69f,8.5f,1.28f,1.5f,1.16f,SNOW,225,light,overlay);
            box(m,out,side*3.93f,11.53f,5.03f,.82f,2.72f,2.46f,CHEST,255,light,overlay);
            box(m,out,side*4,10.64f,3.63f,.49f,1.61f,1.24f,SHADOW,224,light,overlay);
            for (int stripe=0;stripe<3;stripe++) {
                box(m,out,side*3.79f,11.6f+stripe*.37f,2-stripe*2.1f,.18f,2.8f-stripe*.37f,
                    1.08f,SHADOW,216+stripe*9,light,overlay);
            }
            box(m,out,side*3.74f,9.12f,-1,.23f,.78f,6.5f,CHEST,255,light,overlay);
            box(m,out,x,16.69f,8.25f,1.83f,1.9f,1.36f,SHADOW,234,light,overlay);
            box(m,out,x,18.53f,8.18f,1.04f,.93f,1.19f,EAR,233,light,overlay);
            box(m,out,x,17.06f,8.94f,.81f,1.31f,.22f,EAR,253,light,overlay);
            box(m,out,x,14.48f,11.51f,1.74f,1.5f,.38f,NOSE,220,light,overlay);
            box(m,out,x,14.71f,11.73f,1.44f,1.06f,.17f,EYE,255,light,overlay);
            box(m,out,x-side*.1f,14.75f,11.84f,.57f,.96f,.15f,PUPIL,190,light,overlay);
            box(m,out,x,13.2f,-7.18f,1.93f,1.85f,1.36f,DISC,240,light,overlay);
            box(m,out,x,13.61f,-7.88f,1.7f,1.24f,.18f,EYE,255,light,overlay);
            box(m,out,x,13.66f,-8,.7f,1.05f,.1f,PUPIL,193,light,overlay);
            for (int end:new int[]{-1,1}) {
                float stride=side*end*Mth.sin(walk)*.55f*speed;
                pose.pushPose();
                pose.translate(side*2.66,10,end*4.79);
                pose.mulPose(Axis.XP.rotation(climb?end*curl*1.33f:leap?-.72f*end:slide?.54f*end:stride));
                var leg=pose.last();
                box(leg,out,0,-4.85f,0,2.88f,6.1f,3.3f,FUR,230,light,overlay);
                box(leg,out,side*1.32f,-3.4f,-.1f,.5f,1.92f,2.42f,SNOW,216,light,overlay);
                box(leg,out,0,-8.85f,-.31f,2.24f,4.32f,2.32f,SHADOW,248,light,overlay);
                box(leg,out,0,-10,.52f,4.43f,1.75f,5.07f,FEET,237,light,overlay);
                for (int pad=-1;pad<=1;pad++) box(leg,out,pad*1.4f,-10,3.02f,1.2f,1.01f,.78f,SHADOW,211,light,overlay);
                box(leg,out,0,-9.2f,2.32f,3.65f,1.04f,1.48f,SNOW,226,light,overlay);
                pose.popPose();
            }
        }
        pose.pushPose();
        pose.translate(0,0,-1);
        pose.mulPose(Axis.YP.rotation(swing*3.3f));
        var disc=pose.last();
        for (int row=-2;row<=2;row++) {
            float width=9.4f-Math.abs(row)*Math.abs(row)*1.1f;
            box(disc,out,0,14.48f,row*1.81f,width,1.34f,1.81f,LIP,247,light,overlay);
            box(disc,out,0,15.82f,row*1.58f,width-.6f,.75f,1.59f,DISC,254,light,overlay);
        }
        for (int lane=-1;lane<=1;lane++) {
            box(disc,out,0,16.57f,1.62f*lane,5.45f-Math.abs(lane)*1.7f,.46f,1.62f,DISC,211,light,overlay);
        }
        for (int i=0;i<6;i++) {
            var arm=WHIPS.get(i);
            var root=arm.stations().getFirst();
            float x=(float)root.x(),y=(float)root.y(),z=(float)root.z()+1;
            float a=Mth.TWO_PI*(i<3?i-2.5f:2.5f-i%3)/6;
            // 8 ticks locked, 4 to advance. Offset each pair to keep four tips planted.
            float cycle=(Math.max(0,stage-6)+i*2)%12;
            float advance=Math.max(0,(cycle-8)/4);
            float lift=climb?Mth.sin(advance*Mth.PI):0;
            for (int k=1;k<=8;k++) {
                if (mob.injured() && (i==1 || i==4) && k>2) break;
                float f=k/8f,phase=t*.14f+i*1.6f-f*1.9f;
                var point=arm.stations().get(k);
                float nx=(float)point.x()*(1+.24f*f)+f*.78f*Mth.sin(phase);
                float ny=(float)point.y()-2*f+f*Mth.sin(phase+.72f);
                float nz=(float)point.z()+1+f*Mth.cos(phase)*1.4f;
                float extension=Math.max(swing,slide?.22f:0);
                nx=Mth.lerp(extension,nx,(float)root.x()+Mth.sin(a+.4f*f)*f*23);
                ny=Mth.lerp(extension,ny,15.6f-6*f+2*Mth.sin(a)*f);
                nz=Mth.lerp(extension,nz,(float)root.z()+1+Mth.cos(a+.4f*f)*f*23);
                if (climb) {
                    float zone=(i%3-1)*4+5.44f-1.36f*cycle+16.32f*advance;
                    nx=Mth.lerp(curl,nx,(float)root.x()+(i<3?-1:1)*f*(4.5f+2.8f*Mth.sin(f*Mth.PI)));
                    ny=Mth.lerp(curl,ny,15.58f+f*(3.6f-4*lift)+1.6f*Mth.sin(f*Mth.PI));
                    nz=Mth.lerp(curl,nz,(float)root.z()+1+zone*f);
                }
                segment(pose,out,x,y,z,nx,ny,nz,1.26f-.51f*f,k>arm.terminalMaterialStart()?IVORY:WHIP,240,light,overlay);
                x=nx;y=ny;z=nz;
            }
            if (climb && curl==1 && lift<.1f && !mob.injured()) box(disc,out,x,y-.74f,z,1.9f,.6f,1.9f,IVORY,238,light,overlay);
        }
        pose.popPose();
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
                float u=mat%8*16+(a>0?15.5f:.5f);
                float v=mat/8*16+(b>0?.5f:15.5f);
                out.addVertex(m.pose(),x+dx*w*.5f,y+(dy+1)*h*.5f,z+dz*d*.5f)
                        .setColor(color,color,color,255).setUv(u/128,v/128)
                        .setOverlay(overlay).setLight(light).setNormal(m,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0);
            }
        }
    }
}
