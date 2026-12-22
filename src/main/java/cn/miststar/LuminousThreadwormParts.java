package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class LuminousThreadwormParts {
    private LuminousThreadwormParts() {}
    private static final ModelPart ROOT=LuminousThreadwormGeometry.bake();
    private static final int[] LENGTHS=LuminousThreadwormGeometry.LENGTHS;
    private static final ModelPart[] BODY=new ModelPart[LENGTHS.length];
    static {
        for(int i=0;i<BODY.length;i++) BODY[i]=ROOT.getChild("seg"+i);
    }

    static void renderBody(PoseStack stack,VertexConsumer out,int light,int overlay,LuminousThreadwormGeometry.Pose pose) {
        draw(stack,out,light,overlay,pose,-1);
    }
    static void renderFaintSurface(PoseStack stack,VertexConsumer out,int light,int overlay,
                                   LuminousThreadwormGeometry.Pose pose,boolean enabled,float amount) {
        if(enabled && amount>0) draw(stack,out,light,overlay,pose,
                Math.round(255*Mth.clamp(amount,0,1))<<24|0xffffff);
    }
    private static void draw(PoseStack stack,VertexConsumer out,int light,int overlay,
                             LuminousThreadwormGeometry.Pose pose,int color) {
        // 沿每一节的实际朝向推进，长短节搭接 0.8 像素，远距只放宽截面
        float x=0,y=0,z=0,cx=0,cy=0,cz=0;
        for(int i=0;i<BODY.length;i++) {
            var part=BODY[i];
            float wave=pose.phase()-.89f*i;
            part.yRot=.54f*pose.flex()*Mth.cos(wave+.38f);
            part.zRot=.68f*pose.flex()*Mth.sin(wave);
            part.yScale=part.zScale=pose.width()*(i%2==0?1:.93f);
            part.setPos(x,y,z);
            float dx=Mth.cos(part.yRot)*Mth.cos(part.zRot);
            float dy=Mth.cos(part.yRot)*Mth.sin(part.zRot);
            float dz=-Mth.sin(part.yRot);
            float half=LENGTHS[i]*.5f,step=LENGTHS[i]-.8f;
            cx+=x+half*dx;
            cy+=y+half*dy;
            cz+=z+half*dz;
            x+=step*dx;
            y+=step*dy;
            z+=step*dz;
        }
        stack.pushPose();
        stack.scale(.37f,.37f,.37f);
        float scale=-1f/(16*BODY.length);
        stack.translate(cx*scale,cy*scale,cz*scale);
        ROOT.render(stack,out,light,overlay,color);
        stack.popPose();
    }
}
