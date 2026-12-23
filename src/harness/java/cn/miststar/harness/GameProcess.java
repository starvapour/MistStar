package cn.miststar.harness;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** One child process whose output is logged and kept for {@link #awaitLine}. */
final class GameProcess {
    private static final Duration OUTPUT_END = Duration.ofSeconds(5);

    private final String name;
    private final Process process;
    private final ProcessTree tree;
    private final PrintWriter input;
    private final Path log;
    private final List<String> lines = new ArrayList<>();
    private final Thread pump;
    private volatile IOException outputFailure;

    GameProcess(String name, Process process, ProcessTree tree, Path log) {
        this.name = name;
        this.process = process;
        this.tree = tree;
        this.log = log;
        this.input = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
        this.pump = new Thread(this::pump, name + "-output");
        pump.setDaemon(true);
        pump.start();
    }

    String name() {
        return name;
    }

    Path log() {
        return log;
    }

    long pid() {
        return process.pid();
    }

    boolean alive() {
        return process.isAlive();
    }

    void sendLine(String line) {
        input.println(line);
        if (input.checkError()) throw new RunFailure(name + " took no more input: it " + exit());
    }

    /** The first line matching the condition, from the start of the output. */
    String awaitLine(String what, Predicate<String> condition, Duration limit) {
        var deadline = Instant.now().plus(limit);
        int next = 0;
        synchronized (lines) {
            while (true) {
                if (Instant.now().isAfter(deadline))
                    throw new RunFailure(name + ": no " + what + " within " + limit.toSeconds() + " s");
                for (; next < lines.size(); next++) if (condition.test(lines.get(next))) return lines.get(next);
                if (!pump.isAlive()) {
                    requireOutput();
                    throw new RunFailure(name + " " + exit() + " before " + what);
                }
                try {
                    lines.wait(200);
                } catch (InterruptedException interrupted) {
                    throw new RunFailure("Interrupted while waiting for " + what, interrupted);
                }
            }
        }
    }

    boolean printed(Predicate<String> condition) {
        synchronized (lines) {
            return lines.stream().anyMatch(condition);
        }
    }

    List<String> output() {
        synchronized (lines) {
            return List.copyOf(lines);
        }
    }

    String exit() {
        return process.isAlive() ? "is still running" : "exited with code " + process.exitValue();
    }

    int awaitExit(Duration limit) {
        return awaitExit(Instant.now().plus(limit), limit);
    }

    private int awaitExit(Instant deadline, Duration limit) {
        try {
            if (!process.waitFor(Duration.between(Instant.now(), deadline).toMillis(), TimeUnit.MILLISECONDS)) {
                kill();
                throw new RunFailure(name + " did not stop within " + limit.toSeconds() + " s and was killed");
            }
            pump.join(OUTPUT_END);
            if (pump.isAlive()) throw new RunFailure("The output of " + name + " did not end within " + OUTPUT_END.toSeconds() + " s of its exit");
            requireOutput();
            return process.exitValue();
        } catch (InterruptedException interrupted) {
            throw new RunFailure("Interrupted while " + name + " was stopping", interrupted);
        }
    }

    /**
     * Asks the process to stop and waits for its exit, both within {@link Limits#STOP}. A process that does not
     * stop in that time is killed.
     *
     * @param request asks for the stop, by the deadline it is given
     */
    void stop(Consumer<Instant> request) {
        var deadline = Instant.now().plus(Limits.STOP);
        try {
            request.accept(deadline);
            int code = awaitExit(deadline, Limits.STOP);
            if (code != 0) throw new RunFailure(name + " exited with code " + code + " instead of stopping cleanly");
        } catch (RuntimeException | AssertionError failure) {
            kill();
            throw failure;
        }
    }

    /** Kills the process and everything it started, without waiting for their end. */
    void kill() {
        tree.kill();
    }

    /** Whether it or anything it started still runs. */
    boolean anyRunning() {
        return !tree.running().isEmpty();
    }

    /** What is not known to be gone after {@link #kill()}. */
    List<ProcessHandle> survivors() {
        return tree.survivors();
    }

    /** Fails if the output was not read and logged to its end, since checks of it would then prove nothing. */
    private void requireOutput() {
        if (outputFailure != null) throw new RunFailure("Lost the output of " + name + ": " + outputFailure, outputFailure);
    }

    private void pump() {
        try (var output = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                var file = Files.newBufferedWriter(log)) {
            for (String line = output.readLine(); line != null; line = output.readLine()) {
                file.write(line);
                file.newLine();
                file.flush();
                synchronized (lines) {
                    lines.add(line);
                    lines.notifyAll();
                }
            }
        } catch (IOException error) {
            outputFailure = error;
            synchronized (lines) {
                lines.add("Lost the output of " + name + ": " + error);
                lines.notifyAll();
            }
        }
    }
}
