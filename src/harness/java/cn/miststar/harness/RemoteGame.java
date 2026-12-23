package cn.miststar.harness;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Predicate;

/** A running game that answers one operation per game tick. Condition limits count its own ticks. */
public final class RemoteGame {
    private static final Gson GSON = new Gson();

    private final GameProcess process;
    private final Socket socket;
    private final BufferedReader input;
    private final PrintWriter output;
    private final long pid;
    private long requests;

    RemoteGame(GameProcess process, Socket socket, BufferedReader input, long pid) throws IOException {
        this.process = process;
        this.socket = socket;
        this.input = input;
        this.output = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
        this.pid = pid;
    }

    GameProcess process() {
        return process;
    }

    /** The game's own process, which under a launcher is not the one the harness started. */
    public long pid() {
        return pid;
    }

    /** Runs the operation as soon as the state it needs is there, within the default limit. */
    public JsonElement call(String operation, JsonObject arguments) {
        return await(operation + " " + arguments, operation, arguments, value -> true);
    }

    /** Repeats a read-only operation until its value satisfies the condition, within {@value Limits#CONDITION_TICKS} ticks. */
    public JsonElement await(String what, String operation, JsonObject arguments, Predicate<JsonElement> condition) {
        return awaitTicks(what, operation, arguments, condition, Limits.CONDITION_TICKS);
    }

    /** As {@link #await}, for a condition that takes longer. @param reason why the default limit is too short */
    public JsonElement awaitLong(String what, String operation, JsonObject arguments, Predicate<JsonElement> condition,
            int ticks, String reason) {
        if (ticks <= Limits.CONDITION_TICKS || ticks > Limits.LONG_CONDITION_TICKS)
            throw new IllegalArgumentException("A long limit is " + (Limits.CONDITION_TICKS + 1) + " to " + Limits.LONG_CONDITION_TICKS + " ticks");
        if (reason.isBlank()) throw new IllegalArgumentException("A long limit needs a reason");
        return awaitTicks(what + " (" + reason + ")", operation, arguments, condition, ticks);
    }

    private JsonElement awaitTicks(String what, String operation, JsonObject arguments, Predicate<JsonElement> condition, int ticks) {
        long first = -1;
        while (true) {
            var reply = request(operation, arguments, Limits.REPLY);
            long tick = reply.get("tick").getAsLong();
            if (first < 0) first = tick;
            if (tick - first <= ticks && reply.has("value") && condition.test(reply.get("value"))) return reply.get("value");
            if (tick - first >= ticks)
                throw new AssertionError(process.name() + ": not within " + ticks + " ticks: " + what + "; last answer: " + state(reply));
        }
    }

    /**
     * As {@link #await}, against the clock, for a start, a join or a stop, whose failure ends the run. Loading can keep
     * the game thread busy for longer than {@link Limits#REPLY}, so a reply may take whatever is left.
     */
    JsonElement awaitUntil(String what, String operation, JsonObject arguments, Predicate<JsonElement> condition, Instant deadline) {
        String last = "none";
        for (var left = Duration.between(Instant.now(), deadline); left.toMillis() > 0; left = Duration.between(Instant.now(), deadline)) {
            var reply = request(operation, arguments, left);
            if (!Instant.now().isAfter(deadline) && reply.has("value") && condition.test(reply.get("value"))) return reply.get("value");
            last = state(reply);
        }
        throw new RunFailure(process.name() + ": out of time waiting for " + what + "; last answer: " + last);
    }

    /** As {@link #call}, against the clock. */
    JsonElement callUntil(String operation, JsonObject arguments, Instant deadline) {
        return awaitUntil(operation + " " + arguments, operation, arguments, value -> true, deadline);
    }

    private JsonObject request(String operation, JsonObject arguments, Duration limit) {
        long id = ++requests;
        output.println(GSON.toJson(Json.object("id", id, "operation", operation, "arguments", arguments)));
        try {
            socket.setSoTimeout((int) limit.toMillis());
            String line = input.readLine();
            if (line == null) throw lost(operation);
            var reply = JsonParser.parseString(line).getAsJsonObject();
            if (reply.get("id").getAsLong() != id) throw new RunFailure(process.name() + " answered out of order");
            if (reply.has("error")) throw new AssertionError(process.name() + ": " + operation + " " + arguments + ": " + reply.get("error").getAsString());
            return reply;
        } catch (SocketTimeoutException silence) {
            throw new RunFailure(process.name() + " stopped answering: no reply to " + operation + " within " + limit.toSeconds() + " s", silence);
        } catch (IOException error) {
            throw lost(operation);
        }
    }

    private RunFailure lost(String operation) {
        try {
            Thread.sleep(Duration.ofSeconds(1));
        } catch (InterruptedException interrupted) {
            throw new RunFailure("Interrupted while " + process.name() + " was exiting", interrupted);
        }
        return new RunFailure(process.name() + " went away during " + operation + ": it " + process.exit());
    }

    private static String state(JsonObject reply) {
        return reply.has("value") ? reply.get("value").toString() : reply.get("unavailable").getAsString();
    }
}
