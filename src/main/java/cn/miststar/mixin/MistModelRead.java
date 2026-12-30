package cn.miststar.mixin;

import cn.miststar.ModelElements;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.io.IOException;
import java.io.Reader;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelManager.class)
abstract class MistModelRead {
    // 只有这里同时保留了文件名和实际提供该文件的资源包，覆盖包交给原加载器
    @WrapOperation(method="lambda$loadBlockModels$8",require=0,remap=false,
            at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/block/model/BlockModel;fromStream(Ljava/io/Reader;)Lnet/minecraft/client/renderer/block/model/BlockModel;"))
    private static BlockModel miststar$read(Reader reader,Operation<BlockModel> original,
                                           Map.Entry<ResourceLocation,Resource> entry) throws IOException {
        if (!entry.getKey().getNamespace().equals("miststar") || !entry.getValue().sourcePackId().equals("mod/miststar"))
            return original.call(reader);
        var model=ModelElements.read(reader,original::call);
        if (model!=null) return model;
        try (var file=entry.getValue().openAsReader()) {
            return original.call(file);
        }
    }
}
