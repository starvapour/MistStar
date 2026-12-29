package cn.miststar;

final class ModelPreferences {
    private ModelPreferences() {}

    static boolean animated() {
        return !Miststar.DISABLE_MODEL_ANIMATIONS.get();
    }

    static boolean opaquePipes() { return Miststar.DISABLE_TRANSPARENT_PIPES.get(); }

    static void togglePipes() {
        var option=Miststar.DISABLE_TRANSPARENT_PIPES;
        option.set(!option.get());
        option.save();
        ConduitRenderer.clearAnimations();
        net.minecraft.client.Minecraft.getInstance().levelRenderer.allChanged();
    }

    static void toggle() {
        var option=Miststar.DISABLE_MODEL_ANIMATIONS;
        option.set(!option.get());
        option.save();
    }
}
