package cn.miststar.harness.agent;

import cn.miststar.harness.Checksum;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

public final class LoadedJar {
    private LoadedJar() {}

    /** The SHA-256 of the jar a mod was loaded from, or null when it came from the source sets. */
    public static JsonElement sha256(Path modFile) throws IOException {
        return Files.readAttributes(modFile, BasicFileAttributes.class).isDirectory() ? JsonNull.INSTANCE : new JsonPrimitive(Checksum.sha256(modFile));
    }
}
