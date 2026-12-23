package cn.miststar.harness;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What failed and the end of every log, without what identifies the machine or its user. */
final class FailureReport {
    private static final int LINES_PER_LOG = 200;

    private FailureReport() {}

    static void write(Path file, Manifest manifest, List<GameProcess> processes) {
        var text = new StringBuilder();
        text.append(manifest.kind()).append(' ').append(manifest.suite()).append(", run ").append(manifest.runId()).append("\n\n");
        manifest.problems().forEach(problem -> text.append("- ").append(problem).append('\n'));
        for (var process : processes) {
            var lines = process.output();
            text.append("\n==== ").append(process.name()).append(", last ").append(LINES_PER_LOG).append(" of ")
                    .append(lines.size()).append(" lines ====\n");
            lines.subList(Math.max(0, lines.size() - LINES_PER_LOG), lines.size()).forEach(line -> text.append(line).append('\n'));
        }
        try {
            Files.writeString(file, sanitize(text.toString()), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new RunFailure("Cannot write the failure report " + file, error);
        }
    }

    private static String sanitize(String text) {
        String clean = text;
        for (var entry : identifying().entrySet()) if (!entry.getKey().isBlank()) clean = clean.replace(entry.getKey(), entry.getValue());
        return clean;
    }

    private static Map<String, String> identifying() {
        var names = new LinkedHashMap<String, String>();
        names.put(System.getProperty("user.home"), "<home>");
        names.put(System.getProperty("user.name"), "<user>");
        try {
            names.put(InetAddress.getLocalHost().getHostName(), "<host>");
        } catch (UnknownHostException nameless) {
            names.put(nameless.getMessage(), "<host>");
        }
        return names;
    }
}
