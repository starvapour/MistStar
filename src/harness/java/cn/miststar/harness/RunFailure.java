package cn.miststar.harness;

/** The run itself cannot go on: a process did not start, stopped answering or ran out of time. */
public class RunFailure extends RuntimeException {
    public RunFailure(String message) {
        super(message);
    }

    public RunFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
