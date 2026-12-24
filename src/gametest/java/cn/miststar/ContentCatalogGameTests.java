package cn.miststar;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Every block, item, entity, sound and disc is usable and named, and the creative tabs show it. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class ContentCatalogGameTests {
    private static final String MOD = "miststar";
    private static final List<String> LANGUAGES = List.of("en_us", "zh_cn");

    private ContentCatalogGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> contentCatalog() {
        return List.of(
                ContentCases.sweep("every_block_can_be_placed", ContentCatalogGameTests::blocksPlace),
                ContentCases.sweep("every_block_has_its_loot_table", ContentCatalogGameTests::blockLoot),
                ContentCases.sweep("every_entity_survives_saving", ContentCatalogGameTests::entitiesSave),
                ContentCases.sweep("everything_is_named", ContentCatalogGameTests::names),
                ContentCases.sweep("everything_has_a_model", ContentCatalogGameTests::models),
                ContentCases.sweep("every_sound_has_its_files", ContentCatalogGameTests::sounds),
                ContentCases.sweep("every_disc_names_its_song_and_sound", ContentCatalogGameTests::discs),
                ContentCases.sweep("creative_tabs_show_every_item_once", ContentCatalogGameTests::tabsAreComplete),
                ContentCases.sweep("spawn_eggs_have_their_own_tab", ContentCatalogGameTests::eggsStayApart),
                ContentCases.sweep("promised_collections", ContentCatalogGameTests::promisedCollections));
    }

    private static <T> void forOwn(Registry<T> registry, BiConsumer<String, T> action) {
        registry.entrySet().stream().filter(entry -> entry.getKey().location().getNamespace().equals(MOD))
                .forEach(entry -> action.accept(entry.getKey().location().getPath(), entry.getValue()));
    }

    private static String idOf(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    private static void blocksPlace(GameTestHelper helper, List<String> problems) {
        var level = helper.getLevel();
        var position = helper.absolutePos(new BlockPos(2, 2, 2));
        forOwn(BuiltInRegistries.BLOCK, (id, block) -> {
            try {
                level.setBlock(position, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (!level.getBlockState(position).is(block)) problems.add(id + " turned into " + level.getBlockState(position));
                level.getBlockState(position).getShape(level, position);
                if (block.defaultBlockState().hasBlockEntity() && level.getBlockEntity(position) == null) problems.add(id + " has no block entity");
            } catch (RuntimeException error) {
                problems.add(id + ": " + error);
            }
            level.setBlock(position, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
    }

    /** A block that names a table nothing defines silently drops nothing, so the blocks meant to drop nothing are listed. */
    private static void blockLoot(GameTestHelper helper, List<String> problems) {
        var tables = new HashSet<>(helper.getLevel().getServer().reloadableRegistries().getKeys(Registries.LOOT_TABLE));
        var without = new HashSet<String>();
        forOwn(BuiltInRegistries.BLOCK, (id, block) -> {
            var table = block.getLootTable();
            if (table == BuiltInLootTables.EMPTY) without.add(id);
            else if (!tables.contains(table.location())) problems.add(id + " has no loot table " + table.location());
        });
        ContentCases.compare("block without a loot table", ExpectedContent.list("content/blocks_without_loot"), without, problems);
    }

    private static void entitiesSave(GameTestHelper helper, List<String> problems) {
        var level = helper.getLevel();
        forOwn(BuiltInRegistries.ENTITY_TYPE, (id, type) -> {
            try {
                Entity entity = type.create(level);
                if (entity == null) {
                    problems.add(id + " cannot be created");
                    return;
                }
                var saved = entity.saveWithoutId(new CompoundTag());
                var loaded = type.create(level);
                loaded.load(saved);
                if (!loaded.getUUID().equals(entity.getUUID())) problems.add(id + " loses its identity");
            } catch (RuntimeException error) {
                problems.add(id + ": " + error);
            }
        });
    }

    private static void names(GameTestHelper helper, List<String> problems) {
        for (String language : LANGUAGES) {
            var names = ContentResources.json("/assets/miststar/lang/" + language + ".json");
            BiConsumer<String, String> check = (id, key) -> {
                if (!names.has(key) || names.get(key).getAsString().isBlank()) problems.add(language + " lacks " + key + " for " + id);
            };
            forOwn(BuiltInRegistries.BLOCK, (id, block) -> check.accept(id, block.getDescriptionId()));
            forOwn(BuiltInRegistries.ITEM, (id, item) -> check.accept(id, item.getDescriptionId()));
            forOwn(BuiltInRegistries.ENTITY_TYPE, (id, type) -> check.accept(id, type.getDescriptionId()));
            forOwn(BuiltInRegistries.MOB_EFFECT, (id, effect) -> check.accept(id, effect.getDescriptionId()));
            for (String biome : ExpectedContent.list("content/worldgen/biome")) check.accept(biome, "biome.miststar." + biome);
            for (String enchantment : ExpectedContent.list("content/enchantment")) check.accept(enchantment, "enchantment.miststar." + enchantment);
            for (String song : ExpectedContent.list("content/jukebox_song")) check.accept(song, "jukebox_song.miststar." + song);
        }
    }

    private static void models(GameTestHelper helper, List<String> problems) {
        forOwn(BuiltInRegistries.BLOCK, (id, block) -> {
            if (!ContentResources.exists("/assets/miststar/blockstates/" + id + ".json")) problems.add("no block state file for " + id);
        });
        forOwn(BuiltInRegistries.ITEM, (id, item) -> {
            if (!ContentResources.exists("/assets/miststar/models/item/" + id + ".json")) problems.add("no item model for " + id);
        });
    }

    private static void sounds(GameTestHelper helper, List<String> problems) {
        var definitions = ContentResources.json("/assets/miststar/sounds.json");
        forOwn(BuiltInRegistries.SOUND_EVENT, (id, sound) -> {
            if (!definitions.has(id)) {
                problems.add("no sound definition for " + id);
                return;
            }
            var files = definitions.getAsJsonObject(id).getAsJsonArray("sounds");
            if (files.isEmpty()) problems.add(id + " names no file");
            for (var entry : files) {
                boolean detailed = entry instanceof JsonObject;
                boolean event = detailed && entry.getAsJsonObject().has("type") && entry.getAsJsonObject().get("type").getAsString().equals("event");
                var name = ResourceLocation.parse(detailed ? entry.getAsJsonObject().get("name").getAsString() : entry.getAsString());
                if (!name.getNamespace().equals(MOD)) continue;
                boolean found = event ? definitions.has(name.getPath()) : ContentResources.exists("/assets/miststar/sounds/" + name.getPath() + ".ogg");
                if (!found) problems.add(id + " names the missing sound " + name);
            }
        });
    }

    private static void discs(GameTestHelper helper, List<String> problems) {
        var songs = helper.getLevel().registryAccess().registryOrThrow(Registries.JUKEBOX_SONG);
        var discs = new ArrayList<String>();
        forOwn(BuiltInRegistries.ITEM, (id, item) -> {
            var playable = item.components().get(DataComponents.JUKEBOX_PLAYABLE);
            if (playable == null) return;
            var name = playable.song().key().location();
            var song = songs.get(name);
            if (song == null) {
                problems.add(id + " plays the missing song " + name);
                return;
            }
            var sound = song.soundEvent().value().getLocation();
            discs.add(id + " " + name.getPath() + " " + sound);
            if (!BuiltInRegistries.SOUND_EVENT.containsKey(sound)) problems.add(id + " plays the unregistered sound " + sound);
            if (item.getDefaultMaxStackSize() != 1) problems.add(id + " stacks");
        });
        ContentCases.compare("disc with its song and sound", ExpectedContent.list("content/discs"), discs, problems);
    }

    private static Map<String, Set<String>> tabs(GameTestHelper helper) {
        var level = helper.getLevel();
        var parameters = new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess());
        var tabs = new HashMap<String, Set<String>>();
        forOwn(BuiltInRegistries.CREATIVE_MODE_TAB, (id, tab) -> {
            tab.buildContents(parameters);
            tabs.put(id, tab.getDisplayItems().stream().map(ItemStack::getItem).map(ContentCatalogGameTests::idOf).collect(Collectors.toCollection(TreeSet::new)));
        });
        return tabs;
    }

    /**
     * Parts of trees, filled jars and the spent netherite jar have no use of their own and stay hidden. Discs a jukebox
     * plays have a tab to themselves, and the flower disc is a material.
     */
    private static void tabsAreComplete(GameTestHelper helper, List<String> problems) {
        var tabs = tabs(helper);
        var hidden = Set.copyOf(ExpectedContent.list("content/hidden_items"));
        tabs.forEach((id, items) -> {
            if (items.isEmpty()) problems.add("tab " + id + " is empty");
        });
        forOwn(BuiltInRegistries.ITEM, (id, item) -> {
            var showing = tabs.entrySet().stream().filter(tab -> tab.getValue().contains(id)).map(Map.Entry::getKey).sorted().toList();
            if (showing.size() != (hidden.contains(id) ? 0 : 1)) problems.add(id + " is shown in " + showing);
        });
        var playable = ExpectedContent.list("content/discs").stream().map(line -> line.split(" ")[0]).toList();
        ContentCases.compare("disc in its tab", playable, tabs.get("records"), problems);
        if (!tabs.get("materials").contains("dish_bloom_disc")) problems.add("the flower disc is not among the materials");
    }

    private static void eggsStayApart(GameTestHelper helper, List<String> problems) {
        var shown = tabs(helper).get("spawn_eggs");
        var eggs = new TreeSet<String>();
        forOwn(BuiltInRegistries.ITEM, (id, item) -> {
            if (!(item instanceof SpawnEggItem egg)) return;
            eggs.add(id);
            var hatched = BuiltInRegistries.ENTITY_TYPE.getKey(egg.getType(item.getDefaultInstance()));
            if (!id.equals(hatched.getPath() + "_spawn_egg")) problems.add(id + " hatches " + hatched);
        });
        ContentCases.compare("spawn egg in the tab", eggs, shown, problems);
    }

    /** The README promises more than 25 wood families, 340 figurines and 340 advancements in seven tabs. */
    private static void promisedCollections(GameTestHelper helper, List<String> problems) {
        if (Timber.ALL.size() <= 25) problems.add("only " + Timber.ALL.size() + " wood families");
        if (Figurines.KEYS.size() <= 340) problems.add("only " + Figurines.KEYS.size() + " figurines");
        var shown = helper.getLevel().getServer().getAdvancements().getAllAdvancements().stream()
                .filter(advancement -> advancement.id().getNamespace().equals(MOD) && advancement.value().display().isPresent()).toList();
        if (shown.size() <= 340) problems.add("only " + shown.size() + " advancements");
        var roots = shown.stream().filter(advancement -> advancement.value().parent().isEmpty()).map(advancement -> advancement.id().getPath()).toList();
        if (roots.size() != 7) problems.add("advancement tabs: " + roots);
    }
}
