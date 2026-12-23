package cn.miststar.driver;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCharModsCallback;
import org.lwjgl.glfw.GLFWCursorPosCallback;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWMouseButtonCallback;

/**
 * Feeds the game's own GLFW callbacks. They are taken off the window, so neither the keyboard and
 * mouse of whoever uses this machine nor a change of window focus reaches the game. {@link HeldKeys} answers
 * where the game asks for the state of a key instead.
 */
final class VirtualInput {
    private final Minecraft minecraft;
    private final long window;
    private final GLFWKeyCallback keys;
    private final GLFWCharModsCallback characters;
    private final GLFWMouseButtonCallback buttons;
    private final GLFWCursorPosCallback cursor;

    private VirtualInput(Minecraft minecraft) {
        this.minecraft = minecraft;
        this.window = minecraft.getWindow().getWindow();
        this.keys = GLFW.glfwSetKeyCallback(window, null);
        this.characters = GLFW.glfwSetCharModsCallback(window, null);
        this.buttons = GLFW.glfwSetMouseButtonCallback(window, null);
        this.cursor = GLFW.glfwSetCursorPosCallback(window, null);
        GLFW.glfwSetScrollCallback(window, null);
        GLFW.glfwSetCursorEnterCallback(window, null);
        GLFW.glfwSetWindowFocusCallback(window, null);
        minecraft.setWindowActive(true);
    }

    static VirtualInput replacePhysicalInput(Minecraft minecraft) {
        return new VirtualInput(minecraft);
    }

    void key(InputConstants.Key key, boolean down) {
        int action = down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE;
        switch (key.getType()) {
            case KEYSYM -> {
                if (down) HeldKeys.hold(key.getValue());
                else HeldKeys.release(key.getValue());
                keys.invoke(window, key.getValue(), GLFW.glfwGetKeyScancode(key.getValue()), action, HeldKeys.modifiers());
            }
            case SCANCODE -> keys.invoke(window, GLFW.GLFW_KEY_UNKNOWN, key.getValue(), action, HeldKeys.modifiers());
            case MOUSE -> buttons.invoke(window, key.getValue(), action, HeldKeys.modifiers());
        }
    }

    void type(String text) {
        text.codePoints().forEach(character -> characters.invoke(window, character, HeldKeys.modifiers()));
    }

    /** Clicks a position given in scaled GUI coordinates. */
    void click(double x, double y, int button) {
        var display = minecraft.getWindow();
        cursor.invoke(window, x * display.getScreenWidth() / display.getGuiScaledWidth(),
                y * display.getScreenHeight() / display.getGuiScaledHeight());
        buttons.invoke(window, button, GLFW.GLFW_PRESS, HeldKeys.modifiers());
        buttons.invoke(window, button, GLFW.GLFW_RELEASE, HeldKeys.modifiers());
    }

    /** The key a mapping such as key.use is bound to, or the key of that name, such as key.keyboard.escape. */
    InputConstants.Key named(String name) {
        return Arrays.stream(minecraft.options.keyMappings).filter(mapping -> mapping.getName().equals(name)).findFirst()
                .map(mapping -> mapping.getKey()).orElseGet(() -> InputConstants.getKey(name));
    }
}
