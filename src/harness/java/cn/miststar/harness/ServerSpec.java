package cn.miststar.harness;

/**
 * @param name        names the process, its log and its world directory within the run
 * @param observed    whether the observer mod is loaded; without it only the console is available
 * @param adminFeather whether {@code enableAdminFeather} is switched on; when off, no config file is written at all
 * @param development runs from the source sets even where the release jar is used, to match a client with its own username
 */
public record ServerSpec(String name, boolean observed, boolean adminFeather, boolean development) {
    public static ServerSpec named(String name) {
        return new ServerSpec(name, true, false, false);
    }

    public ServerSpec withoutObserver() {
        return new ServerSpec(name, false, adminFeather, development);
    }

    public ServerSpec withAdminFeather() {
        return new ServerSpec(name, observed, true, development);
    }

    public ServerSpec inDevelopment() {
        return new ServerSpec(name, observed, adminFeather, true);
    }
}
