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
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/**
 * Draws a screen once more and notes where each translated text and each texture file drawn with {@code blit} ends up, in
 * scaled GUI coordinates.
 */
final class DrawnLabels extends GuiGraphics {
    private static final int OUTSIDE = -1;

    private final Map<String, Vector3f> positions = new HashMap<>();
    private final Map<ResourceLocation, Vector3f> textures = new HashMap<>();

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

    /** The middle of the first place this texture is drawn at. */
    Optional<Vector3f> position(ResourceLocation texture) {
        return Optional.ofNullable(textures.get(texture));
    }

    /** The overload that every one without a depth leads to, except the one for textures of the standard size. */
    @Override
    public void blit(ResourceLocation texture, int x, int y, int width, int height, float u, float v, int regionWidth, int regionHeight,
            int textureWidth, int textureHeight) {
        note(texture, x, y, width, height);
        super.blit(texture, x, y, width, height, u, v, regionWidth, regionHeight, textureWidth, textureHeight);
    }

    /** The overload with a depth, which the one for textures of the standard size leads to. */
    @Override
    public void blit(ResourceLocation texture, int x, int y, int depth, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        note(texture, x, y, width, height);
        super.blit(texture, x, y, depth, u, v, width, height, textureWidth, textureHeight);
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
            positions.putIfAbsent(contents.getKey(), onScreen(middle, top + font.lineHeight / 2f));
    }

    private void note(ResourceLocation texture, int x, int y, int width, int height) {
        textures.putIfAbsent(texture, onScreen(x + width / 2f, y + height / 2f));
    }

    private Vector3f onScreen(float x, float y) {
        return pose().last().pose().transformPosition(new Vector3f(x, y, 0));
    }
}
