package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import cn.miststar.EmberRollerFlameGeometry.Mode;

final class EmberRollerRenderer extends EntityRenderer<EmberRoller> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/ember_roller.png");
    private final ModelPart body=EmberRollerParts.bake();
    private final ModelPart tail=EmberRollerFlameParts.createLayer(Mode.TAIL).bakeRoot();
    private final ModelPart mantle=EmberRollerFlameParts.createLayer(Mode.MANTLE).bakeRoot();

    EmberRollerRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.32f;
    }
    @Override public ResourceLocation getTextureLocation(EmberRoller mob) { return SKIN; }
    @Override public void render(EmberRoller mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var mode=switch(mob.state()) {
            case EmberRoller.MANTLE -> Mode.MANTLE;
            case EmberRoller.TAIL -> Mode.TAIL;
            default -> Mode.OFF;
        };
        boolean roll=mob.state()==EmberRoller.ROLL;
        float age=mob.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(1,-1,1);
        if (roll) {
            pose.translate(0,-.26,0);
            pose.mulPose(Axis.XP.rotationDegrees(age*17));
            pose.translate(0,.26,0);
        }
        if (mode==Mode.OFF) EmberRollerParts.animate(body,mob.walkAnimation.position(partial)*7,roll?1:0);
        else EmberRollerFlameParts.pose(body,mode==Mode.TAIL?tail:null,mode==Mode.MANTLE?mantle:null,age,0,mode,1,.5f);
        if (!roll && mode!=Mode.TAIL) {
            // 对角肢成对迈步，脚爪随抬腿收起
            float step=mob.walkAnimation.position(partial)*1.6f;
            float stride=Math.min(1,mob.walkAnimation.speed(partial)*3);
            for (var section:EmberRollerGeometry.SECTIONS) {
                if (section.side()==0) continue;
                var leg=body.getChild("body").getChild(section.parent()).getChild(section.id());
                float phase=section.side()*(section.parent().equals("fore") ? 1 : -1)*stride;
                leg.z+=phase*2.2f*(float)Math.sin(step);
                leg.y-=Math.max(0,phase*1.6f*(float)Math.cos(step));
            }
        }
        body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        if (mode!=Mode.OFF) {
            boolean jet=mode==Mode.TAIL;
            var skin=ResourceLocation.parse(jet?EmberRollerFlameParts.TAIL_TEXTURE:EmberRollerFlameParts.MANTLE_TEXTURE);
            EmberRollerFlameParts.renderOverlay(jet?tail:mantle,pose,buffers.getBuffer(RenderType.entityTranslucent(skin)),overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
