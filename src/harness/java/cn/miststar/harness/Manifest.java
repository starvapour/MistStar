package cn.miststar.harness;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a run was expected to execute, what it executed, and every reason it does not count as passed. */
public record Manifest(String runId, String kind, String suite, List<String> expected, List<CaseResult> cases,
        List<String> problems, boolean passed) {

    public enum Outcome { PASSED, FAILED, DISABLED }

    public record CaseResult(String id, Outcome outcome, String detail, long milliseconds) {}

    /** @param runProblems failures of the run itself, which no case reports */
    public static Manifest evaluate(String runId, String kind, String suite, List<String> expected,
            List<CaseResult> cases, List<String> runProblems) {
        var problems = new ArrayList<>(runProblems);
        if (expected.isEmpty()) problems.add("empty suite: the expected list names no case");
        Map<String, Integer> listed = count(expected);
        Map<String, Integer> executed = count(cases.stream().map(CaseResult::id).toList());
        listed.forEach((id, times) -> {
            if (times > 1) problems.add("listed " + times + " times: " + id);
            if (!executed.containsKey(id)) problems.add("missing: " + id);
        });
        executed.forEach((id, times) -> {
            if (times > 1) problems.add("duplicated, ran " + times + " times: " + id);
            if (!listed.containsKey(id)) problems.add("unlisted: " + id);
        });
        for (var result : cases) switch (result.outcome()) {
            case PASSED -> {}
            case FAILED -> problems.add("failed: " + result.id() + ": " + result.detail());
            case DISABLED -> problems.add("disabled: " + result.id());
        }
        return new Manifest(runId, kind, suite, List.copyOf(expected), List.copyOf(cases), List.copyOf(problems),
                problems.isEmpty());
    }

    /** One case ID per line; blank lines and lines starting with # are skipped. */
    static List<String> expectedCases(String kind, String suite) {
        String resource = "/expected/" + kind + "/" + suite + ".txt";
        try (InputStream input = Manifest.class.getResourceAsStream(resource)) {
            if (input == null) throw new RunFailure("No committed list of expected cases at src/harness/resources" + resource);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
        } catch (IOException error) {
            throw new RunFailure("Cannot read " + resource, error);
        }
    }

    void write(Path file) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(this) + "\n");
        } catch (IOException error) {
            throw new RunFailure("Cannot write the manifest " + file, error);
        }
    }

    private static Map<String, Integer> count(List<String> ids) {
        var counts = new LinkedHashMap<String, Integer>();
        ids.forEach(id -> counts.merge(id, 1, Integer::sum));
        return counts;
    }
}
