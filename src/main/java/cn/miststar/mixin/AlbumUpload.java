package cn.miststar.mixin;

import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.PreloadedTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PreloadedTexture.class)
public interface AlbumUpload {
    @Nullable
    @Accessor(value="future",remap=false)
    CompletableFuture<?> miststar$pendingImage();
}
