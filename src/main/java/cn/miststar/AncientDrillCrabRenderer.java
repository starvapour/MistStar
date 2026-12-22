package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.AncientDrillCrabGeometry.*;

final class AncientDrillCrabRenderer extends EntityRenderer<AncientDrillCrab> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private final Map<Integer,List<Quad>> frames=new HashMap<>();
    AncientDrillCrabRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(AncientDrillCrab crab) { return SKIN; }
    @Override public void render(AncientDrillCrab crab,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (crab.isInvisible()) return;
        int frame=crab.active() || !crab.isAddedToLevel()?Math.floorMod(crab.tickCount*2+(int)(partial*2),CYCLE):-1;
        var mesh=frames.computeIfAbsent(frame,k->sample(k,k<0?0:1).faces());
        pose.pushPose();
        float scale=WORLD_SCALE*crab.getScale();
        pose.translate(0,(GROUND-crab.depth()*2.5f)*SCALE*scale/16,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-scale,-scale,scale);
        AncientDrillCrabParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),mesh,light,
                LivingEntityRenderer.getOverlayCoords(crab,0));
        pose.popPose();
        super.render(crab,yaw,partial,pose,buffers,light);
    }
}
