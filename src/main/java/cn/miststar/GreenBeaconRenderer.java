package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class GreenBeaconRenderer extends EntityRenderer<GreenBeacon> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/green_beacon_colony.png");
    private static final ResourceLocation STUDY=ResourceLocation.parse("miststar:textures/entity/green_beacon_individual_study.png");
    // Corner bits are x,y,z. UV order is upper left, lower left, lower right, upper right.
    private static final int[][] FACE={{6,4,5,7,0,0,1},{3,1,0,2,0,0,-1},{7,5,1,3,1,0,0},
            {2,0,4,6,-1,0,0},{2,6,7,3,0,1,0},{4,0,1,5,0,-1,0}};
    GreenBeaconRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(GreenBeacon mob) { return mob.individual()?STUDY:SKIN; }
    private static void box(PoseStack.Pose pose,VertexConsumer out,short[] q,boolean study,int light,int overlay,int color) {
        for (int side=0;side<6;side++) {
            int[] face=FACE[side];
            int uv=6+(study?side*4:0);
            for (int k=0;k<4;k++) {
                int bits=face[k];
                float x=q[(bits&1)*3]/128f,y=q[1+((bits>>1)&1)*3]/128f,z=q[2+((bits>>2)&1)*3]/128f;
                float u=q[uv+(k>=2?2:0)]/128f,v=q[uv+(k==1||k==2?3:1)]/128f;
                out.addVertex(pose,x,y,z).setColor(color).setUv(u,v).setOverlay(overlay).setLight(light)
                        .setNormal(pose,face[4],face[5],face[6]);
            }
        }
    }
    @Override public void render(GreenBeacon mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean study=mob.individual();
        boolean far=mob.isAddedToLevel() && entityRenderDispatcher.distanceToSqr(mob)>24*24;
        float power=mob.emission();
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        int bright=LightTexture.pack(Math.max(LightTexture.block(light),power>0?Math.round(4+11*power):0),LightTexture.sky(light));
        int tint=0xff00ff00 | (int)(255-92*power)<<16 | (int)(255-54*power);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(mob)));
        pose.pushPose();
        float scale=mob.getScale();
        pose.translate(0,mob.getBbHeight()/2,0);
        pose.scale(scale,scale,scale);
        if (study) {
            pose.translate(-8.25/16,-9./16,-8./16);
            for (var q:GreenBeaconIndividual.BOXES) box(pose.last(),out,q,true,light,overlay,-1);
        } else {
            double phase=(Math.floorMod(mob.level().getGameTime(),64)+partial)*Math.PI/32;
            pose.translate(0,.03125*Math.sin(phase+mob.getId()),0);
            for (var q:GreenBeaconCluster.BOXES) {
                boolean lit=q[10]==1;
                if (far && !lit) continue;
                box(pose.last(),out,q,false,lit?bright:light,overlay,lit?tint:-1);
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
