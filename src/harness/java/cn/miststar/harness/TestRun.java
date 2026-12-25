package cn.miststar.harness;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** One run: an ID and a directory of its own, and a manifest for every kind of test it executes. */
final class TestRun {
    /** The JVM itself exits with 1 when the harness crashes. */
    enum Result {
        PASSED(0), TESTS_FAILED(2), LAUNCH_FAILED(3), RUN_FAILED(4);

        final int exitCode;

        Result(int exitCode) {
            this.exitCode = exitCode;
        }

        Result worse(Result other) {
            return compareTo(other) >= 0 ? this : other;
        }
    }

    private static final String GAME_TESTS = "gametest";
    private static final String CONNECTION = "connection";

    private final Settings settings;
    private final String id;
    private final Path directory;

    TestRun(Settings settings) {
        this.settings = settings;
        this.id = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC).format(Instant.now()) + "-"
                + HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextInt());
        this.directory = settings.results().resolve(id);
    }

    String id() {
        return id;
    }

    /** Runs every GameTest and compares it with the lists of all suites together. */
    Result gameTests() {
        var expected = Suites.regular().stream().flatMap(suite -> Manifest.expectedCases(GAME_TESTS, suite.name()).stream()).toList();
        var run = directory.resolve(GAME_TESTS);
        var resultFile = run.resolve("results.jsonl");
        var cases = new CopyOnWriteArrayList<Manifest.CaseResult>();
        return execute(GAME_TESTS, "all", run, expected, cases, processes -> {
            var game = createDirectories(run.resolve("games").resolve("server"));
            var launch = new DevelopmentInstallation(settings.path("launches")).gameTestServer(
                    List.of("-Xmx" + settings.serverHeap(), "-Dmiststar.gametest.results=" + resultFile));
            var server = processes.start("gametest-server", launch.command(), game, launch.environment(), run.resolve("logs/gametest-server.log"));
            try {
                server.awaitLine("the start of the tests", line -> line.contains("Started game test server"), Limits.START);
            } catch (RunFailure failure) {
                throw new LaunchFailure(failure.getMessage(), failure);
            }
            RunFailure abnormal = null;
            try {
                awaitEnd(server);
            } catch (RunFailure failure) {
                abnormal = failure;
            }
            try {
                cases.addAll(read(resultFile));
            } catch (RunFailure unreadable) {
                if (abnormal == null) throw unreadable;
                abnormal.addSuppressed(unreadable);
            }
            if (abnormal != null) throw abnormal;
        });
    }

    /** The server stops by itself once the tests are complete, and then has as long as any other server. */
    private static void awaitEnd(GameProcess server) {
        server.awaitLine("the end of the tests", line -> line.contains(" GAME TESTS COMPLETE IN "), Limits.SUITE);
        int code = server.awaitExit(Limits.STOP);
        GameServer.requireNoCrash(server);
        if (code != failedRequired(server) || !server.printed(line -> line.contains("]: Game test server shutting down")))
            throw new RunFailure("The GameTest server did not end normally, but with code " + code);
    }

    /** The number of failed required tests the server logged, which is its exit code when it ends normally. */
    private static int failedRequired(GameProcess server) {
        return server.output().stream().filter(line -> line.contains(" required tests failed")).findFirst().map(line -> {
            String before = line.substring(0, line.indexOf(" required tests failed"));
            return Integer.parseInt(before.substring(before.lastIndexOf(' ') + 1)) & 0xff;
        }).orElse(0);
    }

    Result connection(Suite suite) {
        var expected = Manifest.expectedCases(CONNECTION, suite.name());
        var run = directory.resolve(CONNECTION + "-" + suite.name());
        String holder = "run " + id + ", suite " + suite.name() + ", process " + ProcessHandle.current().pid() + ", in " + run;
        ClientLock lock;
        try {
            lock = ClientLock.acquire(settings.lockDirectory(), holder, Limits.CLIENT_LOCK);
        } catch (RunFailure failure) {
            return conclude(Manifest.evaluate(id, CONNECTION, suite.name(), expected, List.of(), List.of("run failure: " + failure.getMessage())),
                    run, List.of(), Result.RUN_FAILED);
        }
        try (lock) {
            var cases = new CopyOnWriteArrayList<Manifest.CaseResult>();
            return execute(CONNECTION, suite.name(), run, expected, cases, processes -> {
                try (var control = new ControlServer()) {
                    var development = new DevelopmentInstallation(settings.path("launches"));
                    var installation = settings.release() ? release(processes, run.resolve("logs")) : development;
                    suite.run(new Stage(suite.name(), new Stage.Setup(run, installation, development, processes, control, settings), cases));
                }
            });
        }
    }

    private Installation release(Processes processes, Path logs) {
        return new ReleaseInstallation(processes, new ReleaseInstallation.Artifacts(settings.path("release-jar"),
                settings.path("observer-jar"), settings.path("driver-jar"), settings.path("installer"),
                settings.path("headlessmc"), settings.text("neoforge-version"), settings.path("installed"),
                settings.path("assets")), logs);
    }

    private Result execute(String kind, String suite, Path run, List<String> expected, List<Manifest.CaseResult> cases, Consumer<Processes> body) {
        System.out.println("Run " + id + ": " + kind + " " + suite);
        createDirectories(run);
        var problems = new ArrayList<String>();
        var result = Result.PASSED;
        var processes = new Processes();
        try {
            runInTime(processes, () -> body.accept(processes));
        } catch (LaunchFailure failure) {
            problems.add("launch failure: " + failure.getMessage());
            result = Result.LAUNCH_FAILED;
        } catch (RunFailure failure) {
            problems.add("run failure: " + failure.getMessage());
            result = Result.RUN_FAILED;
        } catch (RuntimeException | Error failure) {
            problems.add("outside any case: " + failure);
            result = Result.RUN_FAILED;
        }
        processes.aborted().ifPresent(problems::add);
        var leftRunning = processes.all().stream().filter(GameProcess::anyRunning).map(GameProcess::name).toList();
        if (result == Result.PASSED && !leftRunning.isEmpty()) {
            problems.add("left running by the suite: " + String.join(", ", leftRunning));
            result = Result.RUN_FAILED;
        }
        try {
            processes.close();
        } catch (RunFailure failure) {
            problems.add("cleanup failure: " + failure.getMessage());
            result = Result.RUN_FAILED;
        }
        return conclude(Manifest.evaluate(id, kind, suite, expected, cases, problems), run, processes.all(), result);
    }

    /** Writes what is kept of a run. @param result how the run itself ended, whatever its cases did */
    private static Result conclude(Manifest manifest, Path run, List<GameProcess> processes, Result result) {
        String what = manifest.kind() + " " + manifest.suite();
        manifest.write(run.resolve("manifest.json"));
        if (manifest.passed()) {
            deleteGames(run.resolve("games"));
            System.out.println("PASSED " + what + ": " + manifest.cases().size() + " cases");
            return Result.PASSED;
        }
        var report = run.resolve("failure-report.txt");
        FailureReport.write(report, manifest, processes);
        System.err.println("FAILED " + what + ", see " + report);
        manifest.problems().forEach(problem -> System.err.println("  " + problem));
        return result.worse(Result.TESTS_FAILED);
    }

    /**
     * Runs the body on a thread of its own. When the time is up, its processes are killed, which ends whatever waits on
     * them, and a body that does not return even then is left behind on its daemon thread.
     */
    private static void runInTime(Processes processes, Runnable body) {
        var task = new FutureTask<Void>(body, null);
        Thread.ofPlatform().daemon().name("suite").start(task);
        try {
            try {
                task.get(Limits.SUITE.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException late) {
                processes.abort("out of time, the limit is " + Limits.SUITE.toMinutes() + " minutes");
                task.get(Limits.STOP.toMillis(), TimeUnit.MILLISECONDS);
            }
        } catch (TimeoutException stuck) {
            throw new RunFailure("the suite did not return after its processes were killed", stuck);
        } catch (InterruptedException interrupted) {
            throw new RunFailure("Interrupted while the suite was running", interrupted);
        } catch (ExecutionException failure) {
            switch (failure.getCause()) {
                case RuntimeException cause -> throw cause;
                case Error cause -> throw cause;
                default -> throw new IllegalStateException(failure.getCause());
            }
        }
    }

    private static List<Manifest.CaseResult> read(Path resultFile) {
        try (Stream<String> lines = Files.lines(resultFile)) {
            var gson = new Gson();
            return lines.map(line -> gson.fromJson(line, Manifest.CaseResult.class)).toList();
        } catch (IOException | JsonParseException error) {
            throw new RunFailure("Cannot read the GameTest results " + resultFile, error);
        }
    }

    private static Path createDirectories(Path path) {
        try {
            return Files.createDirectories(path);
        } catch (IOException error) {
            throw new RunFailure("Cannot create " + path, error);
        }
    }

    /** Removes worlds and game directories of a passed run; links into the installed server are not followed. */
    private static void deleteGames(Path root) {
        try {
            Directories.delete(root);
        } catch (IOException error) {
            throw new RunFailure("Cannot delete " + root, error);
        }
    }
}
