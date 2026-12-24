package cn.miststar.observer;

import static cn.miststar.harness.agent.Arguments.integer;
import static cn.miststar.harness.agent.Arguments.natural;
import static cn.miststar.harness.agent.Arguments.text;

import cn.miststar.harness.Json;
import cn.miststar.harness.agent.LoadedJar;
import cn.miststar.harness.agent.Operation;
import cn.miststar.harness.agent.Unavailable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Fixtures and authoritative answers, by registry ID, command and vanilla or NeoForge API only. */
final class ServerOperations {
    /** A false condition, and a fill that changes no block. */
    private static final Set<String> NOTHING_TO_DO = Set.of("commands.execute.conditional.fail", "commands.execute.conditional.fail_count",
            "commands.fill.failed");

    private final MinecraftServer server;

    private ServerOperations(MinecraftServer server) {
        this.server = server;
    }

    static Map<String, Operation> of(MinecraftServer server) {
        var operations = new ServerOperations(server);
        return Map.ofEntries(
                Map.entry("loadedMod", arguments -> LoadedJar.sha256(ModList.get().getModFileById("miststar").getFile().getFilePath())),
                Map.entry("command", operations::command),
                Map.entry("attempt", operations::attempt),
                Map.entry("commandAs", operations::commandAs),
                Map.entry("succeeds", operations::succeeds),
                Map.entry("canUse", operations::canUse),
                Map.entry("registered", ServerOperations::registered),
                Map.entry("block", operations::block),
                Map.entry("nearestBlock", operations::nearestBlock),
                Map.entry("player", operations::player),
                Map.entry("playerData", operations::playerData),
                Map.entry("footing", operations::footing),
                Map.entry("dropped", operations::dropped),
                Map.entry("entities", operations::entities),
                Map.entry("count", operations::count),
                Map.entry("savedData", operations::savedData),
                Map.entry("gamerule", operations::gamerule),
                Map.entry("keepLoaded", operations::keepLoaded),
                Map.entry("generating", operations::generating));
    }

    /** Runs {@code command} at the console's level and answers with its result and output. */
    private JsonElement command(JsonObject arguments) throws CommandSyntaxException {
        var output = new JsonArray();
        var source = server.createCommandSourceStack().withSource(new Listener(message -> output.add(message.getString()), true));
        String command = text(arguments, "command");
        int result = server.getCommands().getDispatcher().execute(command, source);
        if (result <= 0) throw new IllegalStateException("Result " + result + " of /" + command + ": " + output);
        return Json.object("result", result, "output", output);
    }

