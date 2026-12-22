package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;

final class CryogenicRenderer<T extends Mob> extends EntityRenderer<T> {
    private static final ResourceLocation FLAG=ResourceLocation.parse(CryogenicFlagSymbiontDisplay.TEXTURE);
    CryogenicRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(T e) {
        return e instanceof CryogenicBeast?CryogenicBeastModel.TEXTURE:FLAG;
    }
    @Override public void render(T e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(e.getScale(),e.getScale(),e.getScale());
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(e)));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        if (e instanceof CryogenicBeast host) {
            CryogenicBeastModel.draw(pose,out,host.phase(partial),light,overlay);
        } else if (e instanceof FlagSymbiont flag) {
            boolean climb=flag.isPassenger() && flag.climb()>8 && flag.climb()<56;
            double speed=climb ? 1 : flag.isPassenger()?0:Math.min(1,flag.walkAnimation.speed(partial)*3);
            double cycle=(flag.tickCount+partial)/(speed>.1?9:40);
            CryogenicFlagSymbiontDisplay.draw(pose.last(),out,light,overlay,cycle,flag.fold(partial),speed);
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
