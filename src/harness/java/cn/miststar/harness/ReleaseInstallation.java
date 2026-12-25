package cn.miststar.harness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** An installed NeoForge server and, through HeadlessMC, an installed client, both loading the release jar. */
final class ReleaseInstallation implements Installation {
    private static final String INSTALLER_SHA256 = "6e9da1f350ab34b303ebdec2d446389bd176632d84b61f7ba52eb5a80086c8ff";
    private static final String HEADLESSMC_SHA256 = "1f262b3e2f35569e437635bb958ab766da70e4619530b46f23cbc69dea85c318";
    private static final String FORCED_HEADLESS = "forcing headless mode";
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    /**
     * @param installed holds the installed server and client, which later runs reuse
     * @param assets    the game assets Gradle downloaded, so that HeadlessMC does not download them again
     */
    record Artifacts(Path releaseJar, Path observerJar, Path driverJar, Path installer, Path headlessMc,
            String neoForgeVersion, Path installed, Path assets) {}

    private final Processes processes;
    private final Artifacts artifacts;
    private final Path logs;
    private final String releaseSha256;

    ReleaseInstallation(Processes processes, Artifacts artifacts, Path logs) {
        this.processes = processes;
        this.artifacts = artifacts;
        this.logs = logs;
        try {
            releaseSha256 = Checksum.sha256(artifacts.releaseJar());
        } catch (IOException error) {
            throw new LaunchFailure("Cannot read the release jar", error);
        }
    }

    @Override
    public Launch server(ServerSpec spec, Path directory, List<String> jvmArguments) {
        var argumentFile = Path.of("libraries", "net", "neoforged", "neoforge", artifacts.neoForgeVersion(), "unix_args.txt");
        var installed = installOnce("server", server -> installNeoForge("--install-server", server, server.resolve(argumentFile)));
        try {
            link(directory.resolve("libraries"), installed.resolve("libraries"));
        } catch (IOException error) {
            throw new LaunchFailure("Cannot link the server libraries into " + directory, error);
        }
        copyMods(directory, spec.observed() ? List.of(artifacts.releaseJar(), artifacts.observerJar()) : List.of(artifacts.releaseJar()));
        var command = new ArrayList<String>();
        command.add(JAVA);
        command.addAll(jvmArguments);
        command.addAll(List.of("@" + argumentFile, "--nogui"));
        return new Launch(List.copyOf(command), Map.of());
    }

    @Override
    public Launch client(ClientSpec spec, Path directory, List<String> jvmArguments) {
        var minecraft = artifacts.installed().resolve("client");
        String version = "neoforge-" + artifacts.neoForgeVersion();
        try {
            copyMods(directory, List.of(artifacts.releaseJar(), artifacts.driverJar()));
            var launcher = Checksum.require(artifacts.headlessMc(), HEADLESSMC_SHA256);
            var executable = Files.copy(launcher, directory.resolve("headlessmc"), StandardCopyOption.REPLACE_EXISTING);
            if (!executable.toFile().setExecutable(true)) throw new LaunchFailure("Cannot make HeadlessMC executable");
            var configuration = Files.createDirectories(directory.resolve("headlessmc-files"));
            Files.writeString(configuration.resolve("config.properties"), """
                    hmc.java.versions=%s
                    hmc.java.download=false
                    hmc.files.mc=%s
                    hmc.files.game=%s
                    hmc.files.game-for-each-version=false
                    hmc.jline.enabled=false
                    hmc.updater.enabled=false
                    hmc.launcher.crash-report-watcher=true
                    hmc.xvfb.check=true
                    """.formatted(System.getProperty("java.home"), minecraft, directory));
            var environment = Map.of("HMC_FILES_LOCATION", configuration.toString());
            installOnce("client", client -> {
                Files.writeString(client.resolve("launcher_profiles.json"), "{\"profiles\":{}}");
                link(client.resolve("assets"), artifacts.assets());
                installNeoForge("--install-client", client, client.resolve("versions").resolve(version).resolve(version + ".json"));
                install("client-download", List.of(executable.toString(), "launch", "--dry-run", "--target", "version-file", version), directory, environment);
            });
            return new Launch(List.of(executable.toString(), "launch", "--offline", "--target", "version-file",
                    "--jvm", String.join(" ", jvmArguments), version), environment);
        } catch (IOException error) {
            throw new LaunchFailure("Cannot prepare the client in " + directory, error);
        }
    }

