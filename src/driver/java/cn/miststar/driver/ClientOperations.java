package cn.miststar.driver;

import static cn.miststar.harness.agent.Arguments.integer;
import static cn.miststar.harness.agent.Arguments.text;

import cn.miststar.driver.mixin.OverlayMessage;
import cn.miststar.harness.Json;
import cn.miststar.harness.agent.LoadedJar;
import cn.miststar.harness.agent.Operation;
import cn.miststar.harness.agent.Unavailable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;

/** What the player sees and does. Input goes through {@link VirtualInput}, never straight to a screen. */
final class ClientOperations {
    private final Minecraft minecraft;
    private final VirtualInput input;

    private ClientOperations(Minecraft minecraft, VirtualInput input) {
        this.minecraft = minecraft;
        this.input = input;
    }

    static Map<String, Operation> of(Minecraft minecraft, VirtualInput input) {
        var operations = new ClientOperations(minecraft, input);
        return Map.ofEntries(
                Map.entry("loadedMod", arguments -> LoadedJar.sha256(ModList.get().getModFileById("miststar").getFile().getFilePath())),
                Map.entry("renderer", arguments -> new JsonPrimitive(GlUtil.getRenderer() + ", OpenGL " + GlUtil.getOpenGLVersion())),
                Map.entry("registered", ClientOperations::registered),
                Map.entry("screen", operations::screen),
                Map.entry("world", operations::world),
                Map.entry("block", operations::block),
                Map.entry("creativeTabs", ClientOperations::creativeTabs),
                Map.entry("actionBar", operations::actionBar),
                Map.entry("drawn", NameTagFrames.watch()::answer),
                Map.entry("click", operations::click),
                Map.entry("clickDrawn", operations::clickDrawn),
                Map.entry("clickTexture", operations::clickTexture),
                Map.entry("clickSlot", operations::clickSlot),
                Map.entry("fill", operations::fill),
                Map.entry("press", arguments -> operations.press(arguments, true)),
                Map.entry("release", arguments -> operations.press(arguments, false)),
                Map.entry("stop", operations::stop));
    }

    /** Whether {@code id} is in the built-in {@code registry}, such as minecraft:item. */
    private static JsonElement registered(JsonObject arguments) {
        var name = ResourceLocation.parse(text(arguments, "registry"));
        var registry = BuiltInRegistries.REGISTRY.getOptional(name)
                .orElseThrow(() -> new IllegalArgumentException("No built-in registry " + name));
        return new JsonPrimitive(registry.containsKey(ResourceLocation.parse(text(arguments, "id"))));
    }

    /** The open screen with its widgets, or no {@code class} when none is open. */
    private JsonElement screen(JsonObject arguments) {
        if (minecraft.getOverlay() != null) throw new Unavailable("The loading screen is up");
        var answer = Json.object("inWorld", minecraft.level != null && minecraft.player != null);
        var screen = minecraft.screen;
        if (screen == null) return answer;
        var widgets = new JsonArray();
        widgets(screen).forEach(widget -> widgets.add(Json.object("key", translationKey(widget.getMessage()).orElse(""),
                "text", widget.getMessage().getString(), "active", widget.isActive())));
        answer.addProperty("class", screen.getClass().getSimpleName());
        answer.addProperty("title", screen.getTitle().getString());
        answer.add("widgets", widgets);
        return answer;
    }

