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

    private final Path launches;

    DevelopmentInstallation(Path launches) {
        this.launches = launches;
    }

    @Override
    public Launch server(ServerSpec spec, Path directory, List<String> jvmArguments) {
        return launch(spec.observed() ? "observedServer" : "server", jvmArguments, List.of());
    }

    @Override
    public Launch client(ClientSpec spec, Path directory, List<String> jvmArguments) {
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
    public void verifyClient(GameProcess client) {}

    @Override
    public void verifyUnobservedServer(GameProcess server, Path directory) {}

    @Override
    public void verifyLoadedMod(String process, String loadedSha256) {
        if (loadedSha256 != null) throw new RunFailure(process + " loaded a mod jar instead of the source sets");
    }
}
