package cn.miststar.harness;

import cn.miststar.harness.agent.GameAgent;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;

/** A real client that is driven through its keyboard and mouse callbacks. */
public final class GameClient implements AutoCloseable {
    private static final JsonObject NONE = new JsonObject();

    private final RemoteGame driver;
    private boolean stopped;

    GameClient(RemoteGame driver) {
        this.driver = driver;
    }

    public RemoteGame driver() {
        return driver;
    }

    public JsonElement await(String what, String operation, JsonObject arguments, Predicate<JsonElement> condition) {
        return driver.await(what, operation, arguments, condition);
    }

    /** Joins through Multiplayer and Direct Connection, from the title screen or after a disconnect. */
    public void join(GameServer server) {
        var deadline = Instant.now().plus(Limits.START);
        while (true) {
            String screen = driver.awaitUntil("a menu to join from", "screen", NONE,
                    value -> isAny(value, "TitleScreen", "DisconnectedScreen", "JoinMultiplayerScreen"), deadline)
                    .getAsJsonObject().get("class").getAsString();
            if (screen.equals("JoinMultiplayerScreen")) break;
            click(screen.equals("TitleScreen") ? "menu.multiplayer" : "gui.toMenu", deadline);
        }
        click("selectServer.direct", deadline);
        driver.awaitUntil("the address field", "screen", NONE, value -> isAny(value, "DirectJoinServerScreen"), deadline);
        driver.callUntil("fill", Json.object("field", 0, "text", GameAgent.HOST + ":" + server.port()), deadline);
        click("selectServer.select", deadline);
        driver.awaitUntil("the world of " + server.process().name(), "screen", NONE, value -> {
            if (isAny(value, "DisconnectedScreen")) throw new AssertionError("Refused by " + server.process().name() + ": " + value);
            return inWorld(value);
        }, deadline);
        driver.callUntil("world", NONE, deadline);
    }

    private void click(String translationKey, Instant deadline) {
        driver.callUntil("click", Json.object("key", translationKey), deadline);
    }

    void awaitTitleScreen(Instant deadline) {
        driver.awaitUntil("the title screen", "screen", NONE, value -> isAny(value, "TitleScreen"), deadline);
    }

    /** Leaves through the pause menu. */
    public void leave() {
        press("key.keyboard.escape");
        click("menu.disconnect");
        driver.await("the menu after leaving", "screen", NONE, value -> isAny(value, "TitleScreen", "JoinMultiplayerScreen"));
    }

    /** What the client knows about its own player and level. */
    public JsonObject world() {
        return driver.call("world", NONE).getAsJsonObject();
    }

    public String playerName() {
        return world().get("name").getAsString();
    }

    public void awaitBlock(String id, int x, int y, int z) {
        await("block " + id + " at " + x + " " + y + " " + z, "block", Json.object("x", x, "y", y, "z", z),
                block -> block.getAsJsonObject().get("id").getAsString().equals(id));
    }

    public void awaitNoScreen() {
        await("no open screen", "screen", NONE, GameClient::inWorld);
    }

    public void awaitScreen(String simpleClassName) {
        await("the open " + simpleClassName, "screen", NONE, value -> isAny(value, simpleClassName));
    }

    /** Clicks the widget whose label has this translation key. */
    public void click(String translationKey) {
        driver.call("click", Json.object("key", translationKey));
    }

    /** Clicks the text with this translation key on a screen that draws its own controls. */
    public void clickDrawn(String translationKey) {
        driver.call("clickDrawn", Json.object("key", translationKey));
    }

    /** Clicks the texture file with this resource location where a screen draws it with {@code blit}. */
    public void clickTexture(String texture) {
        driver.call("clickTexture", Json.object("texture", texture));
    }

    /** Clicks a slot of the open container, by its number in the menu, with a mouse button. */
    public void clickSlot(int slot, int button) {
        driver.call("clickSlot", Json.object("slot", slot, "button", button));
    }

    /** Replaces the text of the n-th text field of the open screen. */
    public void fill(int field, String text) {
        driver.call("fill", Json.object("field", field, "text", text));
    }

    /** Presses and releases a key ("key.keyboard.escape") or whatever a key mapping ("key.use") is bound to. */
    public void press(String key) {
        hold(key);
        release(key);
    }

    public void hold(String key) {
        driver.call("press", Json.object("key", key));
    }

    public void release(String key) {
        driver.call("release", Json.object("key", key));
    }

    public void stop() {
        stopped = true;
        driver.process().stop(deadline -> driver.callUntil("stop", NONE, deadline));
    }

    @Override
    public void close() {
        if (!stopped) stop();
    }

    private static boolean inWorld(JsonElement screen) {
        var value = screen.getAsJsonObject();
        return value.get("inWorld").getAsBoolean() && !value.has("class");
    }

    private static boolean isAny(JsonElement screen, String... simpleClassNames) {
        var value = screen.getAsJsonObject();
        return value.has("class") && List.of(simpleClassNames).contains(value.get("class").getAsString());
    }
}
