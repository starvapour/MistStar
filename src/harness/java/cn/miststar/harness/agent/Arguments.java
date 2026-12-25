package cn.miststar.harness.agent;

import com.google.gson.JsonObject;
import java.util.function.Function;

/** Reads the arguments of an operation; a missing one is an error. */
public final class Arguments {
    private Arguments() {}

    public static String text(JsonObject arguments, String name) {
        return required(arguments, name, value -> value.get(name).getAsString());
    }

    public static int integer(JsonObject arguments, String name) {
        return required(arguments, name, value -> value.get(name).getAsInt());
    }

    private static <T> T required(JsonObject arguments, String name, Function<JsonObject, T> read) {
        if (!arguments.has(name)) throw new IllegalArgumentException("Missing argument " + name);
        return read.apply(arguments);
    }
}
