package cn.miststar.harness;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

public final class Json {
    private Json() {}

    /** Builds an object from alternating names and values; a value is a string, number, boolean or JSON element. */
    public static JsonObject object(Object... namesAndValues) {
        if (namesAndValues.length % 2 != 0) throw new IllegalArgumentException("A name without a value");
        var object = new JsonObject();
        for (int i = 0; i < namesAndValues.length; i += 2) object.add((String) namesAndValues[i], element(namesAndValues[i + 1]));
        return object;
    }

    private static JsonElement element(Object value) {
        return switch (value) {
            case JsonElement json -> json;
            case String text -> new JsonPrimitive(text);
            case Number number -> new JsonPrimitive(number);
            case Boolean flag -> new JsonPrimitive(flag);
            default -> throw new IllegalArgumentException("Not a JSON value: " + value);
        };
    }
}
