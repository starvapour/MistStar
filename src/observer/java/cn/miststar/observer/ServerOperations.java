package cn.miststar.observer;

import static cn.miststar.harness.agent.Arguments.integer;
import static cn.miststar.harness.agent.Arguments.text;

import cn.miststar.harness.Json;
import cn.miststar.harness.agent.LoadedJar;
import cn.miststar.harness.agent.Operation;
import cn.miststar.harness.agent.Unavailable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import java.util.Comparator;
import java.util.Map;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Fixtures and authoritative answers, by registry ID, command and vanilla or NeoForge API only. */
final class ServerOperations {
    private final MinecraftServer server;

    private ServerOperations(MinecraftServer server) {
        this.server = server;
    }

    static Map<String, Operation> of(MinecraftServer server) {
        var operations = new ServerOperations(server);
        return Map.of(
                "loadedMod", arguments -> LoadedJar.sha256(ModList.get().getModFileById("miststar").getFile().getFilePath()),
                "command", operations::command,
                "canUse", operations::canUse,
                "registered", ServerOperations::registered,
                "block", operations::block,
                "player", operations::player,
                "entities", operations::entities);
    }

    /** Runs {@code command} at the console's level and answers with its result and output. */
    private JsonElement command(JsonObject arguments) throws CommandSyntaxException {
        var output = new JsonArray();
        var source = server.createCommandSourceStack().withSource(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                output.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        });
        String command = text(arguments, "command");
        int result = server.getCommands().getDispatcher().execute(command, source);
        if (result <= 0) throw new IllegalStateException("Result " + result + " of /" + command + ": " + output);
        return Json.object("result", result, "output", output);
    }

    /** Whether the named player could run {@code command} right now. */
    private JsonElement canUse(JsonObject arguments) {
        var source = online(text(arguments, "player")).createCommandSourceStack();
        var parsed = server.getCommands().getDispatcher().parse(text(arguments, "command"), source);
        return new JsonPrimitive(!parsed.getReader().canRead() && parsed.getContext().getCommand() != null);
    }

    /** Whether {@code id} is in the built-in {@code registry}, such as minecraft:item. */
    private static JsonElement registered(JsonObject arguments) {
        var name = ResourceLocation.parse(text(arguments, "registry"));
        var registry = BuiltInRegistries.REGISTRY.getOptional(name)
                .orElseThrow(() -> new IllegalArgumentException("No built-in registry " + name));
        return new JsonPrimitive(registry.containsKey(ResourceLocation.parse(text(arguments, "id"))));
    }

    private JsonElement block(JsonObject arguments) {
        var level = level(arguments);
        var position = new BlockPos(integer(arguments, "x"), integer(arguments, "y"), integer(arguments, "z"));
        if (!level.isLoaded(position)) throw new Unavailable("The chunk at " + position.toShortString() + " is not loaded");
        var state = level.getBlockState(position);
        return Json.object("id", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), "state",
                BlockState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow());
    }

    private JsonElement player(JsonObject arguments) {
        var player = online(text(arguments, "name"));
        var items = new JsonArray();
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.isEmpty()) items.add(Json.object("slot", slot, "count", stack.getCount(),
                    "id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
        }
        return Json.object(
                "uuid", player.getUUID().toString(),
                "gameMode", player.gameMode.getGameModeForPlayer().getName(),
                "dimension", player.level().dimension().location().toString(),
                "x", player.getX(), "y", player.getY(), "z", player.getZ(),
                "health", player.getHealth(),
                "selectedSlot", inventory.selected,
                "inventory", items);
    }

    /** Entities of {@code type} within {@code radius} blocks of a position, nearest first. */
    private JsonElement entities(JsonObject arguments) {
        var center = new Vec3(integer(arguments, "x"), integer(arguments, "y"), integer(arguments, "z"));
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(text(arguments, "type")))
                .orElseThrow(() -> new IllegalArgumentException("No entity type " + text(arguments, "type")));
        double diameter = 2.0 * integer(arguments, "radius");
        var found = new JsonArray();
        level(arguments).getEntities(type, AABB.ofSize(center, diameter, diameter, diameter), entity -> true).stream()
                .sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(center)))
                .forEach(entity -> found.add(Json.object("uuid", entity.getUUID().toString(),
                        "x", entity.getX(), "y", entity.getY(), "z", entity.getZ())));
        return found;
    }

    private ServerPlayer online(String name) {
        var player = server.getPlayerList().getPlayerByName(name);
        if (player == null) throw new Unavailable(name + " is not online");
        return player;
    }

    /** The level named by the optional argument {@code dimension}, the Overworld without it. */
    private ServerLevel level(JsonObject arguments) {
        if (!arguments.has("dimension")) return server.overworld();
        var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(text(arguments, "dimension"))));
        if (level == null) throw new IllegalArgumentException("No dimension " + text(arguments, "dimension"));
        return level;
    }
}
