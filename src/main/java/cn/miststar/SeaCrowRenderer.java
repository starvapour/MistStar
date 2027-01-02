package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SeaCrowRenderer extends EntityRenderer<SeaCrow> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/sea_crow.png");
    private static final int[][] FACE={{6,4,5,7,0,0,1},{3,1,0,2,0,0,-1},{7,5,1,3,1,0,0},
            {2,0,4,6,-1,0,0},{2,6,7,3,0,1,0},{4,0,1,5,0,-1,0}};
    SeaCrowRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.16f; }
    @Override public ResourceLocation getTextureLocation(SeaCrow e) { return SKIN; }
    @Override protected float getShadowRadius(SeaCrow e) { return shadowRadius*e.getScale(); }
    @Override public void render(SeaCrow e,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (e.isInvisible()) return;
        int mode=e.mode();
        float age=e.tickCount+partial;
        float angle=mode==SeaCrow.ROOST?-.9f:mode==SeaCrow.JET?.08f:.49f*Mth.sin(age*.48f);
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var out=draw.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        pose.pushPose();
        if (e.isAddedToLevel()) pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float k=e.getScale()/16;
        pose.scale(k,k,k);
        for (int g=-1;g<=2;g++) {
            pose.pushPose();
            if (Math.abs(g)==1) {
                pose.translate(g*1.8,4.65,0);
                pose.mulPose(Axis.ZP.rotation(g*angle));
                pose.translate(-g*1.8,-4.65,0);
            }
            if (g==2 && mode!=SeaCrow.ROOST) pose.translate(0,1.1,1);
            var frame=pose.last();
            for (var q:SeaCrowMesh.PARTS) if (q[7]==g) {
                for (var face:FACE) for (int j=0;j<4;j++) {
                    int bits=face[j],tile=q[6];
                    float x=q[(bits&1)*3]/16f,y=q[1+((bits>>1)&1)*3]/16f,z=q[2+((bits>>2)&1)*3]/16f;
                    float w=Math.clamp((q[face[4]==0?3:5]-q[face[4]==0?0:2])/16f,1f,8f);
                    float h=Math.clamp((q[face[5]==0?4:5]-q[face[5]==0?1:2])/16f,1f,8f);
                    float u=(tile%4*8+(j>=2?w:0))/32f,v=(tile/4*8+(j==1||j==2?h:0))/16f;
                    out.addVertex(frame,x,y,z).setColor(-1).setUv(u,v).setOverlay(overlay).setLight(light)
                            .setNormal(frame,face[4],face[5],face[6]);
                }
            }
            pose.popPose();
        }
        if (FishSnatch.small(e.getMainHandItem())) {
            pose.translate(0,5.28,-6.64);
            FishInBeak.draw(e,pose,draw,light,6.4F);
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,draw,light);
    }
}
