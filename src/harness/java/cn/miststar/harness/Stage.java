package cn.miststar.harness;

import cn.miststar.harness.agent.GameAgent;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Starts the servers and clients of one suite and records what its cases did. */
public final class Stage {
    /** The username of the vanilla client. */
    public static final String VANILLA_USERNAME = VanillaClient.USERNAME;

    @FunctionalInterface
    public interface Body {
        void run() throws Exception;
    }

    record Setup(Path directory, Installation installation, Installation development, Processes processes,
            ControlServer control, Settings settings) {}

    private final String suite;
    private final Setup setup;
    private final Map<String, Integer> starts = new HashMap<>();
    private final List<Manifest.CaseResult> results;

    /** @param results takes the result of every case as soon as it is known */
    Stage(String suite, Setup setup, List<Manifest.CaseResult> results) {
        this.suite = suite;
        this.setup = setup;
        this.results = results;
    }

    /** Runs a case. A failed one lets the suite go on; a failure of the run itself ends the suite. */
    public void test(String name, Body body) {
        String id = suite + "." + name;
        var start = Instant.now();
        try {
            body.run();
            record(id, Manifest.Outcome.PASSED, "", start);
        } catch (RunFailure failure) {
            record(id, Manifest.Outcome.FAILED, failure.getMessage(), start);
            throw failure;
        } catch (Exception | AssertionError failure) {
            record(id, Manifest.Outcome.FAILED, failure.toString(), start);
        }
    }

    private void record(String id, Manifest.Outcome outcome, String detail, Instant start) {
        long milliseconds = Duration.between(start, Instant.now()).toMillis();
        results.add(new Manifest.CaseResult(id, outcome, detail, milliseconds));
        System.out.println(outcome + " " + id + " (" + milliseconds + " ms)" + (detail.isEmpty() ? "" : ": " + detail));
    }

    /** Starts a server. The same name again continues its world, with a new port and process. */
    public GameServer start(ServerSpec spec) {
        return start(spec, freePort());
    }

    /** Starts a server on a port the case chose. */
    public GameServer start(ServerSpec spec, int port) {
        var directory = directory(spec.name());
        writeServerFiles(spec, directory, port);
        var installation = spec.development() ? setup.development() : setup.installation();
        String instance = instance(spec.name());
        var launch = installation.server(spec, directory, jvmArguments(instance, setup.settings().serverHeap()));
        var deadline = Instant.now().plus(Limits.START);
        var process = launch(instance, launch, directory);
        try {
            if (!spec.observed()) {
                process.awaitLine("the end of its start", line -> line.contains("Done (") && line.contains("For help, type"),
                        Duration.between(Instant.now(), deadline));
                installation.verifyUnobservedServer(process, directory);
                return new GameServer(process, null, port);
            }
            var observer = setup.control().accept(process, deadline);
            installation.verifyLoadedMod(instance, loadedSha256(observer, deadline));
            return new GameServer(process, observer, port);
        } catch (LaunchFailure failure) {
            throw failure;
        } catch (RunFailure failure) {
            throw new LaunchFailure(failure.getMessage(), failure);
        }
    }

    /** Starts a client and waits for its title screen. */
    public GameClient start(ClientSpec spec) {
        var directory = directory(spec.name());
        writeClientFiles(spec, directory);
        var installation = spec.username() == null ? setup.installation() : setup.development();
        String instance = instance(spec.name());
        var launch = installation.client(spec, directory, jvmArguments(instance, setup.settings().clientHeap()));
        var deadline = Instant.now().plus(Limits.START);
        var process = launch(instance, launch, directory);
        try {
            var driver = setup.control().accept(process, deadline);
            installation.verifyClient(process);
            installation.verifyLoadedMod(instance, loadedSha256(driver, deadline));
            System.out.println(instance + " renders with " + driver.callUntil("renderer", Json.object(), deadline).getAsString());
            var client = new GameClient(driver);
            client.awaitTitleScreen(deadline);
            return client;
        } catch (LaunchFailure failure) {
            throw failure;
        } catch (RunFailure failure) {
            throw new LaunchFailure(failure.getMessage(), failure);
        }
    }

