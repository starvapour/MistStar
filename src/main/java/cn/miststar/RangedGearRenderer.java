package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class RangedGearRenderer extends EntityRenderer<RangedGear.Shot> {
    private final ItemRenderer items;
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RangedGear.TYPE.get(),RangedGearRenderer::new);
    }
    private RangedGearRenderer(EntityRendererProvider.Context context) {
        super(context);
        items=context.getItemRenderer();
    }
    @Override public ResourceLocation getTextureLocation(RangedGear.Shot shot) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public void render(RangedGear.Shot shot,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        var ammo=shot.ammo();
        if (ammo.isEmpty() || shot.isInvisible()) return;
        float time=shot.tickCount+partial;
        pose.pushPose();
        if (ammo.is(Wildlife.get(RangedGear.BLADE))) {
            pose.mulPose(Axis.XP.rotationDegrees(73+7*(float)Math.sin(time*.42)));
            pose.mulPose(Axis.ZP.rotationDegrees(time*53));
            pose.scale(1.15f,1.15f,1.15f);
        } else if (ammo.getItem() instanceof net.minecraft.world.item.BlockItem) {
            pose.mulPose(Axis.XP.rotationDegrees(time*32));
            pose.mulPose(Axis.YP.rotationDegrees(time*19));
            pose.scale(.25f,.25f,.25f);
        } else {
            // 针体沿速度向量排布，两片交叉侧面让竖直俯射也能辨认针尾
            var v=shot.getDeltaMovement();
            pose.mulPose(Axis.YP.rotation((float)Math.atan2(-v.z,v.x)));
            pose.mulPose(Axis.ZP.rotation((float)Math.atan2(v.y,v.horizontalDistance())));
            pose.scale(.68f,.68f,.68f);
            pose.mulPose(Axis.ZP.rotationDegrees(-45));
            items.renderStatic(ammo,ItemDisplayContext.NONE,light,OverlayTexture.NO_OVERLAY,pose,buffers,shot.level(),0);
            pose.mulPose(Axis.ZP.rotationDegrees(45));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.mulPose(Axis.ZP.rotationDegrees(-45));
        }
        items.renderStatic(ammo,ItemDisplayContext.NONE,light,OverlayTexture.NO_OVERLAY,pose,buffers,shot.level(),0);
        pose.popPose();
        super.render(shot,yaw,partial,pose,buffers,light);
    }
}