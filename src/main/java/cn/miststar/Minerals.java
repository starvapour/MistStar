package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

final class Minerals {
    private Minerals() {}

    static final List<String> METALS = List.of("tin", "zinc", "aluminum", "osmium", "lead", "silver", "nickel",
            "uranium", "antimony", "tungsten", "platinum", "iridium", "cobalt", "magnesium", "lithium", "manganese");
    static final List<String> CRYSTALS = List.of("fluorite", "apatite", "cinnabar", "niter", "sulfur", "salt",
            "monazite", "lignite_coal", "ruby", "sapphire", "peridot");
    private static final Map<String, Supplier<Block>> BLOCKS = new HashMap<>();
    static final List<String> NATURAL = new ArrayList<>();
    static final List<String> PRODUCTS = new ArrayList<>();
    static final List<String> STORAGE = new ArrayList<>();

    static Block block(String id) { return BLOCKS.get(id).get(); }
    static Item item(String id) { return Wildlife.get(id); }

    private static void solid(String id, Supplier<Block> factory, List<String> tab) {
        var block = Miststar.BLOCKS.register(id, factory);
        BLOCKS.put(id, block);
        tab.add(id);
        Wildlife.item(id, () -> switch (id) {
            case "lignite_coal_block" -> new BlockItem(block.get(), new Item.Properties()) {
                @Override public int getBurnTime(ItemStack stack, RecipeType<?> type) { return 7200; }
            };
            case "oil_sand" -> new BlockItem(block.get(), new Item.Properties().craftRemainder(Items.SAND));
            default -> new BlockItem(block.get(), new Item.Properties());
        });
    }

    private static void product(String id) {
        PRODUCTS.add(id);
        if (id.equals("lignite_coal")) {
            Wildlife.item(id, () -> new Item(new Item.Properties()) {
                @Override public int getBurnTime(ItemStack stack, RecipeType<?> type) { return 800; }
            });
        } else Wildlife.item(id, () -> new Item(new Item.Properties()));
    }

    static Block oreBlock(String name, boolean deep) {
        var properties = BlockBehaviour.Properties.ofFullCopy(deep ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE);
        if (!CRYSTALS.contains(name)) return new Block(properties);
        var xp = switch (name) {
            case "ruby", "sapphire", "peridot" -> UniformInt.of(3, 7);
            case "lignite_coal" -> UniformInt.of(0, 2);
            default -> UniformInt.of(1, 3);
        };
        return new DropExperienceBlock(xp, properties);
    }

    private static void ore(String name) {
        for (boolean deep : new boolean[]{false, true}) {
            String id = (deep ? "deepslate_" : "") + name + "_ore";
            solid(id, () -> oreBlock(name, deep), NATURAL);
        }
    }

    static void register() {
        for (String metal : List.of("iron", "copper", "gold")) product(metal + "_dust");
        product("copper_nugget");
        for (String metal : METALS) {
            if (!metal.equals("manganese")) ore(metal);
            product("raw_" + metal);
            product(metal + "_ingot");
            product(metal + "_nugget");
            product(metal + "_dust");
            solid("raw_" + metal + "_block", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.RAW_IRON_BLOCK)), STORAGE);
            solid(metal + "_block", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)), STORAGE);
        }
        for (String mineral : CRYSTALS) {
            ore(mineral);
            String id = mineral.equals("salt") ? "rock_salt" : mineral;
            product(id);
            product(mineral + "_dust");
            solid(id + "_block", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.COAL_BLOCK)), STORAGE);
        }
        product("bauxite_dust");
        product("bitumen");
        solid("silicate_bloom", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE)), NATURAL);
        solid("manganese_nodule", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE)), NATURAL);
        solid("banded_ore", BandedOre::new, NATURAL);
        solid("quartz_sand", () -> new DropExperienceBlock(UniformInt.of(2, 5),
                BlockBehaviour.Properties.ofFullCopy(Blocks.SAND)), NATURAL);
        solid("oil_sand", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.SAND)), NATURAL);
    }

    private static final class BandedOre extends Block {
        private static final ResourceLocation METALS = ResourceLocation.parse("miststar:banded_metals");
        private static final int[] WEIGHTS = {40, 27, 16, 10, 5, 2};

        private BandedOre() { super(BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_IRON_ORE)); }

        @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
            // 精准采集与爆炸衰减留给战利品表，只有普通开采分支会请求组合产物
            var level = params.getLevel();
            params.withDynamicDrop(METALS, out -> {
                var tool = params.getParameter(LootContextParams.TOOL);
                var fortune = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FORTUNE);
                int bonus = EnchantmentHelper.getItemEnchantmentLevel(fortune, tool);
                RandomSource random = level.getRandom();
                int roll = random.nextInt(100);
                int count = roll < 70 ? 1 : roll < 96 ? 2 : 3;
                Item[] products = {Items.RAW_COPPER, Items.RAW_IRON, item("raw_zinc"), item("raw_lead"), item("raw_silver"), item("raw_cobalt")};
                int total = 100;
                for (int i = 0; i < count; i++) {
                    // 逐次去掉已经抽中的矿种，只有主产物套用原版粗矿的时运倍率
                    int pick = random.nextInt(total);
                    for (int j = 0; j < products.length; j++) {
                        if (products[j] == null) continue;
                        pick -= WEIGHTS[j];
                        if (pick >= 0) continue;
                        int amount = i == 0 && bonus > 0 ? Math.max(1, random.nextInt(bonus + 2)) : 1;
                        out.accept(new ItemStack(products[j], amount));
                        products[j] = null;
                        total -= WEIGHTS[j];
                        break;
                    }
                }
            });
            return super.getDrops(state, params);
        }
    }
}