    private JsonElement world(JsonObject arguments) {
        var player = minecraft.player;
        if (player == null || minecraft.level == null) throw new Unavailable("Not in a world");
        return Json.object(
                "name", player.getGameProfile().getName(),
                "uuid", player.getUUID().toString(),
                "dimension", minecraft.level.dimension().location().toString(),
                "x", player.getX(), "y", player.getY(), "z", player.getZ(),
                "xRot", player.getXRot(), "yRot", player.getYRot(),
                "mainHand", BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).toString());
    }

    /** How many stacks each creative tab shows, which the game works out when the creative inventory opens. */
    private static JsonElement creativeTabs(JsonObject arguments) {
        var tabs = new JsonObject();
        CreativeModeTabs.tabs().forEach(tab ->
                tabs.addProperty(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab).toString(), tab.getDisplayItems().size()));
        return tabs;
    }

    private JsonElement block(JsonObject arguments) {
        var position = new BlockPos(integer(arguments, "x"), integer(arguments, "y"), integer(arguments, "z"));
        if (minecraft.level == null || !minecraft.level.isLoaded(position))
            throw new Unavailable("The chunk at " + position.toShortString() + " is not loaded");
        var state = minecraft.level.getBlockState(position);
        return Json.object("id", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), "state",
                BlockState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow());
    }

    /** The overlay message the HUD holds while it has ticks left, drawn or not, with its translation {@code key}. */
    private JsonElement actionBar(JsonObject arguments) {
        var overlay = (OverlayMessage) minecraft.gui;
        if (overlay.message() == null || overlay.ticksLeft() <= 0) throw new Unavailable("The HUD holds no overlay message with ticks left");
        return Json.object("key", translationKey(overlay.message()).orElse(""), "text", overlay.message().getString());
    }

    /** Clicks the widget labelled with the translation {@code key}, or with the literal {@code text}. */
    private JsonElement click(JsonObject arguments) {
        boolean byKey = arguments.has("key");
        String label = text(arguments, byKey ? "key" : "text");
        var widget = widgets(openScreen()).stream()
                .filter(candidate -> byKey ? translationKey(candidate.getMessage()).filter(label::equals).isPresent()
                        : candidate.getMessage().getString().equals(label))
                .filter(AbstractWidget::isActive).findFirst()
                .orElseThrow(() -> new Unavailable("No active widget " + label + " on " + openScreen().getClass().getSimpleName()));
        click(widget);
        return JsonNull.INSTANCE;
    }

    /** Clicks the text with the translation {@code key} on a screen that draws its controls itself, without widgets. */
    private JsonElement clickDrawn(JsonObject arguments) {
        String key = text(arguments, "key");
        var position = DrawnLabels.of(minecraft, openScreen()).position(key)
                .orElseThrow(() -> new Unavailable("No text " + key + " on " + openScreen().getClass().getSimpleName()));
        input.click(position.x(), position.y(), GLFW.GLFW_MOUSE_BUTTON_LEFT);
        return JsonNull.INSTANCE;
    }

    /** Clicks the texture file {@code texture} where the screen draws it with {@code blit}, such as an icon without a text. */
    private JsonElement clickTexture(JsonObject arguments) {
        String texture = text(arguments, "texture");
        var position = DrawnLabels.of(minecraft, openScreen()).position(ResourceLocation.parse(texture))
                .orElseThrow(() -> new Unavailable("No texture " + texture + " on " + openScreen().getClass().getSimpleName()));
        input.click(position.x(), position.y(), GLFW.GLFW_MOUSE_BUTTON_LEFT);
        return JsonNull.INSTANCE;
    }

    /** Clicks slot {@code slot} of the open container with mouse {@code button}. */
    private JsonElement clickSlot(JsonObject arguments) {
        if (!(openScreen() instanceof AbstractContainerScreen<?> screen)) throw new Unavailable("No container is open");
        var slot = screen.getMenu().getSlot(integer(arguments, "slot"));
        input.click(screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8, integer(arguments, "button"));
        return JsonNull.INSTANCE;
    }

    /** Replaces the text of text field number {@code field} by typing. */
    private JsonElement fill(JsonObject arguments) {
        var fields = widgets(openScreen()).stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
        int field = integer(arguments, "field");
        if (field >= fields.size()) throw new Unavailable("No text field " + field + " on " + openScreen().getClass().getSimpleName());
        var box = fields.get(field);
        click(box);
        tap(GLFW.GLFW_KEY_END);
        for (int left = box.getValue().length(); left > 0; left--) tap(GLFW.GLFW_KEY_BACKSPACE);
        String wanted = text(arguments, "text");
        input.type(wanted);
        if (!box.getValue().equals(wanted)) throw new IllegalStateException("Typed " + wanted + ", the field holds " + box.getValue());
        return JsonNull.INSTANCE;
    }

    private JsonElement press(JsonObject arguments, boolean down) {
        input.key(input.named(text(arguments, "key")), down);
        return JsonNull.INSTANCE;
    }

    private JsonElement stop(JsonObject arguments) {
        minecraft.stop();
        return JsonNull.INSTANCE;
    }

    private void tap(int key) {
        var pressed = InputConstants.Type.KEYSYM.getOrCreate(key);
        input.key(pressed, true);
        input.key(pressed, false);
    }

    private void click(AbstractWidget widget) {
        input.click(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private Screen openScreen() {
        if (minecraft.screen == null || minecraft.getOverlay() != null) throw new Unavailable("No screen is open");
        return minecraft.screen;
    }

    private static List<AbstractWidget> widgets(Screen screen) {
        var found = new ArrayList<AbstractWidget>();
        collect(screen, found::add);
        return found;
    }

    private static void collect(ContainerEventHandler parent, Consumer<AbstractWidget> found) {
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget widget) found.accept(widget);
            if (child instanceof ContainerEventHandler nested) collect(nested, found);
        }
    }

    private static Optional<String> translationKey(Component label) {
        return label.getContents() instanceof TranslatableContents contents ? Optional.of(contents.getKey()) : Optional.empty();
    }
}
