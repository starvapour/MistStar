package cn.miststar.harness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Committed lists at src/harness/resources, one entry per line. Blank lines and lines starting with # are skipped. */
public final class ResourceList {
    private ResourceList() {}

    public static List<String> read(String resource) {
        try (var input = ResourceList.class.getResourceAsStream(resource)) {
            if (input == null) throw new RunFailure("No committed list at src/harness/resources" + resource);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
        } catch (IOException error) {
            throw new RunFailure("Cannot read " + resource, error);
        }
    }
}
