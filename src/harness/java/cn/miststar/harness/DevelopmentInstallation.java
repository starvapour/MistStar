package cn.miststar.harness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Runs the ModDevGradle run configurations, whose command lines Gradle wrote down one argument per line. */
final class DevelopmentInstallation implements Installation {
    private static final String DEFAULT_USERNAME = "Tester";
    private static final String NO_LOADING_WINDOW = "ImmediateWindowProvider not loading because splash screen is disabled";

    private final Path launches;

    DevelopmentInstallation(Path launches) {
        this.launches = launches;
    }

    @Override
    public Launch server(ServerSpec spec, Path directory, List<String> jvmArguments) {
        return launch(spec.observed() ? "observedServer" : "server", jvmArguments, List.of());
    }

    /** Turns off NeoForge's early loading window, which now and then crashes a client before Minecraft loads. */
    @Override
    public Launch client(ClientSpec spec, Path directory, List<String> jvmArguments) {
        try {
            Files.writeString(Files.createDirectories(directory.resolve("config")).resolve("fml.toml"), "earlyWindowControl = false\n");
        } catch (IOException error) {
            throw new LaunchFailure("Cannot turn off the early loading window in " + directory, error);
        }
        String username = spec.username() == null ? DEFAULT_USERNAME : spec.username();
        return launch("drivenClient", jvmArguments, List.of("--username", username));
    }

    Launch gameTestServer(List<String> jvmArguments) {
        return launch("gameTestServer", jvmArguments, List.of());
    }

    private Launch launch(String run, List<String> jvmArguments, List<String> programArguments) {
        try {
            var command = new ArrayList<>(Files.readAllLines(launches.resolve(run + ".txt")));
            command.addAll(1, jvmArguments);
            command.addAll(programArguments);
            return new Launch(List.copyOf(command), Map.of());
        } catch (IOException error) {
            throw new LaunchFailure("Gradle did not write the command line of the run " + run, error);
        }
    }

    @Override
    public void verifyClient(GameProcess client) {
        if (!client.printed(line -> line.contains(NO_LOADING_WINDOW)))
            throw new LaunchFailure(client.name() + " did not log that the early loading window is off");
    }

    @Override
    public void verifyUnobservedServer(GameProcess server, Path directory) {}

    @Override
    public void verifyLoadedMod(String process, String loadedSha256) {
        if (loadedSha256 != null) throw new RunFailure(process + " loaded a mod jar instead of the source sets");
    }
}
