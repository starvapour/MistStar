package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class GreyRingCraneRenderer extends EntityRenderer<GreyRingCrane> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/grey_ring_crane.png");
    private static final ResourceLocation FAMILY=ResourceLocation.parse("miststar:textures/entity/grey_ring_crane_family.png");
    private final ModelPart adult=GreyRingCraneParts.bake();
    GreyRingCraneRenderer(EntityRendererProvider.Context ctx) {super(ctx);shadowRadius=.18f;}
    @Override public ResourceLocation getTextureLocation(GreyRingCrane mob) {return mob.isBaby()?FAMILY:SKIN;}
    @Override public void render(GreyRingCrane bird,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (bird.isInvisible())return;
        float age=bird.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(bird,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(bird.getScale(),bird.getScale(),bird.getScale());
        if(!bird.isBaby()) {
            pose.scale(-1,-1,1);
            float spread=bird.flapping()?1:0;
            GreyRingCraneParts.animate(adult,age,spread,spread);
            adult.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        } else {
            if(!bird.isAddedToLevel()) {
                pose.pushPose();
                pose.scale(.0625f,.0625f,.0625f);
                pose.translate(-8,-6,-8);
                draw(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(FAMILY)),0,light,overlay);
                pose.popPose();
            }
            pose.scale(.035f,.035f,.035f);
            pose.translate(-8,-1.5,-8);
            float flap=(bird.flapping() || !bird.isAddedToLevel() && age%66<15)?(float)(.45+.42*Math.sin(age*1.45)):0;
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(FAMILY));
            for(int group=1;group<=3;group++){
                pose.pushPose();
                if(group>1) {
                    int sign=group==2?-1:1;
                    pose.translate(8+sign*1.7,7,9);
                    pose.mulPose(Axis.ZP.rotation(sign*flap));
                    pose.translate(-8-sign*1.7,-7,-9);
                }
                draw(pose.last(),out,group,light,overlay);
                pose.popPose();
            }
        }
        pose.popPose();
        super.render(bird,yaw,partial,pose,buffers,light);
    }
    static void nest(Roost host,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var p=GreyRingCrane.NEST;
        pose.pushPose();
        pose.translate(p.x-.5,Roost.HEIGHT+GreyRingCrane.slopeHeight(host,partial)-5.0/16-.002,p.z-.5);
        pose.scale(.0625f,.0625f,.0625f);
        draw(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(FAMILY)),0,light,overlay);
        pose.popPose();
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer dst,int group,int light,int overlay) {
        for(var b:GreyRingCraneFamily.BOXES) if(b.group()==group) {
            int tile=b.tile();
            for(int i=0;i<6;i++) if((b.mask()&(1<<i))!=0) {
                var order=FACES[i];
                for(int n=0;n<4;n++) {
                    int k=order[n];
                    dst.addVertex(pose,(k&1)==0?b.x():b.X(),(k&2)==0?b.y():b.Y(),(k&4)==0?b.z():b.Z())
                        .setColor(-1).setUv(((tile%64)*8+(n==1||n==2?7.5f:.5f))/512,((tile/64)*8+(n>1?7.5f:.5f))/256)
                        .setOverlay(overlay).setLight(light).setNormal(pose,order[4],order[5],order[6]);
                }
                tile++;
            }
        }
    }
    private static final int[][] FACES={
        {1,0,2,3,0,0,-1},{4,5,7,6,0,0,1},{0,4,6,2,-1,0,0},
        {5,1,3,7,1,0,0},{0,1,5,4,0,-1,0},{6,7,3,2,0,1,0}
    };
}
