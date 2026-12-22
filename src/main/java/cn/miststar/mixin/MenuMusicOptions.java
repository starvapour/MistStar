package cn.miststar.mixin;

import cn.miststar.MistMusic;
import java.util.List;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Options.class)
abstract class MenuMusicOptions {
    @Shadow public List<String> resourcePacks;
    @Unique private boolean miststar$menuMusicInitialized;

    // 单独记录是否已设置过默认值，之后由原版资源包列表保存玩家的选择
    @Inject(method="processOptions",at=@At("TAIL"),remap=false)
    private void miststar$musicSetting(Options.FieldAccess options,CallbackInfo info) {
        miststar$menuMusicInitialized=options.process("miststarMenuMusicInitialized",miststar$menuMusicInitialized);
    }

    @Inject(method="loadSelectedResourcePacks",at=@At("HEAD"),remap=false)
    private void miststar$defaultMusic(PackRepository packs,CallbackInfo info) {
        if (miststar$menuMusicInitialized) return;
        String id="mod/"+MistMusic.MENU_PACK;
        if (packs.getPack(id)==null) return;
        if (!resourcePacks.contains(id)) resourcePacks.addFirst(id);
        miststar$menuMusicInitialized=true;
    }
}
