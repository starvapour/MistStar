package cn.miststar.harness;

import cn.miststar.harness.TestRun.Result;
import java.util.List;
import java.util.function.Supplier;

/** The process behind the Gradle tasks gameTest, connectionTest and repeatTests. */
public final class Main {
    private static final int INVALID_OPTION = 5;

    private Main() {}

    /** Options are checked before anything starts, and a wrong one is not reported as a failed test. */
    public static void main(String[] arguments) {
        Supplier<Result> task;
        try {
            task = task(Settings.parse(List.of(arguments)));
        } catch (IllegalArgumentException invalid) {
            System.err.println("Invalid option: " + invalid.getMessage());
            System.exit(INVALID_OPTION);
            return;
        }
        try {
            System.exit(task.get().exitCode);
        } catch (RunFailure failure) {
            System.err.println("FAILED: " + failure.getMessage());
            System.exit(Result.RUN_FAILED.exitCode);
        }
    }

    private static Supplier<Result> task(Settings settings) {
        String task = settings.text("task");
        if (task.equals("gameTest")) return () -> new TestRun(settings).gameTests();
        settings.release();
        var suites = Suites.named(settings.text("suite"));
        return switch (task) {
            case "connectionTest" -> () -> connection(new TestRun(settings), suites);
            case "repeatTests" -> {
                int times = settings.times();
                yield () -> repeat(settings, suites, times);
            }
            default -> throw new IllegalArgumentException("Unknown task " + task);
        };
    }

    private static Result connection(TestRun run, List<Suite> suites) {
        var result = Result.PASSED;
        for (var suite : suites) result = result.worse(run.connection(suite));
        return result;
    }

    /** Every round is a run of its own; the first failed one ends the series. */
    private static Result repeat(Settings settings, List<Suite> suites, int times) {
        for (int round = 1; round <= times; round++) {
            var run = new TestRun(settings);
            System.out.println("Round " + round + " of " + times + ": " + run.id());
            var result = run.gameTests().worse(connection(run, suites));
            if (result != Result.PASSED) return result;
        }
        return Result.PASSED;
    }
}
