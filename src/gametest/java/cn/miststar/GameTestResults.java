package cn.miststar;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GlobalTestReporter;
import net.minecraft.gametest.framework.LogTestReporter;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** Writes one JSON line per finished test for the harness, and names registered tests that did not run. */
final class GameTestResults extends LogTestReporter {
    private static final Gson GSON = new Gson();

    private final Path file;
    private final Set<String> finished = new HashSet<>();

    private GameTestResults(Path file) throws IOException {
        this.file = file;
        Files.createFile(file);
    }

    @EventBusSubscriber(modid = "miststar")
    static final class Installer {
        @SubscribeEvent
        public static void install(ServerAboutToStartEvent event) throws IOException {
            String file = System.getProperty("miststar.gametest.results");
            if (file != null) GlobalTestReporter.replaceWith(new GameTestResults(Path.of(file)));
        }
    }

    @Override
    public void onTestSuccess(GameTestInfo test) {
        super.onTestSuccess(test);
        if (test.isFlaky()) write(test.getTestName(), "FAILED", "allows " + test.maxAttempts() + " attempts, so a pass may hide a failure", test.getRunTime());
        else write(test.getTestName(), "PASSED", "", test.getRunTime());
    }

    @Override
    public void onTestFailed(GameTestInfo test) {
        super.onTestFailed(test);
        write(test.getTestName(), "FAILED", String.valueOf(test.getError()), test.getRunTime());
    }

    @Override
    public void finish() {
        super.finish();
        for (var test : GameTestRegistry.getAllTestFunctions())
            if (!finished.contains(test.testName())) write(test.testName(), "DISABLED", "", 0);
    }

    private void write(String id, String outcome, String detail, long milliseconds) {
        finished.add(id);
        var line = new JsonObject();
        line.addProperty("id", id);
        line.addProperty("outcome", outcome);
        line.addProperty("detail", detail);
        line.addProperty("milliseconds", milliseconds);
        try {
            Files.writeString(file, GSON.toJson(line) + "\n", StandardOpenOption.APPEND);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
