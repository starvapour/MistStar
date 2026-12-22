package cn.miststar;

final class ModelPreferences {
    private ModelPreferences() {}

    static boolean animated() {
        return !Miststar.DISABLE_MODEL_ANIMATIONS.get();
    }

    static void toggle() {
        var option=Miststar.DISABLE_MODEL_ANIMATIONS;
        option.set(!option.get());
        option.save();
    }
}
