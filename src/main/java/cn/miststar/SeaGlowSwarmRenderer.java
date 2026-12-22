package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class SeaGlowSwarmRenderer extends EntityRenderer<SeaGlowSwarm> {
    private final SeaGlowSwarmModel model=new SeaGlowSwarmModel(288L);
    SeaGlowSwarmRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(SeaGlowSwarm e) { return SeaGlowSwarmModel.TEXTURE; }
    @Override public void render(SeaGlowSwarm e,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (e.isInvisible()) return;
        boolean world=e.isAddedToLevel();
        float night=world?SeaGlowSwarm.dusk(e.level().getDayTime()):1;
        float lift=e.lift()/8f;
        double dist=world?entityRenderDispatcher.distanceToSqr(e):0;
        var density=night<=0?SeaGlowSwarmGeometry.Density.DAY:
                dist>28*28?SeaGlowSwarmGeometry.Density.VEIL:SeaGlowSwarmGeometry.Density.MIST;
        double seconds=(e.level().getGameTime()+partial)/20.0+(world?Math.floorMod(e.getUUID().hashCode(),10007):0);
        pose.pushPose();
        float scale=e.getScale();
        pose.scale(scale,scale,scale);
        model.render(pose,draw,entityRenderDispatcher.cameraOrientation(),light,seconds,density,lift,night);
        pose.popPose();
        super.render(e,yaw,partial,pose,draw,light);
    }
}
