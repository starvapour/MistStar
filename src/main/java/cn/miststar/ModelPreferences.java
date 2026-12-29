package cn.miststar;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ModelPreferences {
    private static volatile boolean simpleMachines;

    private ModelPreferences() {}

    // 区块网格会在后台烘焙，先发布当前外观，再由渲染线程重建已加载的网格
    @SubscribeEvent public static void config(ModConfigEvent event) {
        var config=event.getConfig();
        if (config.getType()!=ModConfig.Type.CLIENT || config.getLoadedConfig()==null) return;
        boolean next=Miststar.SIMPLE_MACHINES.get();
        if (simpleMachines==next) return;
        simpleMachines=next;
        if (event instanceof ModConfigEvent.Reloading) {
            var client=Minecraft.getInstance();
            client.execute(()->{
                if (client.level!=null) client.levelRenderer.allChanged();
            });
        }
    }

    static boolean simpleMachines() { return simpleMachines; }

    static void toggleMachines() {
        var option=Miststar.SIMPLE_MACHINES;
        option.set(!option.get());
        option.save();
    }

    static boolean animated() {
        return !Miststar.DISABLE_MODEL_ANIMATIONS.get();
    }

    static boolean opaquePipes() { return Miststar.DISABLE_TRANSPARENT_PIPES.get(); }

    static void togglePipes() {
        var option=Miststar.DISABLE_TRANSPARENT_PIPES;
        option.set(!option.get());
        option.save();
        ConduitRenderer.clearAnimations();
        Minecraft.getInstance().levelRenderer.allChanged();
    }

    static void toggle() {
        var option=Miststar.DISABLE_MODEL_ANIMATIONS;
        option.set(!option.get());
        option.save();
    }
}
