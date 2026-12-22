package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

final class WheelfaceBeastRenderer extends EntityRenderer<WheelfaceBeast> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/wheelface_beast.png");
    private static final ResourceLocation BUG=ResourceLocation.parse("miststar:textures/entity/prism_beetle.png");
    private final WheelfaceBeastParts parts=new WheelfaceBeastParts();
    private final ModelPart beetle=PrismBeetleParts.bake();
    WheelfaceBeastRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=1.24f;}
    @Override public ResourceLocation getTextureLocation(WheelfaceBeast mob){return SKIN;}
    @Override public void render(WheelfaceBeast mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        var eye=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(mob.position());
        boolean detail=eye.lengthSqr()<100 || !mob.isAddedToLevel();
        float age=mob.tickCount+partial;
        float walk=Mth.clamp((float)mob.getDeltaMovement().horizontalDistance()*9,0,1);
        float strike=mob.swipe(partial);
        var root=parts.pose(age,walk,strike,mob.flinch()?1:0,detail);
        pose.pushPose();
        float angle=Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot);
        var rotation=Axis.YP.rotationDegrees(180-angle);
        pose.mulPose(rotation);
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        if(detail){
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(BUG));
            PrismBeetleParts.animate(beetle,age,0);
            var v=rotation.conjugate().transform(new Vector3f((float)eye.x,(float)eye.y,(float)eye.z).normalize());
            var view=new PrismBeetleGeometry.Vec(-v.x,-v.y,v.z);
            for(int i=0;i<WheelfaceBeastGeometry.TIPS.length;i++){
                var p=WheelfaceBeastGeometry.TIPS[i];
                pose.pushPose();
                pose.translate((p.x()+WheelfaceBeastGeometry.sway(i,age))/16,(p.y()-.16f)/16,p.z()/16);
                pose.scale(1.72f,1.72f,1.72f);
                beetle.render(pose,out,light,overlay);
                PrismBeetleParts.drawCrystal(pose,out,view,1,light,overlay);
                pose.popPose();
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
