package cn.miststar;

import java.util.List;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

final class MineralTools {
    private MineralTools() {}

    private record Metal(String id, Tiers harvest, int uses, float speed, float damage,
                         int enchantment, float axeSpeed) implements Tier {
        public int getUses() { return uses; }
        public float getSpeed() { return speed; }
        public float getAttackDamageBonus() { return damage; }
        public int getEnchantmentValue() { return enchantment; }
        public TagKey<Block> getIncorrectBlocksForDrops() { return harvest.getIncorrectBlocksForDrops(); }
        public Ingredient getRepairIngredient() {
            return Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:ingots/" + id)));
        }
    }

    private static final List<Metal> METALS = List.of(
            new Metal("copper",   Tiers.STONE,      175, 4,    1,    7, .8f),
            new Metal("tin",      Tiers.STONE,      150, 4.5f, 1,    7, .8f),
            new Metal("silver",   Tiers.STONE,       75, 6,    1,   25, .8f),
            new Metal("lead",     Tiers.STONE,      100, 5,    1,    9, .8f),
            new Metal("aluminum", Tiers.STONE,      225, 10,   1,   14, .8f),
            new Metal("nickel",   Tiers.IRON,       300, 6.5f, 2.5f,18, .9f),
            new Metal("cobalt",   Tiers.DIAMOND,   1350, 9,    3,   12, 1),
            new Metal("platinum", Tiers.NETHERITE, 1400, 9,    3.5f,16, 1.1f),

            new Metal("bronze",           Tiers.IRON,     325, 6,     2,    10, .9f),
            new Metal("brass",            Tiers.STONE,    200, 5,     1,    14, .8f),
            new Metal("aluminum_bronze",  Tiers.IRON,     400, 6.25f, 2,     9, .9f),
            new Metal("phosphor_bronze",  Tiers.IRON,     360, 6,     2,    12, .9f),
            new Metal("silicon_bronze",   Tiers.IRON,     310, 6.5f,  2,    11, .9f),
            new Metal("invar",            Tiers.IRON,     425, 6.5f,  2.5f, 12, .9f),
            new Metal("steel",            Tiers.IRON,     400, 6.5f,  2.5f, 10, .9f),
            new Metal("carbon_steel",     Tiers.IRON,     650, 8.5f,  3,    10, .9f),
            new Metal("manganese_steel",  Tiers.DIAMOND, 1250, 7,     3,     8, .85f),
            new Metal("spring_steel",     Tiers.IRON,     850, 7.5f,  2.5f, 14, 1),
            new Metal("tungsten_steel",   Tiers.DIAMOND, 1100, 9.5f,  3.5f,  8, .8f));

    private record Tool(String name, Function<Metal, Item> factory) {}

    // 原版会加回材料伤害和玩家基础值，斧与锄分别保持九点和一点总伤害
    private static final List<Tool> TOOLS = List.of(
            new Tool("sword", m -> new SwordItem(m, new Item.Properties().attributes(SwordItem.createAttributes(m, 3, -2.4f)))),
            new Tool("pickaxe", m -> new PickaxeItem(m, new Item.Properties().attributes(PickaxeItem.createAttributes(m, 2, -2.8f)))),
            new Tool("axe", m -> new AxeItem(m, new Item.Properties().attributes(AxeItem.createAttributes(m, 8 - m.damage, m.axeSpeed - 4)))),
            new Tool("shovel", m -> new ShovelItem(m, new Item.Properties().attributes(ShovelItem.createAttributes(m, 1, -3)))),
            new Tool("hoe", m -> new HoeItem(m, new Item.Properties().attributes(HoeItem.createAttributes(m, -m.damage, m.damage - 3)))));

    static List<String> ids() {
        return METALS.stream().flatMap(m -> TOOLS.stream().map(t -> m.id + "_" + t.name)).toList();
    }

    static void register() {
        for (var metal : METALS) for (var tool : TOOLS)
            Wildlife.item(metal.id + "_" + tool.name, () -> tool.factory.apply(metal));
    }
}
