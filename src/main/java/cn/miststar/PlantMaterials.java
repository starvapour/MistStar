package cn.miststar;

import java.util.Set;
import net.minecraft.world.item.Item;

final class PlantMaterials {
    private static final java.util.Map<String,String> MATERIALS=java.util.Map.ofEntries(
            java.util.Map.entry("anchorgrass","anchorgrass_stalk"),
            java.util.Map.entry("arcbamboo","arcbamboo_culm"),
            java.util.Map.entry("canyon_sideways_sapling","canyon_sideways_sapling_twig"),
            java.util.Map.entry("cliff_crack_seedling","cliff_crack_seedling_leaf"),
            java.util.Map.entry("cliff_shadow_tree","cliff_shadow_tree_bark_strip"),
            java.util.Map.entry("dusk_carpet_colony","dusk_carpet_colony_filaments"),
            java.util.Map.entry("indigo_mat_grass","indigo_mat_grass_rosette"),
            java.util.Map.entry("light_platform","light_platform_solar_wafer"),
            java.util.Map.entry("luminous_colony","luminous_colony_granules"),
            java.util.Map.entry("resin_grass","resin_grass_leaf"),
            java.util.Map.entry("ribbonweed","ribbonweed_strands"),
            java.util.Map.entry("siphon_algae","siphon_algae_flakes"),
            java.util.Map.entry("snow_membrane","snow_membrane_blade"),
            java.util.Map.entry("watermoon_surface_mat","watermoon_surface_mat_flake"));
    static final Set<String> SPECIES=MATERIALS.keySet();

    static void register() {
        for (String id:MATERIALS.values()) Wildlife.item(id,()->new Item(new Item.Properties()));
    }

    static String material(String key) {
        return MATERIALS.get(key);
    }

    static String source(String id) {
        for (var e:MATERIALS.entrySet()) if (e.getValue().equals(id)) return e.getKey();
        return "";
    }
}
