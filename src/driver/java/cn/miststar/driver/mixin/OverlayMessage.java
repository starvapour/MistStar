package cn.miststar.driver.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The overlay message the HUD holds. */
@Mixin(Gui.class)
public interface OverlayMessage {
    @Accessor("overlayMessageString")
    Component message();

    @Accessor("overlayMessageTime")
    int ticksLeft();
}
