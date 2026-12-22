package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Chapter 549. Two rear hinges part the fruit around the folded legs. */
final class MelonMimic {
    static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/yellow_mimic.png");
    private static final int[][] SIDES={{2,3,7,6,0,1,0},{4,5,1,0,0,-1,0},{3,2,0,1,0,0,-1},
            {6,7,5,4,0,0,1},{2,6,4,0,-1,0,0},{7,3,1,5,1,0,0}};
    private static void box(PoseStack s,VertexConsumer out,int light,int overlay,int tile,
            float x,float y,float z,float X,float Y,float Z){
        for(var f:SIDES){
            int n=f[4]!=0?2:0;
            int vAxis=f[5]!=0?2:1;
            int skin=tile==0 && f[4]*(x+X)<0 && x*X==0?7:tile;
            for(int i=0;i<4;i++){
                int k=f[i];
                float a=(k&1)==0?x:X,b=(k&2)==0?y:Y,c=(k&4)==0?z:Z;
                float u=(skin%4)*16+8+(n==2?c:a)*.68f;
                float v=(skin/4)*16+(vAxis==2?8+c*.68f:14-b*.92f);
                out.addVertex(s.last(),a,b,c).setColor(-1).setUv(u/64,v/64).setLight(light)
                        .setOverlay(overlay).setNormal(s.last(),f[4],f[5],f[6]);
            }
        }
    }
    static void draw(FruitMimicBug mob,float age,float open,PoseStack s,MultiBufferSource buffers,int light,int overlay){
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        float k=.0175f*mob.getScale(),q=open*open*(3-2*open),shake=Mth.sin(age*1.3f)*q;
        s.scale(k,k,k);
        float lift=.38f+1.9f*q;
        for(int sign:new int[]{-1,1}){
            s.pushPose();
            s.translate(sign*.22*q,lift,3);
            s.mulPose(Axis.YP.rotation(-sign*.54f*q));
            s.translate(0,0,-3);
            for(var b:MelonRind.PIECES)if(b[0]==sign)box(s,out,light,overlay,b[7],b[1],b[2],b[3],b[4],b[5],b[6]);
            s.popPose();
        }
        box(s,out,light,overlay,2,-2.35f,lift+.3f,-2.7f,2.35f,lift+5.45f,3.2f);
        if(q>.02f){
            s.pushPose();
            s.translate(.1f*shake,3.9f+1.35f*q,-2.05f-3.3f*q);
            box(s,out,light,overlay,3,-1.91f,-1.23f,-1.5f,1.91f,1.37f,2);
            box(s,out,light,overlay,5,-1.45f,.8f,-1.7f,1.45f,1.72f,1.14f);
            box(s,out,light,overlay,6,-1.15f,-.92f,-1.63f,1.15f,.29f,-1.35f);
            for(int side:new int[]{-1,1}){
                s.pushPose();
                s.scale(side,1,1);
                box(s,out,light,overlay,6,1.26f,-.22f,-1.76f,1.98f,.75f,-.81f);
                box(s,out,light,overlay,4,1.48f,.36f,-1.82f,1.77f,.61f,-1.62f);
                s.translate(1,-.62,-1.31);
                s.mulPose(Axis.YP.rotation(-q*(.41f+.15f*shake)));
                box(s,out,light,overlay,5,-.42f,-.5f,-2.08f,.41f,.37f,.25f);
                box(s,out,light,overlay,4,-.88f,-.18f,-2.42f,.36f,.55f,-1.83f);
                box(s,out,light,overlay,3,-.37f,-.98f,-1.35f,.24f,-.45f,.21f);
                s.popPose();
            }
            s.popPose();
        }
        for(int side:new int[]{-1,1})for(int row=-1;row<=1;row++){
            s.pushPose();
            s.scale(side,1,1);
            s.translate(1.2,0,row*1.19);
            s.mulPose(Axis.YP.rotation(-row*(.21f+.32f*q)));
            float knee=2.6f+(row==0?2.68f:2.17f)*q+.06f*shake;
            float tip=knee+.45f+1.52f*q;
            float h=.74f+q*(row==0?2.66f:2.18f);
            box(s,out,light,overlay,2,-.1f,h-.31f,-.41f,knee+.29f,h+.5f,.42f);
            box(s,out,light,overlay,5,knee-.46f,h-.63f,-.5f,knee+.45f,h+.51f,.46f);
            box(s,out,light,overlay,3,knee-.19f,h*.52f,-.31f,tip+.2f,h-.13f,.34f);
            box(s,out,light,overlay,3,tip-.43f,.21f,-.31f,tip+.2f,h*.55f+.11f,.34f);
            box(s,out,light,overlay,4,tip-.28f,0,-.28f,tip+.65f,.44f,.27f);
            s.popPose();
        }
    }
}
