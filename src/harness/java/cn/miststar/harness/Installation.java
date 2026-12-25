package cn.miststar.harness;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Where the game under test comes from, and the commands that run it. */
interface Installation {
    record Launch(List<String> command, Map<String, String> environment) {}

    Launch server(ServerSpec spec, Path directory, List<String> jvmArguments);

    Launch client(ClientSpec spec, Path directory, List<String> jvmArguments);

    /** Fails if the client that is up did not come up the way it was asked to. */
    void verifyClient(GameProcess client);

    /** As {@link #verifyLoadedMod}, for a server without the observer mod, whose console is the only evidence. */
    void verifyUnobservedServer(GameProcess server, Path directory);

    /** Fails if a running game did not load the mod it is meant to test. @param loadedSha256 null for a source set */
    void verifyLoadedMod(String process, String loadedSha256);
}
