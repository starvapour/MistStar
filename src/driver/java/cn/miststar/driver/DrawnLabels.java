package cn.miststar.driver;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.joml.Vector3f;

/** Draws a screen once more and notes where each translated text ends up, in scaled GUI coordinates. */
final class DrawnLabels extends GuiGraphics {
    private static final int OUTSIDE = -1;

    private final Map<String, Vector3f> positions = new HashMap<>();

    private DrawnLabels(Minecraft minecraft) {
        super(minecraft, minecraft.renderBuffers().bufferSource());
    }

    static DrawnLabels of(Minecraft minecraft, Screen screen) {
        var labels = new DrawnLabels(minecraft);
        screen.render(labels, OUTSIDE, OUTSIDE, 0);
        labels.flush();
        return labels;
    }

    /** The middle of the first text drawn with this translation key. */
    Optional<Vector3f> position(String key) {
        return Optional.ofNullable(positions.get(key));
    }

    @Override
    public void drawCenteredString(Font font, Component text, int x, int y, int color) {
        note(font, text, x, y);
        super.drawCenteredString(font, text, x, y, color);
    }

    @Override
    public int drawString(Font font, Component text, int x, int y, int color, boolean shadow) {
        note(font, text, x + font.width(text) / 2, y);
        return super.drawString(font, text, x, y, color, shadow);
    }

    private void note(Font font, Component text, int middle, int top) {
        if (text.getContents() instanceof TranslatableContents contents)
            positions.putIfAbsent(contents.getKey(), pose().last().pose().transformPosition(new Vector3f(middle, top + font.lineHeight / 2f, 0)));
    }
}
