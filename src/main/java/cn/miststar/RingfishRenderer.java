package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class RingfishRenderer extends EntityRenderer<Ringfish> {
    private static final ResourceLocation BODY=ResourceLocation.parse(RingfishGeometry.BASE_TEXTURE);
    private static final ResourceLocation GLOW=ResourceLocation.parse(RingfishGeometry.GLOW_TEXTURE);
    private static final ModelResourceLocation CLOSED=pod("closed"),SPLIT=pod("split");
    private final ModelPart root=RingfishParts.bake();

    private static ModelResourceLocation pod(String part) {
        return new ModelResourceLocation(ResourceLocation.parse("miststar:item/ringfish_released_egg_capsule_"+part),"standalone");
    }
    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        event.register(CLOSED);
        event.register(SPLIT);
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Ringfish.TYPE.get(),RingfishRenderer::new);
        event.registerEntityRenderer(Ringfish.CAPSULE.get(),PodRenderer::new);
    }

    private RingfishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Ringfish fish) { return BODY; }
    @Override public void render(Ringfish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        float age=GiantBody.cycle(fish,RingfishGeometry.CYCLE)+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(fish,0);
        pose.pushPose();
        pose.translate(0,fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        RingfishParts.animate(root,age,.75f);
        var skin=buffers.getBuffer(RenderType.entityCutoutNoCull(BODY));
        root.render(pose,skin,light,overlay);
        float phase=fish.contracting()?age*4:age;
        float pulse=fish.contracting()?1:.2f;
        RingfishParts.drawRings(pose,skin,null,phase,pulse,false,light,overlay);
        var glow=buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW,false));
        RingfishParts.drawRings(pose,null,glow,phase,pulse,true,light,overlay);
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }

    static final class PodRenderer extends EntityRenderer<Ringfish.Capsule> {
        PodRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
        @Override public ResourceLocation getTextureLocation(Ringfish.Capsule pod) { return InventoryMenu.BLOCK_ATLAS; }
        @Override public void render(Ringfish.Capsule pod,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
            var mc=Minecraft.getInstance();
            pose.pushPose();
            pose.translate(-.5,-.0625,-.5);
            mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(pod.split()?SPLIT:CLOSED),ItemStack.EMPTY,light,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,pose,buffers.getBuffer(Sheets.cutoutBlockSheet()));
            pose.popPose();
        }
    }
}
