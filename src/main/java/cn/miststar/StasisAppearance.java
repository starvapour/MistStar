package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// 仅在客户端按注册名查找可选的 YSM 外观，不将模型、附件或模组类写入存档
final class StasisAppearance {
    private static final AttachmentType<?> MODEL=NeoForgeRegistries.ATTACHMENT_TYPES.get(
            ResourceLocation.fromNamespaceAndPath("yes_steve_model","animatable"));
    private static final RenderType SHADOW=RenderType.entityShadow(ResourceLocation.withDefaultNamespace("textures/misc/shadow.png"));
    static final VertexConsumer DISCARD=VertexMultiConsumer.create(new VertexConsumer[0]);

    static boolean available() {return MODEL!=null;}

    static boolean draw(AbstractClientPlayer image,float yaw,PoseStack pose,MultiBufferSource buffers,int light) {
        return MODEL!=null && draw(MODEL,image,yaw,pose,buffers,light);
    }

    private static <T> boolean draw(AttachmentType<T> type,AbstractClientPlayer image,float yaw,PoseStack pose,
                                    MultiBufferSource buffers,int light) {
        var source=image.level().getPlayerByUUID(image.getUUID());
        if (source==null) return false;
        var model=source.getExistingData(type).orElse(null);
        if (model==null) return false;
        // 仅在分发此次渲染时借用外观，位置、装备和姿态都来自投影
        var previous=image.setData(type,model);
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(image,0,0,0,yaw,1,pose,
                    layer->layer==SHADOW?DISCARD:buffers.getBuffer(layer),light);
        } finally {
            if (previous==null) image.removeData(type);
            else image.setData(type,previous);
        }
        return true;
    }
}
