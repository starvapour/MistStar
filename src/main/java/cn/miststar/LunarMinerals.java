package cn.miststar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

final class LunarMinerals {
    private LunarMinerals() {}

    private record Variant(Supplier<Block> block, MoonOres.Ore ore, boolean deep) {}
    private static final Map<String, Variant> VARIANTS = new LinkedHashMap<>();

    static List<String> ids() { return List.copyOf(VARIANTS.keySet()); }
    static Block block(String id) { return VARIANTS.get(id).block.get(); }

    static Block source(String id) {
        var variant = VARIANTS.get(id);
        return variant.ore.source(variant.deep);
    }

    static void register() {
        for (String moon : List.of("shuanglin", "gangli", "qingshang")) {
            for (var ore : MoonOres.Ore.values()) {
                if (ore == MoonOres.Ore.DEBRIS) continue;
                for (boolean deep : new boolean[]{false, true}) {
                    String id = ore.id(moon, deep);
                    var block = Miststar.BLOCKS.register(id, () -> create(ore, deep));
                    VARIANTS.put(id, new Variant(block, ore, deep));
                    Wildlife.item(id, () -> new BlockItem(block.get(), new Item.Properties()));
                }
            }
        }
    }

    // 共用原矿硬度与采矿经验，每一种岩性仍有自己的物品和战利品表
    private static Block create(MoonOres.Ore ore, boolean deep) {
        if (ore.vanilla == null) return Minerals.oreBlock(ore.material, deep);
        var properties = BlockBehaviour.Properties.ofFullCopy(ore.source(deep));
        if (ore == MoonOres.Ore.REDSTONE) return new RedStoneOreBlock(properties);
        IntProvider xp = switch (ore) {
            case COAL -> UniformInt.of(0, 2);
            case LAPIS -> UniformInt.of(2, 5);
            case DIAMOND, EMERALD -> UniformInt.of(3, 7);
            default -> ConstantInt.of(0);
        };
        return new DropExperienceBlock(xp, properties);
    }
}
