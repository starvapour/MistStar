package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class PlainsHunterRenderer extends EntityRenderer<PlainsHunter> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(SteppeCarapaceRunnerMesh.TEXTURE);
    private static final int BACK=0,BELLY=1,EDGE=2,LEG=3,EYE=4,JOINT=5,SAC=6,PUPIL=7,SEAT=8;
    // 仅取一次交付的十二个背甲截面，四足和两对刃肢独立活动。
    private static final java.util.List<SteppeCarapaceRunnerGeometry.Vec> SHELL=SteppeCarapaceRunnerGeometry.frame(0,0).positions();
    private static final SteppeCarapaceRunnerGeometry.Track[] FEET={
        SteppeCarapaceRunnerGeometry.foot(-1,0,0,0),SteppeCarapaceRunnerGeometry.foot(-1,2,0,0),
        SteppeCarapaceRunnerGeometry.foot(1,0,0,0),SteppeCarapaceRunnerGeometry.foot(1,2,0,0)
    };
    PlainsHunterRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius=1.32f; }
    @Override public ResourceLocation getTextureLocation(PlainsHunter mob) { return SKIN; }
    @Override public void render(PlainsHunter mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float t=mob.tickCount+partial;
        boolean rush=mob.mode()==PlainsHunter.RUN, crouch=mob.mode()==PlainsHunter.DAZED;
        float speed=rush?1:Math.min(1,mob.walkAnimation.speed(partial)*1.7f);
        float walk=rush?t*.71f:mob.walkAnimation.position(partial)*.53f;
        float breath=mob.hurtSacs()?.08f:.55f+.32f*Mth.sin(t*(rush?.73f:.15f));
        float cut=mob.mode()==PlainsHunter.SLASH?Mth.sin(Mth.clamp((mob.age()+partial)/12,0,1)*Mth.PI):0;
        float lift=crouch?-6:mob.mode()==PlainsHunter.BRACE?-1.75f:speed*.51f*Mth.sin(walk*2);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=SteppeCarapaceRunnerGeometry.SCALE;
        pose.scale(scale,scale,scale);
        pose.pushPose();
        pose.translate(0,lift,0);
        var m=pose.last();
        box(m,out,0,8,-1,10,7,30,BELLY,200,light,overlay);
        for (int i=0;i<11;i++) {
            var p=SHELL.get(i*10+4);
            float z=(float)p.z(), span=(float)SHELL.get(i*10+14).z()-z;
            float w=Math.round(-SHELL.get(i*10+1).x()),high=Math.round(SHELL.get(i*10+3).y());
            float crest=Math.round(p.y());
            int tile=BACK+10*(i%5);
            box(m,out,0,9,z+span*.5f,w*2,high-9,span+.08f,tile,238,light,overlay);
            box(m,out,0,high-.4f,z+span*.5f,w*1.55f,1.9f,span+.35f,EDGE,210,light,overlay);
            if (mob.saddled() && i>=3 && i<=7) continue;
            box(m,out,0,high+1,z+span*.49f,w,Math.max(1,crest-high-2),span,LEG,242,light,overlay);
            box(m,out,0,crest-1,z+span*.65f,2,1.7f,span*.58f,EDGE,245,light,overlay);
        }
        box(m,out,0,10,-20,6,6,7,JOINT,235,light,overlay);
        box(m,out,0,9,-23,8,6,7,LEG,240,light,overlay);
        box(m,out,0,13,-22,7,3,5,BACK,249,light,overlay);
        box(m,out,0,8.5f,-26,5,3,4,BELLY,184,light,overlay);
        if (mob.saddled()) {
            box(m,out,0,18,-.5f,13,2.75f,14,SEAT,215,light,overlay);
            for (int sign=-1;sign<=1;sign+=2)
                box(m,out,0,20,sign*6-.5f,12,2.5f,2,SEAT,255,light,overlay);
        }
        for (int s=-1;s<=1;s+=2) {
            box(m,out,s*3.71f,11.8f,-25,1.6f,2,3,EYE,255,light,overlay);
            box(m,out,s*4.4f,12,-25.3f,.62f,1.6f,1.3f,PUPIL,204,light,overlay);
            box(m,out,s*4.1f,13.7f,-24,1.6f,1,4,EDGE,230,light,overlay);
            if (mob.saddled()) {
                box(m,out,s*7.35f,9,0,1,11,2,SEAT,225,light,overlay);
                box(m,out,s*7.35f,9.5f,0,1.4f,1.5f,2.6f,EDGE,255,light,overlay);
            }
            for (int q=-1;q<=1;q+=2) {
                float z=q*7-1;
                box(m,out,s*6.35f,12,z,2.6f,5.3f,6.8f,JOINT,183,light,overlay);
                box(m,out,s*7,12.5f,z,1.5f+breath*2,3+breath,5.7f,mob.hurtSacs()?SEAT:SAC,248,light,overlay);
                for(int k=-1;k<=1;k++) box(m,out,s*(7.8f+breath),13,z+k*1.6f,.42f,2+breath,.54f,EDGE,202,light,overlay);
            }
            // 头侧一对短刃，长刃前伸后向内收拢。
            segment(pose,out,3*s,10,-25,5*s,8,-28,1.55f,JOINT,233,light,overlay);
            segment(pose,out,5*s,8,-28,(3-cut)*s,7+cut,-31,1.05f,EDGE,249,light,overlay);
            float x=s*(10-cut*4),y=10+cut*4;
            segment(pose,out,4*s,12,-16,s*8,15,-19,3.7f,LEG,243,light,overlay);
            segment(pose,out,8*s,15,-19,x,y,-22-cut*4,2.7f,BACK,245,light,overlay);
            segment(pose,out,x,y,-22-cut*4,x,6+cut*4,-28-cut*4,1.95f,EDGE,251,light,overlay);
            segment(pose,out,x,6+cut*4,-28-cut*4,x-s*2,5+cut*4,-32-cut*4,1.12f,EDGE,255,light,overlay);
        }
        pose.popPose();
        for(int s=-1;s<=1;s+=2) for (int pair=0;pair<=2;pair+=2) {
            var anchor=FEET[s+1+pair/2];
            float swing=Mth.sin(walk)*s*(pair-1)*speed;
            float rise=3*Math.max(0,Mth.cos(walk)*s*(pair-1))*speed;
            float z=(float)anchor.toe().z()+swing*5.6f;
            float knee=(float)anchor.knee().z()+swing*2.7f;
            float ky=9+rise+lift*.6f;
            float x=(float)anchor.toe().x();
            segment(pose,out,(float)anchor.root().x(),12+lift,(float)anchor.root().z(),x,ky,knee,4.1f,LEG,238,light,overlay);
            box(pose.last(),out,x,ky-2,knee,4.5f,4.6f,4.4f,BACK,230,light,overlay);
            segment(pose,out,x,ky,knee,x,1.65f+rise,z,2.65f,JOINT,242,light,overlay);
            box(pose.last(),out,x,rise+.3f,z,3.65f,2.3f,4.45f,LEG,225,light,overlay);
            for (int claw=-1;claw<=1;claw++)
                box(pose.last(),out,x+claw*1.29f,rise,z-2.5f+Math.abs(claw)*.51f,1,1.17f,2.5f,EDGE,232,light,overlay);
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
                float u=(mat%10==0?8+mat/10*43:mat==LEG?79:mat==EYE?215:mat==JOINT?161:mat==SEAT?17:40)+(a>0?15.5f:.5f);
                float v=(mat%10==0?4:mat==LEG?156:mat==EYE?159:mat==JOINT?192:mat==SEAT?190:40)+(b>0?.5f:15.5f);
                int rgb=switch(mat) {
                    case SAC -> 0xa4edff;
                    case PUPIL -> 0x212028;
                    case SEAT -> 0xff8254;
                    case EYE -> 0xffbf26;
                    default -> 0xffffff;
                };
                out.addVertex(m.pose(),x+dx*w*.5f,y+(dy+1)*h*.5f,z+dz*d*.5f)
                        .setColor((rgb>>16)*color/255,((rgb>>8)&255)*color/255,(rgb&255)*color/255,255).setUv(u/256,v/256)
                        .setOverlay(overlay).setLight(light).setNormal(m,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0);
            }
        }
    }
}
