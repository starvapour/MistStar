package cn.miststar.harness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A process with everything it starts, which are the living process and its descendants. On Linux, where a launcher
 * stands between the harness and the game, they are also recognized by an environment variable every one of them
 * inherits, so that none is lost when its parent dies.
 */
final class ProcessTree {
    /** The environment variable that holds the mark of the tree. */
    static final String MARK = "MISTSTAR_HARNESS_PROCESS";
    private static final Path PROC = Path.of("/proc");
    private static final boolean ON_LINUX = System.getProperty("os.name").equals("Linux");
    private static final Optional<Instant> OWN_START = ProcessHandle.current().info().startInstant();

    private enum Membership { YES, NO, UNKNOWN }

    private final Optional<ProcessHandle> root;
    private final String entry;
    private final Set<ProcessHandle> killed = new HashSet<>();

    /**
     * @param root unknown for a process that was about to start; its tree can then only be found on Linux
     * @param mark the value of {@link #MARK} the process is started with, unlike that of any other
     */
    ProcessTree(Optional<ProcessHandle> root, String mark) {
        this.root = root;
        this.entry = MARK + "=" + mark;
    }

    /** Kills whatever is left, including what is started meanwhile, without waiting until it is gone. */
    synchronized void kill() {
        for (var found = notYetKilled(); !found.isEmpty(); found = notYetKilled()) {
            found.forEach(ProcessHandle::destroyForcibly);
            killed.addAll(found);
        }
    }

    /** What runs now. */
    synchronized List<ProcessHandle> running() {
        return members();
    }

    /**
     * What is not known to be gone after {@link #kill()}, which on Linux includes a living process that is young enough
     * to belong here and does not reveal whether it does. A dead process nobody has collected yet does not count there.
     */
    synchronized List<ProcessHandle> survivors() {
        if (!ON_LINUX) return killed.stream().filter(ProcessHandle::isAlive).toList();
        return Stream.concat(family(), ProcessHandle.allProcesses().filter(process -> membership(process) != Membership.NO)).distinct().toList();
    }

    private List<ProcessHandle> notYetKilled() {
        return members().stream().filter(member -> !killed.contains(member)).toList();
    }

    private List<ProcessHandle> members() {
        if (!ON_LINUX) return family().toList();
        return Stream.concat(family(), ProcessHandle.allProcesses().filter(process -> membership(process) == Membership.YES)).distinct().toList();
    }

    private Stream<ProcessHandle> family() {
        return root.stream().filter(ProcessHandle::isAlive)
                .flatMap(process -> Stream.concat(Stream.of(process), process.descendants())).filter(ProcessHandle::isAlive);
    }

    private Membership membership(ProcessHandle process) {
        var files = PROC.resolve(Long.toString(process.pid()));
        try {
            var environment = new String(Files.readAllBytes(files.resolve("environ")), StandardCharsets.UTF_8);
            return List.of(environment.split("\0")).contains(entry) ? Membership.YES : Membership.NO;
        } catch (IOException unreadable) {
            if (isDeadOrForeign(files) || isOlderThanThisProcess(process)) return Membership.NO;
            return killed.contains(process) ? Membership.YES : Membership.UNKNOWN;
        }
    }

    /** Both the harness and its reaper run before any tree does, so whatever is older than either is in no tree. */
    private static boolean isOlderThanThisProcess(ProcessHandle process) {
        return process.info().startInstant().flatMap(start -> OWN_START.map(start::isBefore)).orElse(false);
    }

    /** Whether the process has ended, collected by its parent or not, or belongs to another user. */
    private static boolean isDeadOrForeign(Path files) {
        try {
            String status = Files.readString(files.resolve("stat"), StandardCharsets.ISO_8859_1);
            char state = status.charAt(status.lastIndexOf(')') + 2);
            return state == 'Z' || state == 'X' || !Files.getOwner(files).equals(Files.getOwner(PROC.resolve("self")));
        } catch (IOException gone) {
            return true;
        }
    }
}
