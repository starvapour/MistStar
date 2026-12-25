package cn.miststar.harness;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The {@code --name=value} arguments Gradle passes to the harness. */
record Settings(Map<String, String> values) {
    static Settings parse(List<String> arguments) {
        var values = new HashMap<String, String>();
        for (String argument : arguments) {
            int equals = argument.indexOf('=');
            if (!argument.startsWith("--") || equals < 0) throw new IllegalArgumentException("Not --name=value: " + argument);
            values.put(argument.substring(2, equals), argument.substring(equals + 1));
        }
        return new Settings(Map.copyOf(values));
    }

    String text(String name) {
        String value = values.get(name);
        if (value == null) throw new IllegalArgumentException("Missing --" + name);
        return value;
    }

    Path path(String name) {
        return Path.of(text(name));
    }

    Path results() {
        return path("results");
    }

    Path lockDirectory() {
        return path("lock-directory");
    }

    String serverHeap() {
        return text("server-heap");
    }

    String clientHeap() {
        return text("client-heap");
    }

    Path vanillaClient() {
        return path("vanilla-client");
    }

    int times() {
        String times = text("times");
        try {
            int rounds = Integer.parseInt(times);
            if (rounds >= 1) return rounds;
        } catch (NumberFormatException notANumber) {
            throw new IllegalArgumentException("--times is a whole number, not " + times, notANumber);
        }
        throw new IllegalArgumentException("--times must be at least 1, not " + times);
    }

    boolean release() {
        return switch (text("install")) {
            case "development" -> false;
            case "release" -> true;
            default -> throw new IllegalArgumentException("--install is development or release, not " + text("install"));
        };
    }
}
