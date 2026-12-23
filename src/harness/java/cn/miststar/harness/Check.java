package cn.miststar.harness;

import java.util.Objects;

/** Assertions of connection cases. */
public final class Check {
    private Check() {}

    public static void that(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void equal(Object expected, Object actual, String what) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(what + ": expected " + expected + ", got " + actual);
    }
}
