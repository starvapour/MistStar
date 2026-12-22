package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class SkyRenderer extends EntityRenderer<SkyLife> {
    private static final ResourceLocation CLOUD=texture("cloud_swallow"), STORM=texture("thunder_shock"),
            MIST=texture("flicker_mist"), ARC=texture("flicker_mist_glow");

    SkyRenderer(EntityRendererProvider.Context context) { super(context); }

    private static ResourceLocation texture(String id) {
        return ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+id+".png");
    }

    @Override public ResourceLocation getTextureLocation(SkyLife mob) {
        return mob.young()?MIST:mob.storm()?STORM:CLOUD;
    }

    @Override public void render(SkyLife mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        float age=mob.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        var base=buffers.getBuffer(RenderType.entityTranslucent(getTextureLocation(mob)));
        if (mob.young()) {
            var eye=entityRenderDispatcher.camera.getPosition().subtract(mob.position()).add(0,-.36,0).scale(16);
            pose.pushPose();
            pose.translate(0,.36,0);
            pose.scale(1,-1,1);
            double angle=Math.toRadians(mob.getYRot());
            pose.mulPose(com.mojang.math.Axis.YP.rotation((float)(Math.PI-angle)));
            eye=eye.yRot((float)(angle-Math.PI));
            float speed=(float)mob.position().distanceToSqr(mob.xo,mob.yo,mob.zo);
            FlickerMistParts.draw(pose,base,()->buffers.getBuffer(RenderType.entityTranslucent(ARC)),
                    new FlickerMistGeometry.Vec((float)eye.x,(float)-eye.y,(float)eye.z),
                    age,Math.min(1,speed*6),1,LightTexture.FULL_BRIGHT,overlay);
            pose.popPose();
            // 在稀薄云芯内补一段不照亮周围方块的游走电弧
            var spark=buffers.getBuffer(RenderType.entityTranslucent(STORM));
            for (int i=0;i<15;i++) {
                double t=i*.061;
                double y=.35+.087*Math.sin(10*t+age*.25)+.032*Math.sin(i*21+Math.floor(age*.32));
                box(pose.last(),spark,t-.43,y,.13*Math.cos(t*8+age*.2),.066,.024,.025,2,
                        (int)(139+93*Math.sin(i*.38-age*.31)),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            }
        } else {
            boolean storm=mob.storm();
            float scale=storm?SkyLife.STORM_SCALE:SkyLife.CLOUD_SCALE;
            pose.pushPose();
            pose.scale(scale,scale,scale);
            CloudShape.Part draw=(x,y,z,w,h,d,tile,alpha)->box(pose.last(),base,x,y,z,w,h,d,tile,alpha,
                    storm && tile==2?LightTexture.FULL_BRIGHT:light,overlay);
            CloudShape.Part effects=(x,y,z,w,h,d,tile,alpha)->box(pose.last(),base,x,y,z,w,h,d,tile,alpha,
                    storm && tile==2?LightTexture.FULL_BRIGHT:light,OverlayTexture.NO_OVERLAY);
            double time=mob.shapeTime()+partial;
            if (storm) CloudShape.lightning(time,mob.cycle(160)+partial,draw,effects);
            else CloudShape.rain(time,mob.cycle(SkyLife.CLOUD_PERIOD)+partial,draw,effects);
            pose.popPose();
        }
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    private static final int[][] FACES={{0,2,3,1},{5,7,6,4},{4,6,2,0},{1,3,7,5},{4,0,1,5},{2,6,7,3}};
    private static final int[][] NORMALS={{0,0,-1},{0,0,1},{-1,0,0},{1,0,0},{0,-1,0},{0,1,0}};

    private static void box(PoseStack.Pose pose,VertexConsumer out,double x,double y,double z,double w,double h,double d,
                            int tile,int alpha,int light,int overlay) {
        // 顶点编号的三位分别选择局部坐标轴的正负端
        for (int i=0;i<6;i++) {
            var normal=NORMALS[i];
            for (int j=0;j<4;j++) {
                int v=FACES[i][j];
                out.addVertex(pose,(float)(x+((v&1)-.5)*w),(float)(y+(((v>>1)&1)-.5)*h),(float)(z+((v>>2)-.5)*d))
                        .setColor(255,255,255,alpha).setUv(((tile&1)*32+(j>=2?31.5F:.5F))/64,
                                ((tile>>1)*32+(j==1||j==2?.5F:31.5F))/64)
                        .setOverlay(overlay).setLight(light).setNormal(pose,normal[0],normal[1],normal[2]);
            }
        }
    }
}
