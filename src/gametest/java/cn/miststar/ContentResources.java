package cn.miststar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Files the mod ships, client assets included, which a server never loads by itself. */
final class ContentResources {
    private ContentResources() {}

    static boolean exists(String path) {
        return Miststar.class.getResource(path) != null;
    }

    static JsonObject json(String path) {
        try (var input = Miststar.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("No resource " + path);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
