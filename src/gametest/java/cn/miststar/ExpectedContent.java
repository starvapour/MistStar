package cn.miststar;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Committed lists of what the mod is expected to contain, at src/gametest/resources/expected. */
final class ExpectedContent {
    private ExpectedContent() {}

    static List<String> list(String name) {
        String resource = "/expected/" + name + ".txt";
        try (var input = ExpectedContent.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("No list " + resource);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.isBlank()).toList();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
