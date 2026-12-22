package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.VineAnemoneGeometry.*;

final class VineAnemoneRenderer extends EntityRenderer<VineAnemone> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private final State[][] cache=new State[3][CYCLE];
    VineAnemoneRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(VineAnemone mob) { return SKIN; }
    @Override public void render(VineAnemone mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int mode=mob.mode();
        int age=mode==VineAnemone.REST?0:Math.floorMod(mob.tickCount+mob.getId(),CYCLE);
        float lift=mode==VineAnemone.STEP?1:mode==VineAnemone.GRAZE?.085f+.08f*(float)Math.sin(age*Math.PI/16):0;
        if (cache[mode][age]==null) cache[mode][age]=sample(age,lift);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        VineAnemoneParts.drawFrame(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),cache[mode][age],
                light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
