package cn.miststar.mixin;

import cn.miststar.ItemFaceBatch;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemRenderer.class)
abstract class ItemFaces {
    @ModifyVariable(method="renderQuadList",at=@At("HEAD"),argsOnly=true,require=0,remap=false)
    private VertexConsumer miststar$batch(VertexConsumer output,@Local(argsOnly=true) List<BakedQuad> faces,
                                          @Local(argsOnly=true) ItemStack stack) {
        return faces.size()<16?output:ItemFaceBatch.forItem(output,stack);
    }
}
