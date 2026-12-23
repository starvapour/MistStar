package cn.miststar.harness;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/**
 * A separate process that outlives the harness just long enough to kill what it left behind. It
 * learns the mark of each process before the start and its ID afterwards on standard input, whose end means the
 * harness is gone, however it died.
 */
final class Reaper implements AutoCloseable {
    private final Process process;
    private final PrintWriter input;

    private Reaper(Process process) {
        this.process = process;
        this.input = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
    }

    static Reaper start() {
        try {
            return new Reaper(new ProcessBuilder(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-Xmx16m", "-cp", System.getProperty("java.class.path"), Reaper.class.getName()))
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.INHERIT).start());
        } catch (IOException error) {
            throw new RunFailure("Cannot start the process reaper", error);
        }
    }

    /** Announces a process that is about to start. */
    void expect(String mark) {
        send(mark);
    }

    /** Adds the ID of an expected process that has started. */
    void watch(String mark, long pid) {
        send(mark + " " + pid);
    }

    private void send(String line) {
        input.println(line);
        if (input.checkError()) throw new RunFailure("The process reaper is gone");
    }

    @Override
    public void close() {
        input.close();
        int code = process.onExit().join().exitValue();
        if (code != 0) throw new RunFailure("The process reaper failed with code " + code + ", see its error output");
    }

    public static void main(String[] arguments) throws IOException {
        var watched = new LinkedHashMap<String, Optional<ProcessHandle>>();
        try (var lines = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                var words = line.split(" ");
                watched.put(words[0], words.length == 1 ? Optional.empty() : ProcessHandle.of(Long.parseLong(words[1])));
            }
        }
        watched.forEach((mark, root) -> new ProcessTree(root, mark).kill());
    }
}
