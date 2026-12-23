package cn.miststar.harness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Every process of one run. Once closed it starts nothing more, and nothing it started is left. */
final class Processes implements AutoCloseable {
    private final Reaper reaper = Reaper.start();
    private final List<GameProcess> started = new ArrayList<>();
    private String closedBecause;

    synchronized GameProcess start(String name, List<String> command, Path directory, Map<String, String> environment, Path log) {
        if (closedBecause != null) throw new RunFailure("Cannot start " + name + ": " + closedBecause);
        try {
            Files.createDirectories(directory);
            Files.createDirectories(log.getParent());
            var builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true);
            builder.environment().putAll(environment);
            String mark = UUID.randomUUID().toString();
            builder.environment().put(ProcessTree.MARK, mark);
            reaper.expect(mark);
            var process = builder.start();
            var game = new GameProcess(name, process, new ProcessTree(ProcessHandle.of(process.pid()), mark), log);
            started.add(game);
            reaper.watch(mark, process.pid());
            return game;
        } catch (IOException error) {
            throw new LaunchFailure("Cannot launch " + name, error);
        }
    }

    synchronized List<GameProcess> all() {
        return List.copyOf(started);
    }

    /** Kills what is running and refuses new processes, so that whatever waits on one fails. */
    synchronized void abort(String reason) {
        if (closedBecause == null) closedBecause = reason;
        started.forEach(GameProcess::kill);
    }

    /** Why the run was cut short, if it was. */
    synchronized Optional<String> aborted() {
        return Optional.ofNullable(closedBecause);
    }

    /** Kills what is left and fails if any of it is still there after {@link Limits#STOP}. */
    @Override
    public void close() {
        try (reaper) {
            abort("the run is over");
            awaitEnd();
        }
    }

    private void awaitEnd() {
        var deadline = Instant.now().plus(Limits.STOP);
        try {
            for (var left = survivors(); !left.isEmpty(); left = survivors()) {
                if (Instant.now().isAfter(deadline)) throw new RunFailure("Not known to be gone after being killed: " + left);
                Thread.sleep(100);
                all().forEach(GameProcess::kill);
            }
        } catch (InterruptedException interrupted) {
            throw new RunFailure("Interrupted while waiting for the killed processes", interrupted);
        }
    }

    private String survivors() {
        return all().stream().filter(process -> !process.survivors().isEmpty())
                .map(process -> process.name() + " " + process.survivors()).collect(Collectors.joining(", "));
    }
}
