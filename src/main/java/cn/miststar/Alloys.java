package cn.miststar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

final class Alloys {
    private Alloys() {}

    static final List<String> ALLOYS = List.of(
            "bronze", "bell_metal", "brass", "aluminum_bronze", "cupronickel", "monel", "constantan",
            "nickel_silver", "manganin", "manganese_copper", "shape_memory_bronze", "phosphor_bronze",
            "silicon_bronze", "copper_nickel_silicon", "sulfur_copper", "magnalium", "silumin", "duralumin",
            "extra_duralumin", "aluminum_magnesium_silicon", "aluminum_lithium", "magnesium_aluminum_zinc",
            "magnesium_lithium", "zamak", "za27", "superplastic_zinc", "solder", "lead_free_solder",
            "tin_zinc_solder", "hard_lead", "babbitt", "silver_braze", "phosphor_copper",
            "silver_phosphor_copper", "gold_tin", "tin_antimony_solder", "gold_nickel", "silver_brass",
            "mild_steel", "steel", "carbon_steel", "manganese_steel", "spring_steel", "nickel_steel",
            "tungsten_steel", "free_cutting_steel", "cast_iron", "ductile_iron", "white_iron", "invar", "kovar",
            "nickel_iron", "permalloy", "iron_cobalt", "alnico", "silicon_steel", "sendust", "iron_aluminide",
            "nickel_aluminide", "manganese_aluminum", "magnetocaloric_alloy", "electrum", "sterling_silver",
            "rose_gold", "platinum_iridium", "platinum_cobalt", "platinum_tungsten", "iron_platinum",
            "purple_gold", "osmiridium", "aluminum_cerium", "lanthanum_nickel", "samarium_cobalt");
    static final List<String> RARE_EARTHS = List.of("cerium", "lanthanum", "samarium");
    static final List<String> METALS = Stream.concat(ALLOYS.stream(), RARE_EARTHS.stream()).toList();
    private static final List<String> POWDERS = List.of(
            "silicon_dust", "carbon_dust", "phosphorus_dust", "iron_carbon_dust");
    static final List<String> PRODUCTS = Stream.concat(
            METALS.stream().flatMap(id -> Stream.of(id + "_ingot", id + "_nugget", id + "_dust", id + "_block")),
            POWDERS.stream()).toList();
    private static final Map<String, Supplier<Block>> BLOCKS = new HashMap<>();

    static Block block(String id) { return BLOCKS.get(id).get(); }

    static void register() {
        for (String id : PRODUCTS) {
            if (id.endsWith("_block")) {
                var block = Miststar.BLOCKS.register(id, () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)));
                BLOCKS.put(id, block);
                Wildlife.item(id, () -> new BlockItem(block.get(), new Item.Properties()));
            } else Wildlife.item(id, () -> new Item(new Item.Properties()));
        }
    }
}
