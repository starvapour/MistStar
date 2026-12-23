package cn.miststar.harness;

/** A server, client or tool did not come up. No test had a chance to pass or fail on it. */
public final class LaunchFailure extends RunFailure {
    public LaunchFailure(String message) {
        super(message);
    }

    public LaunchFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
