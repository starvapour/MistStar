package cn.miststar.harness;

import cn.miststar.harness.Manifest.CaseResult;
import cn.miststar.harness.Manifest.Outcome;
import java.util.List;
import java.util.Set;

/** The rules a run is judged by. */
public final class ManifestTest {
    private ManifestTest() {}

    /** A kind of problem and the case it is about, which the manifest writes as "kind and more: ID: detail". */
    private record Problem(String kind, String id) {
        boolean isNamedBy(String text) {
            var fields = text.split(": ", 3);
            return fields[0].startsWith(kind) && (id.isEmpty() || fields[1].equals(id));
        }
    }

    public static void main(String[] arguments) {
        judge("complete run", List.of("core.a", "core.b"), List.of(passed("core.b"), passed("core.a")), Set.of());
        judge("empty suite", List.of(), List.of(), Set.of(new Problem("empty", "")));
        judge("missing case, same count", List.of("core.a", "core.b"), List.of(passed("core.a"), passed("core.c")), Set.of(new Problem("missing", "core.b"), new Problem("unlisted", "core.c")));
        judge("duplicated case", List.of("core.a"), List.of(passed("core.a"), passed("core.a")), Set.of(new Problem("duplicated", "core.a")));
        judge("case listed twice", List.of("core.a", "core.a"), List.of(passed("core.a")), Set.of(new Problem("listed", "core.a")));
        judge("failed case", List.of("core.a"), List.of(new CaseResult("core.a", Outcome.FAILED, "why", 0)), Set.of(new Problem("failed", "core.a")));
        judge("disabled case", List.of("core.a"), List.of(new CaseResult("core.a", Outcome.DISABLED, "", 0)), Set.of(new Problem("disabled", "core.a")));
        var broken = Manifest.evaluate("run", "kind", "suite", List.of("a"), List.of(passed("a")), List.of("server died"));
        Check.that(!broken.passed(), "a run problem must fail the manifest");
        System.out.println("Manifest rules OK");
    }

    private static CaseResult passed(String id) {
        return new CaseResult(id, Outcome.PASSED, "", 0);
    }

    private static void judge(String what, List<String> expected, List<CaseResult> cases, Set<Problem> problems) {
        var manifest = Manifest.evaluate("run", "kind", "suite", expected, cases, List.of());
        Check.equal(problems.size(), manifest.problems().size(), what + ", number of problems in " + manifest.problems());
        for (var problem : problems)
            Check.that(manifest.problems().stream().anyMatch(problem::isNamedBy), what + ": no " + problem + " in " + manifest.problems());
        Check.equal(problems.isEmpty(), manifest.passed(), what + " passes");
    }
}
