package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class StrataWingDrakeRenderer extends EntityRenderer<StrataWingDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/strata_wing_drake.png");
    private static final int[][] FACE={{6,4,5,7,0,0,1},{3,1,0,2,0,0,-1},{7,5,1,3,1,0,0},
            {2,0,4,6,-1,0,0},{2,6,7,3,0,1,0},{4,0,1,5,0,-1,0}};
    StrataWingDrakeRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.14f; }
    @Override public ResourceLocation getTextureLocation(StrataWingDrake e) { return SKIN; }
    @Override public void render(StrataWingDrake e,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (e.isInvisible()) return;
        float phase=(e.tickCount+partial)*Mth.TWO_PI/14;
        float amplitude=switch(e.mode()) {
            case StrataWingDrake.CHASE -> .16f;
            case StrataWingDrake.DIVE -> .11f;
            default -> .45f;
        };
        float angle=.035f+amplitude*Mth.sin(phase);
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var out=draw.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        pose.pushPose();
        if (e.isAddedToLevel()) pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.translate(0,StrataWingDrake.LIFT*e.getScale(),0);
        float k=.28f*e.getScale()/16;
        pose.scale(k,k,k);
        pose.mulPose(Axis.XP.rotationDegrees(e.getXRot()));
        for (int g=-1;g<=3;g++) {
            if (g==2) continue;
            pose.pushPose();
            if (Math.abs(g)==1) {
                pose.translate(g*2.7,.74,-2.85);
                pose.mulPose(Axis.ZP.rotation(g*angle));
                pose.translate(-g*2.7,-.74,2.85);
            } else if (g==3) {
                pose.translate(0,0,8.6);
                pose.mulPose(Axis.YP.rotation(.12f*Mth.sin(phase-.84f)));
                pose.translate(0,0,-8.6);
            }
            var frame=pose.last();
            for (var q:StrataWingDrakeMesh.PARTS) if (q[7]==g) {
                for (var face:FACE) for (int j=0;j<4;j++) {
                    int bits=face[j],tile=q[6];
                    float x=q[(bits&1)*3]/16f,y=q[1+((bits>>1)&1)*3]/16f,z=q[2+((bits>>2)&1)*3]/16f;
                    float w=Math.clamp((q[face[4]==0?3:5]-q[face[4]==0?0:2])/16f,1f,12f);
                    float h=Math.clamp((q[face[5]==0?4:5]-q[face[5]==0?1:2])/16f,1f,12f);
                    float u=(tile%4*12+(j>=2?w:0))/48f,v=(tile/4*12+(j==1||j==2?h:0))/24f;
                    out.addVertex(frame,x,y,z).setColor(-1).setUv(u,v).setOverlay(overlay).setLight(light)
                            .setNormal(frame,face[4],face[5],face[6]);
                }
            }
            pose.popPose();
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,draw,light);
    }
}