    /** Whether {@code command} succeeds instead of failing with the message {@code refusal}, a translation key. Any other failure is an error. */
    private JsonElement attempt(JsonObject arguments) throws CommandSyntaxException {
        String refusal = text(arguments, "refusal");
        try {
            String command = text(arguments, "command");
            int result = server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack().withSuppressedOutput());
            if (result <= 0) throw new IllegalStateException("Result " + result + " of /" + command);
            return new JsonPrimitive(true);
        } catch (CommandSyntaxException failure) {
            if (failure.getRawMessage() instanceof Component message && message.getContents() instanceof TranslatableContents contents
                    && contents.getKey().equals(refusal)) return new JsonPrimitive(false);
            throw failure;
        }
    }

    /** Runs {@code command} as the named player, with that player's permissions. */
    private JsonElement commandAs(JsonObject arguments) throws CommandSyntaxException {
        return perform(online(text(arguments, "player")).createCommandSourceStack(), text(arguments, "command"));
    }

    /** Runs {@code command} with the console's permissions. */
    private JsonElement succeeds(JsonObject arguments) throws CommandSyntaxException {
        return perform(server.createCommandSourceStack(), text(arguments, "command"));
    }

    /**
     * Runs {@code command} the way the game does and answers whether any part of it succeeded with a result above 0.
     * A command that works but returns 0, such as {@code gamerule} with {@code false} or {@code 0}, answers false.
     * Finding nothing to do is an answer, also for {@code execute as} without a match. A command that does not parse,
     * misses its target or fails in any other way is an error.
     */
    private JsonElement perform(CommandSourceStack source, String command) throws CommandSyntaxException {
        var succeeded = new AtomicBoolean();
        var failures = new ArrayList<Component>();
        // The game reports each failure as the only child of an empty text.
        var listener = new Listener(message -> failures.addAll(message.getSiblings()), false);
        var parsed = server.getCommands().getDispatcher().parse(command, source.withSource(listener).withCallback((success, result) -> {
            if (success && result > 0) succeeded.set(true);
        }));
        Commands.validateParseResults(parsed);
        server.getCommands().performCommand(parsed, command);
        var errors = failures.stream().filter(message -> !foundNothingToDo(message)).map(ServerOperations::describe).toList();
        if (!errors.isEmpty()) throw new IllegalStateException("/" + command + " failed: " + errors);
        return new JsonPrimitive(succeeded.get());
    }

    private static boolean foundNothingToDo(Component failure) {
        return failure.getContents() instanceof TranslatableContents contents && NOTHING_TO_DO.contains(contents.getKey());
    }

    /** The message with the cause that the game puts into its tooltip. */
    private static String describe(Component failure) {
        var hover = failure.getStyle().getHoverEvent();
        var cause = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_TEXT);
        return cause == null ? failure.getString() : failure.getString() + ": " + cause.getString();
    }

    /** Hears what a command reports: its failures and, if asked for, its successes. */
    private record Listener(Consumer<Component> messages, boolean acceptsSuccess) implements CommandSource {
        @Override
        public void sendSystemMessage(Component message) {
            messages.accept(message);
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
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

    /** The nearest block {@code id} within {@code radius} blocks of a position on every axis, or null. */
    private JsonElement nearestBlock(JsonObject arguments) {
        var level = level(arguments);
        var center = new BlockPos(integer(arguments, "x"), integer(arguments, "y"), integer(arguments, "z"));
        var wanted = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(text(arguments, "id")))
                .orElseThrow(() -> new IllegalArgumentException("No block " + text(arguments, "id")));
        int radius = natural(arguments, "radius");
        return BlockPos.findClosestMatch(center, radius, radius, position -> level.getBlockState(position).is(wanted))
                .<JsonElement>map(found -> Json.object("x", found.getX(), "y", found.getY(), "z", found.getZ())).orElse(JsonNull.INSTANCE);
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
                "sneaking", player.isShiftKeyDown(),
                "mainHandCoolingDown", player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem()),
                "selectedSlot", inventory.selected,
                "inventory", items);
    }

    /** What the player {@code name} stands on and in: whether anything holds it up, and what its body collides with or touches. */
    private JsonElement footing(JsonObject arguments) {
        var player = online(text(arguments, "name"));
        var level = player.serverLevel();
        var body = player.getBoundingBox().deflate(1e-6);
        var touched = new JsonArray();
        level.getBlockStates(body).map(state -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()).distinct().forEach(touched::add);
        return Json.object(
                "floor", BuiltInRegistries.BLOCK.getKey(level.getBlockState(player.getOnPos()).getBlock()).toString(),
                "supported", !level.noCollision(player, body.move(0, -.05, 0)),
                "obstructed", !level.noCollision(player, body),
                "inLiquid", level.containsAnyLiquid(body),
                "touched", touched);
    }

    /** How many of each item lie dropped within {@code radius} blocks of a position, by item ID. */
    private JsonElement dropped(JsonObject arguments) {
        var center = new Vec3(integer(arguments, "x"), integer(arguments, "y"), integer(arguments, "z"));
        double diameter = 2.0 * integer(arguments, "radius");
        var counts = level(arguments).getEntitiesOfClass(ItemEntity.class, AABB.ofSize(center, diameter, diameter, diameter)).stream()
                .map(ItemEntity::getItem)
                .collect(Collectors.groupingBy(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), Collectors.summingInt(ItemStack::getCount)));
        var found = new JsonObject();
        counts.forEach(found::addProperty);
        return found;
    }

    /** What mods keep under {@code key} for a player beyond death, or null. */
    private JsonElement playerData(JsonObject arguments) {
        var value = online(text(arguments, "name")).getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG).get(text(arguments, "key"));
        return value == null ? JsonNull.INSTANCE : NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, value);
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

    /** Sets the game rule {@code name}. The command's result is the rule's new value, so 0 is no failure here. */
    private JsonElement gamerule(JsonObject arguments) throws CommandSyntaxException {
        String command = "gamerule " + text(arguments, "name") + " " + arguments.get("value").getAsString();
        return new JsonPrimitive(server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack()));
    }

    /** Keeps a chunk loaded, whether or not it already was kept. */
    private JsonElement keepLoaded(JsonObject arguments) {
        return new JsonPrimitive(level(arguments).setChunkForced(integer(arguments, "chunkX"), integer(arguments, "chunkZ"), true));
    }

    /** How many entities {@code selector} finds, such as @a[advancements={minecraft:story/root=true}]. */
    private JsonElement count(JsonObject arguments) throws CommandSyntaxException {
        var reader = new StringReader(text(arguments, "selector"));
        var selector = new EntitySelectorParser(reader, true).parse();
        if (reader.canRead()) throw new IllegalArgumentException("Not part of the selector: " + reader.getRemaining());
        return new JsonPrimitive(selector.findEntities(server.createCommandSourceStack()).size());
    }

    /** How many chunks of all levels are held by terrain generation that has not finished. */
    private JsonElement generating(JsonObject arguments) throws ReflectiveOperationException {
        var chunks = ChunkMap.class.getDeclaredMethod("getChunks");
        chunks.setAccessible(true);
        int held = 0;
        for (var level : server.getAllLevels())
            for (Object chunk : (Iterable<?>) chunks.invoke(level.getChunkSource().chunkMap))
                if (((ChunkHolder) chunk).getGenerationRefCount() != 0) held++;
        return new JsonPrimitive(held);
    }

    /** What the file of the level's saved data {@code name} holds, as of the last save. */
    private JsonElement savedData(JsonObject arguments) throws IOException {
        String name = text(arguments, "name");
        if (name.isEmpty() || !name.chars().allMatch(letter -> Character.isLetterOrDigit(letter) || letter == '_'))
            throw new IllegalArgumentException("Not the name of saved data: " + name);
        var world = server.getWorldPath(LevelResource.ROOT);
        var file = DimensionType.getStorageFolder(level(arguments).dimension(), world).resolve("data").resolve(name + ".dat");
        if (Files.notExists(file)) throw new Unavailable("There is no " + file);
        var saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        if (!saved.contains("data", Tag.TAG_COMPOUND)) throw new IllegalStateException("No compound \"data\" in " + file);
        return NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, saved.getCompound("data"));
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
