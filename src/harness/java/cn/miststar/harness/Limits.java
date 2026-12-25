package cn.miststar.harness;

import java.time.Duration;

final class Limits {
    static final int CONDITION_TICKS = 600;
    static final int LONG_CONDITION_TICKS = 6000;
    static final Duration START = Duration.ofSeconds(300);
    static final Duration STOP = Duration.ofSeconds(60);
    /** The GameTest server saves every dimension of the mod when it stops. */
    static final Duration GAME_TEST_STOP = Duration.ofSeconds(180);
    static final Duration REPLY = Duration.ofSeconds(60);
    static final Duration SUITE = Duration.ofMinutes(30);
    static final Duration CLIENT_LOCK = Duration.ofMinutes(120);

    private Limits() {}
}