    @Override
    public void verifyClient(GameProcess client) {
        if (client.printed(line -> line.contains(FORCED_HEADLESS)))
            throw new LaunchFailure("HeadlessMC found no Xvfb and replaced the renderer: " + FORCED_HEADLESS);
    }

    @Override
    public void verifyUnobservedServer(GameProcess server, Path directory) {
        var jar = directory.resolve("mods").resolve(artifacts.releaseJar().getFileName());
        if (!server.printed(line -> line.contains("Found mod file \"" + jar.getFileName() + "\"") && line.contains("mods folder locator at " + jar.getParent())))
            throw new RunFailure(server.name() + " did not log that it loaded " + jar);
        try {
            verifyLoadedMod(server.name(), Checksum.sha256(jar));
        } catch (IOException error) {
            throw new LaunchFailure("Cannot read " + jar, error);
        }
    }

    @Override
    public void verifyLoadedMod(String process, String loadedSha256) {
        if (!Objects.equals(releaseSha256, loadedSha256))
            throw new RunFailure(process + " loaded a miststar with SHA-256 " + loadedSha256 + ", the build artifact has " + releaseSha256);
    }

    private static void link(Path link, Path target) throws IOException {
        if (Files.notExists(link)) Files.createSymbolicLink(link, target);
    }

    @FunctionalInterface
    private interface Steps {
        void into(Path directory) throws IOException;
    }

    /** Installs one side once per checkout. Only the end of the last step counts, so an interrupted installation starts over. */
    private Path installOnce(String side, Steps steps) {
        var directory = artifacts.installed().resolve(side);
        var complete = directory.resolve("complete-" + artifacts.neoForgeVersion());
        if (Files.exists(complete)) return directory;
        try {
            Directories.delete(directory);
            Files.createDirectories(directory);
            steps.into(directory);
            Files.createFile(complete);
            return directory;
        } catch (IOException error) {
            throw new LaunchFailure("Cannot install the " + side + " in " + directory, error);
        }
    }

    private void installNeoForge(String option, Path directory, Path result) {
        Checksum.require(artifacts.installer(), INSTALLER_SHA256);
        install("neoforge" + option.substring(1), List.of(JAVA, "-jar", artifacts.installer().toString(), option, directory.toString()),
                directory, Map.of());
        if (Files.notExists(result)) throw new LaunchFailure("The NeoForge installer did not write " + result);
    }

    /** Runs a step that downloads before the start limit begins, so that a slow network does not count as a slow start. */
    private void install(String name, List<String> command, Path directory, Map<String, String> environment) {
        var step = processes.start(name, command, directory, environment, logs.resolve(name + ".log"));
        int code = step.awaitExit(Limits.SUITE);
        if (code != 0) throw new LaunchFailure(name + " exited with code " + code + ", see " + step.log());
    }

    private void copyMods(Path directory, List<Path> jars) {
        try {
            var mods = Files.createDirectories(directory.resolve("mods"));
            for (var jar : jars) {
                var target = mods.resolve(jar.getFileName());
                if (Files.notExists(target)) Files.copy(jar, target);
            }
            verifyLoadedMod("The mods directory " + directory.getFileName(), Checksum.sha256(mods.resolve(artifacts.releaseJar().getFileName())));
        } catch (IOException error) {
            throw new LaunchFailure("Cannot copy the mods into " + directory, error);
        }
    }
}
