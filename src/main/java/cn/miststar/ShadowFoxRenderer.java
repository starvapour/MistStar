package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ShadowFoxRenderer extends EntityRenderer<ShadowFox> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/shadow_fox.png");
    private final ModelPart root=ShadowFoxParts.bake();
    private final ItemRenderer items;

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ShadowFox.TYPE.get(),ShadowFoxRenderer::new);
    }

    private ShadowFoxRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        items=ctx.getItemRenderer();
    }

    @Override public ResourceLocation getTextureLocation(ShadowFox mob) { return SKIN; }

    @Override public void render(ShadowFox mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        float stride=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*2,0,1):.45f;
        boolean mirage=mob.isAddedToLevel() && mob.isAlive() && mob.hurtTime==0 && !mob.isCurrentlyGlowing();
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        ShadowFoxParts.animate(root,age,stride,mirage?.52f:0,mirage?0:1);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=mob.getScale();
        pose.scale(scale,scale,scale);
        // 折射仅偏移影像，受伤、发光与图鉴预览时显示真身
        float phase=age*.065f+mob.getId();
        if (mirage) pose.translate(.58f*Mth.sin(phase),0,.24f*Mth.cos(phase));
        pose.scale(1,-1,1);
        int alpha=mirage?(int)(68+32*Mth.sin(phase*1.7f)):255;
        root.render(pose,buffers.getBuffer(RenderType.entityTranslucent(SKIN)),light,overlay,(alpha<<24)|0xffffff);
        if (!mob.getMainHandItem().isEmpty()) {
            var body=root.getChild("body");
            root.translateAndRotate(pose);
            body.translateAndRotate(pose);
            body.getChild("head").translateAndRotate(pose);
            pose.translate(0,.12,-.75);
            pose.scale(1,-1,1);
            pose.mulPose(Axis.ZP.rotationDegrees(-42));
            items.renderStatic(mob.getMainHandItem(),ItemDisplayContext.NONE,light,overlay,pose,buffers,mob.level(),0);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
