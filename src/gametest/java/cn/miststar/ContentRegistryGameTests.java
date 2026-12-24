package cn.miststar;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

/** The game holds exactly what the committed lists at expected/content name. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class ContentRegistryGameTests {
    private static final String MOD = "miststar";

    private ContentRegistryGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> contentRegistries() {
        var cases = new ArrayList<TestFunction>();
        for (String registry : ExpectedContent.list("content/registries"))
            cases.add(ContentCases.sweep("registry." + ResourceLocation.parse(registry).getPath().replace('/', '.'),
                    (helper, problems) -> ContentCases.compare(registry, listed(registry), registered(registry(helper, registry)), problems)));
        cases.add(ContentCases.sweep("no_unlisted_registry", ContentRegistryGameTests::registriesWithContent));
        cases.add(ContentCases.sweep("recipes_load", (helper, problems) -> ContentCases.compare("recipe", ExpectedContent.list("content/recipe"),
                own(helper.getLevel().getRecipeManager().getRecipeIds()), problems)));
        cases.add(ContentCases.sweep("loot_tables_load", (helper, problems) -> ContentCases.compare("loot table", ExpectedContent.list("content/loot_table"),
                own(helper.getLevel().getServer().reloadableRegistries().getKeys(Registries.LOOT_TABLE).stream()), problems)));
        cases.add(ContentCases.sweep("advancements_load", (helper, problems) -> ContentCases.compare("advancement", ExpectedContent.list("content/advancement"),
                own(helper.getLevel().getServer().getAdvancements().getAllAdvancements().stream().map(advancement -> advancement.id())), problems)));
        cases.add(ContentCases.sweep("tags_load", ContentRegistryGameTests::tagsLoad));
        cases.add(ContentCases.sweep("loot_modifiers_load", ContentRegistryGameTests::lootModifiersLoad));
        cases.add(ContentCases.sweep("compostables_load", ContentRegistryGameTests::compostablesLoad));
        return cases;
    }

    private static List<String> listed(String registry) {
        var id = ResourceLocation.parse(registry);
        return ExpectedContent.list("content/" + (id.getNamespace().equals("minecraft") ? "" : id.getNamespace() + "/") + id.getPath());
    }

    private static Registry<?> registry(GameTestHelper helper, String name) {
        return helper.getLevel().registryAccess().registryOrThrow(ResourceKey.createRegistryKey(ResourceLocation.parse(name)));
    }

    private static Set<String> registered(Registry<?> registry) {
        return own(registry.keySet().stream());
    }

    private static Set<String> own(Stream<ResourceLocation> ids) {
        return ids.filter(id -> id.getNamespace().equals(MOD)).map(ResourceLocation::getPath).collect(Collectors.toSet());
    }

    private static void registriesWithContent(GameTestHelper helper, List<String> problems) {
        var actual = helper.getLevel().registryAccess().registries().filter(entry -> !registered(entry.value()).isEmpty())
                .map(entry -> entry.key().location().toString()).toList();
        ContentCases.compare("registry", ExpectedContent.list("content/registries"), actual, problems);
    }

    /** Minecraft drops a whole tag, with only a log line, when one of its required entries does not exist. */
    private static void tagsLoad(GameTestHelper helper, List<String> problems) {
        var registries = helper.getLevel().registryAccess().registries().toList();
        var listed = ExpectedContent.list("content/tags").stream().map(line -> line.split(" "))
                .collect(Collectors.groupingBy(parts -> ResourceLocation.parse(parts[0]), TreeMap::new, Collectors.mapping(parts -> parts[1], Collectors.toList())));
        listed.forEach((tag, entries) -> {
            var owner = registries.stream().filter(entry -> tag.getPath().startsWith(entry.key().location().getPath() + "/")).findFirst();
            if (owner.isEmpty()) problems.add("no registry for tag " + tag);
            else tagLoads(owner.get().value(), tag, entries, problems);
        });
    }

    /** An entry is one ID, or with a # every member of another tag. Only the mod's own tags must hold nothing else. */
    private static <T> void tagLoads(Registry<T> registry, ResourceLocation tag, List<String> entries, List<String> problems) {
        var expected = new TreeSet<String>();
        for (String entry : entries) {
            if (!entry.startsWith("#")) {
                expected.add(entry);
                continue;
            }
            var others = members(registry, ResourceLocation.parse(entry.substring(1)));
            if (others.isEmpty()) problems.add("tag " + tag + " refers to the empty " + entry);
            expected.addAll(others);
        }
        var actual = members(registry, tag.withPath(tag.getPath().substring(registry.key().location().getPath().length() + 1)));
        if (!tag.getNamespace().equals("miststar")) actual.retainAll(expected);
        ContentCases.compare("entry of tag " + tag, expected, actual, problems);
    }

    private static <T> Set<String> members(Registry<T> registry, ResourceLocation tag) {
        return registry.getTag(TagKey.create(registry.key(), tag)).stream().flatMap(HolderSet::stream)
                .map(holder -> holder.unwrapKey().orElseThrow().location().toString()).collect(Collectors.toCollection(TreeSet::new));
    }

    private static void lootModifiersLoad(GameTestHelper helper, List<String> problems) {
        var server = helper.getLevel().getServer();
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var active = new ActiveLootModifiers().read(server.getResourceManager());
        ContentCases.compare("loot modifier", ExpectedContent.list("content/loot_modifiers"), own(active.keySet().stream()), problems);
        active.forEach((id, definition) -> {
            if (definition == null) problems.add("loot modifier " + id + " has no file");
            else IGlobalLootModifier.DIRECT_CODEC.parse(ops, definition).ifError(error -> problems.add("loot modifier " + id + ": " + error.message()));
        });
    }

    /** NeoForge applies only the modifiers its global list names, and reads them the same way. */
    private static final class ActiveLootModifiers extends LootModifierManager {
        Map<ResourceLocation, JsonElement> read(ResourceManager resources) {
            return prepare(resources, InactiveProfiler.INSTANCE);
        }
    }

    private static void compostablesLoad(GameTestHelper helper, List<String> problems) {
        var items = helper.getLevel().registryAccess().registryOrThrow(Registries.ITEM);
        for (var entry : ContentResources.json("/data/neoforge/data_maps/item/compostables.json").getAsJsonObject("values").entrySet()) {
            var item = items.getHolder(ResourceKey.create(Registries.ITEM, ResourceLocation.parse(entry.getKey())));
            var data = item.map(holder -> holder.getData(NeoForgeDataMaps.COMPOSTABLES)).orElse(null);
            float chance = entry.getValue() instanceof JsonObject object ? object.get("chance").getAsFloat() : entry.getValue().getAsFloat();
            if (data == null || data.chance() != chance) problems.add(entry.getKey() + " composts with " + data + " instead of " + chance);
        }
    }
}
