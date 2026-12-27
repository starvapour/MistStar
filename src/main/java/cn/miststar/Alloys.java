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
            "bronze", "brass", "aluminum_bronze", "constantan", "shape_memory_bronze",
            "magnalium", "silumin", "solder", "hard_lead", "silver_braze", "steel", "manganese_steel",
            "spring_steel", "nickel_steel", "tungsten_steel", "cast_iron", "invar", "kovar",
            "alnico", "silicon_steel", "nickel_aluminide", "magnetocaloric_alloy", "electrum",
            "rose_gold", "iron_platinum", "osmiridium", "aluminum_cerium", "lanthanum_nickel", "samarium_cobalt");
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
