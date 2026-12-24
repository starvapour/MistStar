package cn.miststar;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Rotation;

/** What the GameTests of the content suite share. */
final class ContentCases {
    private static final int MAX_LISTED = 40;

    private ContentCases() {}

    static TestFunction of(String name, Consumer<GameTestHelper> body) {
        return of(name, 100, body);
    }

    static TestFunction of(String name, int ticks, Consumer<GameTestHelper> body) {
        return new TestFunction("content", "content." + name, "miststar:gametest/empty", Rotation.NONE, ticks, 0, true, body);
    }

    /** A sweep goes on after a problem. Its failure counts all of them and lists the first {@value #MAX_LISTED}. */
    static TestFunction sweep(String name, Sweep sweep) {
        return of(name, helper -> {
            var problems = new ArrayList<String>();
            sweep.run(helper, problems);
            requireNone(problems);
            helper.succeed();
        });
    }

    @FunctionalInterface
    interface Sweep {
        void run(GameTestHelper helper, List<String> problems);
    }

    static void requireNone(List<String> problems) {
        if (problems.isEmpty()) return;
        var listed = problems.subList(0, Math.min(MAX_LISTED, problems.size()));
        throw new GameTestAssertException(problems.size() + " problems: " + String.join("; ", listed));
    }

    static void compare(String what, Collection<String> expected, Collection<String> actual, List<String> problems) {
        var missing = new TreeSet<>(expected);
        missing.removeAll(actual);
        var unlisted = new TreeSet<>(actual);
        unlisted.removeAll(expected);
        missing.forEach(id -> problems.add(what + " missing: " + id));
        unlisted.forEach(id -> problems.add(what + " unlisted: " + id));
    }
}
