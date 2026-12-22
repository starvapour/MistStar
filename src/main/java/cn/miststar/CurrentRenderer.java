package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CurrentRenderer extends EntityRenderer<CurrentAnimal> {
    private static final ResourceLocation TUBE=ResourceLocation.parse("miststar:textures/entity/porous_tubeworm.png");
    private static final ResourceLocation SPIN=ResourceLocation.parse("miststar:textures/entity/fourarm_current_spinner.png");
    private static final FourarmCurrentSpinnerParts SPINNER=new FourarmCurrentSpinnerParts();
    private final LongTubeRenderer large=new LongTubeRenderer();
    private final ModelPart tube;
    CurrentRenderer(EntityRendererProvider.Context ctx,boolean longBody) {
        super(ctx);
        tube=longBody?PorousTubewormParts.bake():null;
    }
    @Override public ResourceLocation getTextureLocation(CurrentAnimal mob) { return mob.fullSize()?LongTubeRenderer.SKIN:tube!=null?TUBE:SPIN; }
    @Override public void render(CurrentAnimal mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        float age=mob.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        if(mob.fullSize()){
            large.draw(mob,age,partial,pose,buffers,light,overlay);
            pose.popPose();
            super.render(mob,yaw,partial,pose,buffers,light);
            return;
        }
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(mob)));
        if (tube!=null) {
            float flex=switch(mob.state()) {
                case CurrentAnimal.STILL -> .04f;
                case CurrentAnimal.FLEE -> 1;
                default -> mob.horizontalCollision?.8f:.36f;
            };
            if (mob.deathTime>0) flex=0;
            pose.scale(mob.getScale(),-mob.getScale(),mob.getScale());
            PorousTubewormParts.animate(tube,age*(flex>.7f?1.2f:.42f),flex);
            if (mob.state()==CurrentAnimal.SPLIT) {
                float gap=Math.min(1,(mob.deathTime+partial)/6f);
                var mid=tube.getChild("mid");
                mid.z+=1.6f*gap;
                var fore=mid.getChild("fore");
                fore.z-=3.2f*gap;
                fore.yRot+=.18f*gap;
            }
            tube.render(pose,out,light,overlay);
        } else {
            boolean live=mob.isAddedToLevel();
            float cycle=age%FourarmCurrentSpinnerGeometry.CYCLE/FourarmCurrentSpinnerGeometry.CYCLE;
            float tilt=live?age*.045f:cycle*(float)(Math.PI*2);
            float fill=live?mob.fill():.5f-.5f*(float)Math.cos(tilt);
            pose.translate(0,.14,0);
            pose.mulPose(Axis.YP.rotationDegrees(live?mob.rotation(partial):cycle*360));
            pose.mulPose(Axis.XP.rotationDegrees((float)Math.sin(tilt)*5));
            pose.scale(1,-1,1);
            SPINNER.draw(pose,out,light,overlay,fill);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
