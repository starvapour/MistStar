package cn.miststar.harness;

import cn.miststar.harness.suite.ContentSuite;
import cn.miststar.harness.suite.CoreSuite;
import cn.miststar.harness.suite.CreaturesSuite;
import cn.miststar.harness.suite.FaultSuite;
import cn.miststar.harness.suite.GearSuite;
import cn.miststar.harness.suite.ProgressSuite;
import cn.miststar.harness.suite.TravelSuite;
import java.util.List;
import java.util.stream.Stream;

/** Every suite by name. A new suite is added to {@link #regular()}. */
final class Suites {
    private Suites() {}

    /** The suites that make up {@code all}. */
    static List<Suite> regular() {
        return List.of(new CoreSuite(), new ContentSuite(), new TravelSuite(), new CreaturesSuite(), new ProgressSuite(), new GearSuite());
    }

    static List<Suite> named(String name) {
        if (name.equals("all")) return regular();
        var known = Stream.concat(regular().stream(), FaultSuite.all().stream()).toList();
        return List.of(known.stream().filter(suite -> suite.name().equals(name)).findFirst().orElseThrow(() ->
                new IllegalArgumentException("No suite named " + name + "; there are all, " + String.join(", ", known.stream().map(Suite::name).toList()))));
    }
}
