package cn.miststar.harness;

import java.util.HashMap;
import java.util.Map;

/**
 * @param name        names the process, its log and its world directory within the run
 * @param observed    whether the observer mod is loaded; without it only the console is available
 * @param adminFeather whether {@code enableAdminFeather} is switched on; when off, no config file is written at all
 * @param development runs from the source sets even where the release jar is used, to match a client with its own username
 * @param properties  entries of server.properties beyond those every test server has, such as level-type
 */
public record ServerSpec(String name, boolean observed, boolean adminFeather, boolean development, Map<String, String> properties) {
    public static ServerSpec named(String name) {
        return new ServerSpec(name, true, false, false, Map.of());
    }

    public ServerSpec withoutObserver() {
        return new ServerSpec(name, false, adminFeather, development, properties);
    }

    public ServerSpec withAdminFeather() {
        return new ServerSpec(name, observed, true, development, properties);
    }

    public ServerSpec inDevelopment() {
        return new ServerSpec(name, observed, adminFeather, true, properties);
    }

    public ServerSpec withProperty(String key, String value) {
        var extended = new HashMap<>(properties);
        extended.put(key, value);
        return new ServerSpec(name, observed, adminFeather, development, Map.copyOf(extended));
    }
}
