package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class GlowEyeRenderer extends EntityRenderer<GlowEyeVulture> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/glow_eye_vulture.png");
    private static final ResourceLocation EYES=ResourceLocation.parse("miststar:textures/entity/glow_eye_vulture_emissive.png");
    private final ModelPart body=GlowEyeVultureParts.bake(),glow=GlowEyeVultureParts.bakeGlow();
    private final List<ModelPart> joints=new ArrayList<>(),lights=new ArrayList<>();

    GlowEyeRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.13f;
        index(body,joints);
        index(glow,lights);
    }
    private static void index(ModelPart root,List<ModelPart> target) {
        var map=new HashMap<String,ModelPart>();
        map.put("",root);
        for (var part:GlowEyeVultureGeometry.SECTIONS) {
            var joint=map.get(part.parent()).getChild(part.id());
            map.put(part.id(),joint);
            target.add(joint);
        }
    }
    @Override public ResourceLocation getTextureLocation(GlowEyeVulture bird) { return BODY; }
    @Override public void render(GlowEyeVulture bird,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (bird.isInvisible()) return;
        boolean preview=!bird.isAddedToLevel();
        float t=bird.tickCount+partial;
        boolean flight=!preview && bird.state()!=GlowEyeVulture.PERCH && bird.state()!=GlowEyeVulture.DISPLAY;
        float spread=preview?Math.clamp((Math.abs(t%130-65)-13)/12,0,1):bird.showing() || flight?1:0;
        float cover=!preview && !bird.showing()?1:Math.max(0,1-Math.abs(t%38-19)*.38f);
        float beat=flight?(float)Math.sin(t*.76f)*.56f:0;
        int i=0;
        for (var part:GlowEyeVultureGeometry.SECTIONS) {
            var p=GlowEyeVultureGeometry.pose(part,t,spread,cover);
            var joint=joints.get(i);
            joint.setPos(p.x(),p.y(),p.z());
            joint.xRot=p.pitch();
            joint.yRot=p.yaw();
            joint.zRot=p.roll();
            if (part.id().startsWith("wing_")) {
                joint.zRot+=beat*part.side();
                if (flight && !bird.showing()) joint.xRot*=.24f;
            }
            if (part.id().equals("head") && !flight) joint.zRot=.13f*(float)Math.sin(t*.13);
            var lamp=lights.get(i++);
            lamp.copyFrom(joint);
            joint.visible=lamp.visible=p.visible();
        }
        int overlay=LivingEntityRenderer.getOverlayCoords(bird,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(1,-1,1);
        body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay);
        if (spread>.65f && cover<.52f)
            glow.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(EYES)),LightTexture.FULL_BRIGHT,overlay);
        pose.popPose();
        super.render(bird,yaw,partial,pose,buffers,light);
    }
}