    /** Lets a vanilla client try to join, and returns what it printed until it gave up. */
    public List<String> joinWithVanillaClient(GameServer server) {
        return new VanillaClient(setup.settings().vanillaClient()).join(
                (command, environment, directory) -> launch(instance("vanilla"), new Installation.Launch(command, environment), directory),
                directory("vanilla"), server.port());
    }

    private GameProcess launch(String instance, Installation.Launch launch, Path directory) {
        System.out.println("Starting " + instance);
        return setup.processes().start(instance, launch.command(), directory, launch.environment(),
                setup.directory().resolve("logs").resolve(instance + ".log"));
    }

    private String instance(String name) {
        int start = starts.merge(name, 1, Integer::sum);
        return start == 1 ? name : name + "-" + start;
    }

    private Path directory(String name) {
        try {
            return Files.createDirectories(setup.directory().resolve("games").resolve(name));
        } catch (IOException error) {
            throw new LaunchFailure("Cannot create the directory of " + name, error);
        }
    }

    private List<String> jvmArguments(String instance, String heap) {
        return List.of("-Xmx" + heap, "-Dmiststar.harness.port=" + setup.control().port(), "-Dmiststar.harness.instance=" + instance);
    }

    private static String loadedSha256(RemoteGame game, Instant deadline) {
        var loaded = game.callUntil("loadedMod", Json.object(), deadline);
        return loaded.isJsonNull() ? null : loaded.getAsString();
    }

    private static int freePort() {
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName(GameAgent.HOST))) {
            return socket.getLocalPort();
        } catch (IOException error) {
            throw new LaunchFailure("No free port on the loopback interface", error);
        }
    }

    private static void writeServerFiles(ServerSpec spec, Path directory, int port) {
        var entries = new TreeMap<>(Map.ofEntries(
                Map.entry("server-ip", GameAgent.HOST),
                Map.entry("server-port", Integer.toString(port)),
                Map.entry("online-mode", "false"),
                Map.entry("enforce-secure-profile", "false"),
                Map.entry("level-seed", "20261223"),
                Map.entry("spawn-protection", "0"),
                Map.entry("spawn-monsters", "false"),
                Map.entry("view-distance", "6"),
                Map.entry("simulation-distance", "5"),
                Map.entry("sync-chunk-writes", "false")));
        spec.properties().forEach((key, value) -> {
            if (entries.putIfAbsent(key, value) != null) throw new IllegalArgumentException("Every test server has its own " + key);
        });
        var properties = new Properties();
        properties.putAll(entries);
        try {
            try (var writer = Files.newBufferedWriter(directory.resolve("server.properties"))) {
                properties.store(writer, null);
            }
            Files.writeString(directory.resolve("eula.txt"), "eula=true\n");
            writeStartupSettings(spec.adminFeather(), directory);
        } catch (IOException error) {
            throw new LaunchFailure("Cannot write the server files in " + directory, error);
        }
    }

    private static void writeClientFiles(ClientSpec spec, Path directory) {
        try {
            var options = directory.resolve("options.txt");
            if (Files.notExists(options)) Files.writeString(options, """
                    version:3955
                    onboardAccessibility:false
                    skipMultiplayerWarning:true
                    joinedFirstServer:true
                    pauseOnLostFocus:false
                    tutorialStep:none
                    narrator:0
                    soundCategory_master:0.0
                    guiScale:2
                    renderDistance:6
                    maxFps:60
                    lang:en_us
                    """);
            writeStartupSettings(spec.adminFeather(), directory);
        } catch (IOException error) {
            throw new LaunchFailure("Cannot write the client files in " + directory, error);
        }
    }

    /** Without the admin feather there is no file, so that the mod falls back to its own default. */
    private static void writeStartupSettings(boolean adminFeather, Path directory) throws IOException {
        var file = Files.createDirectories(directory.resolve("config")).resolve("miststar-startup.properties");
        if (adminFeather) Files.writeString(file, "enableAdminFeather=true\n");
        else Files.deleteIfExists(file);
    }
}
