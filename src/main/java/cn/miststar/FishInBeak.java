package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;

final class FishInBeak {
    static void draw(Mob bird, PoseStack pose, MultiBufferSource buffers, int light, float size) {
        pose.mulPose(Axis.ZP.rotationDegrees(-30));
        pose.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(bird.getMainHandItem(), ItemDisplayContext.NONE,
                light, LivingEntityRenderer.getOverlayCoords(bird, 0), pose, buffers, bird.level(), bird.getId());
    }
}
