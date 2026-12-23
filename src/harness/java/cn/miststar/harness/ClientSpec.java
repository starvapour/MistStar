package cn.miststar.harness;

/**
 * @param name     names the process, its log and its game directory within the run
 * @param username the offline username, or null for the installation's own; HeadlessMC cannot choose one,
 *                 so a client with a username always runs from the source sets
 * @param adminFeather whether {@code enableAdminFeather} is switched on; when off, no config file is written at all
 */
public record ClientSpec(String name, String username, boolean adminFeather) {
    public static ClientSpec named(String name) {
        return new ClientSpec(name, null, false);
    }

    public ClientSpec playing(String username) {
        return new ClientSpec(name, username, adminFeather);
    }

    public ClientSpec withAdminFeather() {
        return new ClientSpec(name, username, true);
    }
}
