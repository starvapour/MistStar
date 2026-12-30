package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import java.util.HashMap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PinnacleBirdRenderer extends EntityRenderer<PinnacleBird> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/pinnacle_bird.png");
    private final ModelPart model=PinnacleBirdParts.bake();
    private final HashMap<String,ModelPart> parts=new HashMap<>();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PinnacleBird.TYPE.get(),PinnacleBirdRenderer::new);
    }

    private PinnacleBirdRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=1.5f*PinnacleBird.SIZE;
        parts.put("",model);
        for (var s:PinnacleBirdGeometry.SECTIONS) parts.put(s.id(),parts.get(s.parent()).getChild(s.id()));
    }

    @Override public ResourceLocation getTextureLocation(PinnacleBird mob) { return SKIN; }

    private void joint(PinnacleBirdGeometry.Section section,float x,float y,float z,float pitch,float yaw,float roll,float width,float height) {
        var part=parts.get(section.id());
        part.setPos(3*x,3*y,3*z);
        part.xRot=pitch;
        part.yRot=yaw;
        part.zRot=roll;
        part.xScale=width;
        part.yScale=height;
    }

    @Override public void render(PinnacleBird mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var camera=entityRenderDispatcher.camera;
        boolean frontSeat=!camera.isDetached() && camera.getEntity() instanceof net.minecraft.client.player.LocalPlayer rider
                && mob.getFirstPassenger()==rider;
        PinnacleBody.animate(mob,partial,frontSeat,this::joint);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(PinnacleBird.SIZE,PinnacleBird.SIZE,PinnacleBird.SIZE);
        pose.translate(0,1.5,0);
        pose.mulPose(Axis.XP.rotationDegrees(mob.liftAngle(partial)));
        if (mob.deathTime>0) pose.mulPose(Axis.ZP.rotationDegrees(Math.min(90,5*(mob.deathTime+partial))));
        pose.translate(0,-1.5,0);
        pose.scale(1,-1,1);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        PinnacleBirdTrail.render(mob,yaw,partial,pose,buffers,entityRenderDispatcher.camera.getPosition());
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
