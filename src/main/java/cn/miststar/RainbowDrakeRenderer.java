package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class RainbowDrakeRenderer extends EntityRenderer<RainbowDrake> {
    private static final ResourceLocation[] COATS=new ResourceLocation[7];
    static {
        for (int i=0;i<COATS.length;i++) COATS[i]=ResourceLocation.parse("miststar:textures/entity/"+RainbowDrake.ID+"_coat_"+i+".png");
    }
    private final ModelPart root=IridescentArmoredDrakeParts.bake();
    RainbowDrakeRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius=1.22f; }
    @Override public ResourceLocation getTextureLocation(RainbowDrake mob) {
        return COATS[mob.shine()?1:0];
    }
    @Override public void render(RainbowDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float body=Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot);
        float lower=mob.graze(partial);
        float stride=(mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*3.5f,0,1):.78f)*(1-lower);
        float time=mob.tickCount+partial;
        float age=mob.isAddedToLevel()?mob.walkAnimation.position(partial)*3.1f:time*1.52f;
        var view=entityRenderDispatcher.camera.getPosition().subtract(mob.position());
        double bearing=Math.atan2(view.x,view.z)+Math.toRadians(body);
        int phase=Math.floorMod((int)Math.floor(3*bearing/Math.PI+age/10),6);
        var type=IridescentArmoredDrakeParts.armorType(COATS[0],COATS[phase+1],mob.shine());
        IridescentArmoredDrakeParts.animate(root,age,stride,lower);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-body));
        float scale=mob.getScale();
        pose.scale(scale,-scale,scale);
        root.render(pose,buffers.getBuffer(type),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
