package cn.miststar;

import java.util.Set;
import net.minecraft.world.item.Item;

final class PlantMaterials {
    static final Set<String> SPECIES=Set.of(
            "anchorgrass","arcbamboo","cliff_shadow_tree",
            "resin_grass","indigo_mat_grass","ribbonweed",
            "watermoon_surface_mat","siphon_algae","luminous_colony",
            "snow_membrane","canyon_sideways_sapling","cliff_crack_seedling",
            "dusk_carpet_colony","light_platform");

    static void register() {
        for (String key:SPECIES) Wildlife.item(key+"_harvest",()->new Item(new Item.Properties()));
    }

    static String source(String id) {
        if (!id.endsWith("_harvest")) return "";
        String key=id.substring(0,id.length()-8);
        return SPECIES.contains(key)?key:"";
    }
}
