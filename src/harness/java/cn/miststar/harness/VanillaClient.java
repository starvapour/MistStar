package cn.miststar.harness;

import cn.miststar.harness.agent.GameAgent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/** Minecraft Console Client, which speaks the vanilla protocol only. */
final class VanillaClient {
    private static final String MAC_SHA256 = "7d8fceaa46821a8ef6dbd097689306a1b0ffdb3c8fcf68cb2dfc222ac2dd27c4";
    private static final String LINUX_SHA256 = "a60a5a63813c9e5b4f0f86e275a5e7162d7ff091f66e2281e013af444477b9cb";
    static final String USERNAME = "VanillaTester";
    private static final boolean ON_MAC = System.getProperty("os.name").startsWith("Mac");

    @FunctionalInterface
    interface Launcher {
        GameProcess launch(List<String> command, Map<String, String> environment, Path directory);
    }

    private final Path binary;

    VanillaClient(Path binary) {
        this.binary = binary;
    }

    List<String> join(Launcher launcher, Path directory, int port) {
        Checksum.require(binary, ON_MAC ? MAC_SHA256 : LINUX_SHA256);
        try {
            var executable = Files.copy(binary, directory.resolve("minecraft-console-client"), StandardCopyOption.REPLACE_EXISTING);
            if (!executable.toFile().setExecutable(true)) throw new LaunchFailure("Cannot make the console client executable");
            var configuration = directory.resolve("client.ini");
            Files.writeString(configuration, """
                    [Main.Advanced]
                    Language = "en_us"
                    MinecraftVersion = "1.21.1"
                    LoadResourcePackTranslations = false
                    EnableSentry = false
                    ExitOnFailure = true
                    """);
            // Its update check cannot be switched off, so every outbound request goes to a closed port.
            String nowhere = "http://" + GameAgent.HOST + ":9";
            var process = launcher.launch(
                    List.of(executable.toString(), configuration.toString(), USERNAME, "-", GameAgent.HOST + ":" + port, "BasicIO-NoColor"),
                    Map.of("HTTP_PROXY", nowhere, "HTTPS_PROXY", nowhere, "ALL_PROXY", nowhere,
                            "http_proxy", nowhere, "https_proxy", nowhere, "all_proxy", nowhere), directory);
            process.awaitExit(Limits.START);
            return process.output();
        } catch (IOException error) {
            throw new LaunchFailure("Cannot prepare the console client", error);
        }
    }
}
