package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class WingseedRenderer extends EntityRenderer<Wingseed> {
    static final ModelResourceLocation MODEL=new ModelResourceLocation(Cocoon.id("item/"+Wingseed.MODEL),"standalone");
    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) { event.register(MODEL); }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Wingseed.TYPE.get(),WingseedRenderer::new);
    }
    private WingseedRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(Wingseed seed) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public void render(Wingseed seed,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (seed.isInvisible()) return;
        float age=seed.tickCount+partial;
        pose.pushPose();
        pose.translate(0,seed.landed()?.002:.033,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (!seed.landed()) {
            pose.mulPose(Axis.XP.rotationDegrees(-2.3f));
            pose.mulPose(Axis.ZP.rotationDegrees((float)(1.67*Math.sin(.42*age))));
        }
        pose.scale(.88f,.88f,.88f);
        pose.translate(-.5,0,-.5);
        SpecimenModels.render(pose,buffers,MODEL,light);
        pose.popPose();
        super.render(seed,yaw,partial,pose,buffers,light);
    }
}
