package cn.miststar;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

enum WildSound {
    SUNBACK, LEAFBACK, STONEHIDE, BELLHART,
    GEIGER, CHIMEPIPE, HOOKVINE_ROLL, POLAR_GULL,
    WHITE_AUK, VOLT_RUNNER, WHITE_RIDGE, NIGHT_CAT,
    FURBALL, GIANT, SHOCK, HOOVES,
    ROOST, REFILL, JET, LEAP, ALARM, CANOPY, GROVE,
    MEADOW, SHORE, SUNBACK_HURT, SUNBACK_DEATH,
    LEAFBACK_HURT, LEAFBACK_DEATH, STONEHIDE_HURT, STONEHIDE_DEATH,
    BELLHART_HURT, BELLHART_DEATH, WHITE_AUK_HURT, WHITE_AUK_DEATH,
    VOLT_RUNNER_HURT, VOLT_RUNNER_DEATH, WHITE_RIDGE_HURT, WHITE_RIDGE_DEATH,
    NIGHT_CAT_HURT, NIGHT_CAT_DEATH, FURBALL_HURT, FURBALL_DEATH,
    GIANT_HURT, GIANT_DEATH, WORMHOLE, TRUCK, SCAN, SCAN_DONE, MAIL_ARRIVED;

    private DeferredHolder<SoundEvent, SoundEvent> entry;

    static void register(DeferredRegister<SoundEvent> sounds) {
        for (var cue : values()) {
            String id = cue.name().toLowerCase(java.util.Locale.ROOT);
            cue.entry = sounds.register(id, () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath("miststar",id)));
        }
    }

    SoundEvent sound() { return entry.get(); }
}
