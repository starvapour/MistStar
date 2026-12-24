package cn.miststar.harness;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.Predicate;

/** A dedicated server that is up. What it answers through the observer mod is authoritative. */
public final class GameServer implements AutoCloseable {
    /** What Minecraft logs for a failure that ends the server, damages its shutdown or loses its world. */
    private static final List<String> CRASHES = List.of("]: Encountered an unexpected exception", "]: Exception stopping the server",
            "]: Exception closing the level", "]: Failed to save level ", "]: Failed to unlock level ", "]: Uncaught exception in server thread");

    private final GameProcess process;
    private final RemoteGame observer;
    private final int port;
    private boolean stopped;

    GameServer(GameProcess process, RemoteGame observer, int port) {
        this.process = process;
        this.observer = observer;
        this.port = port;
    }

    GameProcess process() {
        return process;
    }

    public int port() {
        return port;
    }

    public long pid() {
        return process.pid();
    }

    public RemoteGame observer() {
        if (observer == null) throw new IllegalStateException(process.name() + " runs without the observer mod");
        return observer;
    }

    /** Runs a console command and fails on a syntax error or an unsuccessful result. */
    public JsonElement command(String command) {
        return observer().call("command", Json.object("command", command));
    }

    /** Runs a console command that may find nothing to do, and fails if it goes wrong in any other way. */
    public void tryCommand(String command) {
        succeeds(command);
    }

    /** Whether a console command, such as {@code execute if}, has a result above 0. Anything but finding nothing to do is a failure. */
    public boolean succeeds(String command) {
        return observer().call("succeeds", Json.object("command", command)).getAsBoolean();
    }

    /** Repeats a command that only asks, such as {@code execute if}, until it succeeds. */
    public void awaitSuccess(String command) {
        await("/" + command, "succeeds", Json.object("command", command), JsonElement::getAsBoolean);
    }

    public JsonElement await(String what, String operation, JsonObject arguments, Predicate<JsonElement> condition) {
        return observer().await(what, operation, arguments, condition);
    }

    /** What the server knows about an online player. */
    public JsonObject player(String name) {
        return observer().call("player", Json.object("name", name)).getAsJsonObject();
    }

    /** The registry ID of a block in the Overworld. */
    public String block(int x, int y, int z) {
        return observer().call("block", Json.object("x", x, "y", y, "z", z)).getAsJsonObject().get("id").getAsString();
    }

    public void awaitBlock(String id, int x, int y, int z) {
        await("block " + id + " at " + x + " " + y + " " + z, "block", Json.object("x", x, "y", y, "z", z),
                block -> block.getAsJsonObject().get("id").getAsString().equals(id));
    }

    /** Waits for a line on the console, the only evidence a server without the observer mod gives. */
    public void awaitConsole(String what, Predicate<String> line) {
        process.awaitLine(what, line, Limits.START);
    }

    /** Whether the console has shown such a line so far. */
    public boolean printed(Predicate<String> line) {
        return process.printed(line);
    }

    /**
     * Stops through the console, as an administrator does, once no terrain is being generated: Minecraft 1.21.1 can hang
     * in {@code ChunkMap.processUnloads} for good if it stops earlier. A server without the observer mod stops at once.
     */
    public void stop() {
        stopped = true;
        if (!process.alive()) throw new RunFailure(process.name() + " " + process.exit() + " before it was asked to stop");
        process.stop(deadline -> {
            if (observer != null)
                observer.awaitUntil("the end of terrain generation before the stop", "generating", Json.object(), held -> held.getAsInt() == 0, deadline);
            process.sendLine("stop");
        });
        requireNoCrash(process);
    }

    /** Fails if the server broke down at any time. It logs that, but its exit code can still be that of a normal end. */
    static void requireNoCrash(GameProcess server) {
        var crashes = server.output().stream().filter(line -> CRASHES.stream().anyMatch(line::contains)).toList();
        if (!crashes.isEmpty()) throw new RunFailure(server.name() + " broke down: " + crashes);
    }

    /** Stops the server unless the suite already did; a server that died by itself fails the run. */
    @Override
    public void close() {
        if (!stopped) stop();
    }
}
