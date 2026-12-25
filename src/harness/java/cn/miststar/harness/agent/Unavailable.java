package cn.miststar.harness.agent;

/** The state an operation needs is not there yet; the caller may ask again on a later tick. */
public final class Unavailable extends RuntimeException {
    public Unavailable(String message) {
        super(message);
    }
}
