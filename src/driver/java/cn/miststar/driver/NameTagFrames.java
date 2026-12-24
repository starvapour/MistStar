package cn.miststar.driver;

import cn.miststar.harness.Json;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Counts the frames the client has finished, all of them and by the types of the entities that posted a name tag event in them. */
final class NameTagFrames {
    private final Set<EntityType<?>> unfinished = new HashSet<>();
    private final Map<EntityType<?>, Integer> framesByEntity = new HashMap<>();
    private int frames;

    private NameTagFrames() {}

    static NameTagFrames watch() {
        var frames = new NameTagFrames();
        NeoForge.EVENT_BUS.addListener((RenderNameTagEvent event) -> frames.record(event));
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post frame) -> frames.finish());
        return frames;
    }

    /**
     * The base entity renderer posts this event whether or not there is a tag. A renderer may call it before, after or
     * without drawing its own parts, so the event does not show that the entity was drawn.
     */
    private void record(RenderNameTagEvent event) {
        unfinished.add(event.getEntity().getType());
    }

    private void finish() {
        frames++;
        unfinished.forEach(type -> framesByEntity.merge(type, 1, Integer::sum));
        unfinished.clear();
    }

    JsonElement answer(JsonObject arguments) {
        var entities = new JsonObject();
        framesByEntity.forEach((type, count) -> entities.addProperty(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString(), count));
        return Json.object("frames", frames, "entities", entities);
    }
}
