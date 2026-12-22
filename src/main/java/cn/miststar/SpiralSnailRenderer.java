package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class SpiralSnailRenderer extends EntityRenderer<SpiralSnail> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/spiral_snail.png");
    private static final ModelResourceLocation OPEN=mouth(""),CLOSED=mouth("_closed_reference");
    private final ModelPart root=SpiralSnailParts.bake();

    private static ModelResourceLocation mouth(String suffix) {
        return new ModelResourceLocation(ResourceLocation.parse("miststar:block/spiral_snail_recessed_side_mouth"+suffix),"standalone");
    }
    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        event.register(OPEN);
        event.register(CLOSED);
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SpiralSnail.TYPE.get(),SpiralSnailRenderer::new);
    }

    private SpiralSnailRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.85f;
    }
    @Override public ResourceLocation getTextureLocation(SpiralSnail snail) { return BODY; }
    @Override public void render(SpiralSnail snail,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (snail.isInvisible()) return;
        float age=snail.tickCount+partial;
        boolean chewing=snail.chewing() || !snail.isAddedToLevel() && snail.tickCount%100<38;
        int overlay=LivingEntityRenderer.getOverlayCoords(snail,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        SpiralSnailParts.animate(root,age,snail.lift(partial),chewing?1:0);
        var body=root.getChild("body");
        body.getChild("brood_plate").visible=!snail.shed();
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay);
        // 将补件中心对齐轮壳的横向孔道，随主体升降而不叠加第二具外壳
        root.translateAndRotate(pose);
        body.translateAndRotate(pose);
        pose.scale(1.525f,-1.74f,1.74f);
        pose.translate(-.5,-.5,-.5);
        var mc=Minecraft.getInstance();
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(chewing?OPEN:CLOSED),ItemStack.EMPTY,
                light,overlay,pose,buffers.getBuffer(Sheets.cutoutBlockSheet()));
        pose.popPose();
        super.render(snail,yaw,partial,pose,buffers,light);
    }
}
