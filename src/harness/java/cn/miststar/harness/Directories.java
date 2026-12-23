package cn.miststar.harness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

final class Directories {
    private Directories() {}

    /** Deletes a directory with its content, if it exists. Links are removed, not followed. */
    static void delete(Path root) throws IOException {
        if (Files.notExists(root)) return;
        try (Stream<Path> paths = Files.walk(root)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }
}
