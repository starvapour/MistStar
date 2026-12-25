package cn.miststar.harness.agent;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The game's end of the control connection. Requests arrive on a reader thread and run on the game
 * thread, one per {@link #tick()}. Losing the harness ends the game, so no process outlives a run.
 */
public final class GameAgent {
    /** Written out, as the name of the loopback interface means ::1 to some of the processes and 127.0.0.1 to others. */
    public static final String HOST = "127.0.0.1";
    public static final String PORT_PROPERTY = "miststar.harness.port";
    public static final String INSTANCE_PROPERTY = "miststar.harness.instance";

    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private final Map<String, Operation> operations;
    private final Queue<JsonObject> requests = new ConcurrentLinkedQueue<>();
    private final PrintWriter output;
    private long ticks;

    private GameAgent(Map<String, Operation> operations, Socket socket) throws IOException {
        this.operations = Map.copyOf(operations);
        this.output = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
        var reader = new Thread(() -> read(socket), "miststar-harness-reader");
        reader.setDaemon(true);
        reader.start();
    }

    public static GameAgent connect(Map<String, Operation> operations) throws IOException {
        int port = Integer.parseInt(required(PORT_PROPERTY));
        var agent = new GameAgent(operations, new Socket(GameAgent.HOST, port));
        var hello = new JsonObject();
        hello.addProperty("instance", required(INSTANCE_PROPERTY));
        hello.addProperty("pid", ProcessHandle.current().pid());
        agent.output.println(GSON.toJson(hello));
        return agent;
    }

    public void tick() {
        ticks++;
        var request = requests.poll();
        if (request != null) output.println(GSON.toJson(answer(request)));
    }

    private JsonObject answer(JsonObject request) {
        var reply = new JsonObject();
        reply.add("id", request.get("id"));
        reply.addProperty("tick", ticks);
        String name = request.get("operation").getAsString();
        try {
            var operation = operations.get(name);
            if (operation == null) throw new IllegalArgumentException("No operation named " + name);
            JsonElement value = operation.run(request.getAsJsonObject("arguments"));
            reply.add("value", value == null ? JsonNull.INSTANCE : value);
        } catch (Unavailable notYet) {
            reply.addProperty("unavailable", notYet.getMessage());
        } catch (Exception | AssertionError | LinkageError failure) {
            reply.addProperty("error", failure.toString());
        }
        return reply;
    }

    private void read(Socket socket) {
        try (var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line = input.readLine(); line != null; line = input.readLine())
                requests.add(JsonParser.parseString(line).getAsJsonObject());
        } catch (IOException disconnected) {
            System.err.println("Lost the test harness: " + disconnected);
        }
        Runtime.getRuntime().halt(70);
    }

    private static String required(String property) {
        String value = System.getProperty(property);
        if (value == null) throw new IllegalStateException("Missing -D" + property + "; this mod only runs under the test harness");
        return value;
    }
}
