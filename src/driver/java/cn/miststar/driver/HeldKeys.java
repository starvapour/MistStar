package cn.miststar.driver;

import java.util.HashSet;
import java.util.Set;
import org.lwjgl.glfw.GLFW;

/** The keys a test holds down, by GLFW key code. Only the render thread reads or changes them. */
public final class HeldKeys {
    private static final Set<Integer> KEYS = new HashSet<>();

    private HeldKeys() {}

    public static boolean contains(int key) {
        return KEYS.contains(key);
    }

    /** The modifier bits GLFW passes to its callbacks. */
    static int modifiers() {
        return modifier(GLFW.GLFW_MOD_SHIFT, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT)
                | modifier(GLFW.GLFW_MOD_CONTROL, GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL)
                | modifier(GLFW.GLFW_MOD_ALT, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT)
                | modifier(GLFW.GLFW_MOD_SUPER, GLFW.GLFW_KEY_LEFT_SUPER, GLFW.GLFW_KEY_RIGHT_SUPER);
    }

    private static int modifier(int bit, int left, int right) {
        return contains(left) || contains(right) ? bit : 0;
    }

    static void hold(int key) {
        KEYS.add(key);
    }

    static void release(int key) {
        KEYS.remove(key);
    }
}
