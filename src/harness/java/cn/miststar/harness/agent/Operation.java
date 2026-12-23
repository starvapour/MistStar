package cn.miststar.harness.agent;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Runs on the game thread and answers with JSON. */
@FunctionalInterface
public interface Operation {
    JsonElement run(JsonObject arguments) throws Exception;
}
