package cn.miststar;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class CrystalGear {
    static final String COAT="sunback_winter_cloak";
    static final List<String> KEYS=List.of("sword","pickaxe","axe","shovel","hoe","helmet","chestplate","leggings","boots");
    static String id(String kind) { return "flowing_crystal_"+kind; }
    static boolean gear(String name) { return name.startsWith("flowing_crystal_") && KEYS.contains(name.substring(16)); }

    private static final Tier TIER=new Tier() {
        public int getUses() { return Tiers.NETHERITE.getUses(); }
        public float getSpeed() { return Tiers.NETHERITE.getSpeed(); }
        public float getAttackDamageBonus() { return Tiers.NETHERITE.getAttackDamageBonus(); }
        public int getEnchantmentValue() { return Tiers.NETHERITE.getEnchantmentValue(); }
        public net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> getIncorrectBlocksForDrops() {
            return Tiers.NETHERITE.getIncorrectBlocksForDrops();
        }
        public Ingredient getRepairIngredient() { return Ingredient.of(Wildlife.get(FlowingCrystal.SHARD)); }
    };

    private static Item.Properties like(Item prototype) {
        return new Item.Properties().fireResistant().attributes(prototype.components().get(DataComponents.ATTRIBUTE_MODIFIERS));
    }

    static void register(IEventBus bus) {
        var materials=DeferredRegister.create(Registries.ARMOR_MATERIAL,"miststar");
        var crystal=materials.register(FlowingCrystal.ID,()->{
            var n=ArmorMaterials.NETHERITE.value();
            var defense=new EnumMap<ArmorItem.Type,Integer>(ArmorItem.Type.class);
            defense.putAll(n.defense());
            defense.merge(ArmorItem.Type.CHESTPLATE,1,Integer::sum);
            defense.merge(ArmorItem.Type.LEGGINGS,1,Integer::sum);
            return new ArmorMaterial(defense,n.enchantmentValue(),n.equipSound(),
                    ()->Ingredient.of(Wildlife.get(FlowingCrystal.SHARD)),List.of(new ArmorMaterial.Layer(
                    ResourceLocation.fromNamespaceAndPath("miststar",FlowingCrystal.ID))),n.toughness(),n.knockbackResistance());
        });
        var hide=materials.register(COAT,()->{
            var leather=ArmorMaterials.LEATHER.value();
            return new ArmorMaterial(leather.defense(),leather.enchantmentValue(),leather.equipSound(),
                    ()->Ingredient.of(Wildlife.get("sunback_leather")),List.of(new ArmorMaterial.Layer(
                    ResourceLocation.fromNamespaceAndPath("miststar",COAT))),leather.toughness(),leather.knockbackResistance());
        });
        WovenGear.register(materials);
        HideArmor.register(materials);
        SiphonArmor.register(materials);
        LeadArmor.register(materials);
        DiveSuit.register(materials,bus);
        Suit.register(materials,bus);
        var bark=materials.register("ironbark",()->{
            var iron=ArmorMaterials.IRON.value();
            var defense=Map.of(ArmorItem.Type.HELMET,2,ArmorItem.Type.CHESTPLATE,5,ArmorItem.Type.LEGGINGS,4,ArmorItem.Type.BOOTS,2);
            return new ArmorMaterial(defense,10,iron.equipSound(),()->Ingredient.of(Wildlife.get(Ironbark.INGOT)),
                    List.of(new ArmorMaterial.Layer(Cocoon.id("ironbark"))),0,0);
        });
        for (var type:SiphonArmor.PIECES)
            Wildlife.item("ironbark_"+type.getName(),()->new ArmorItem(bark,type,new Item.Properties().durability(type.getDurability(12))));
        materials.register(bus);
        Wildlife.item(COAT,()->new ArmorItem(hide,ArmorItem.Type.CHESTPLATE,
                new Item.Properties().durability(Items.LEATHER_CHESTPLATE.getDefaultInstance().getMaxDamage())));
        Wildlife.item(FlowingCrystal.SHARD,()->new Item(new Item.Properties().fireResistant()));
        Wildlife.item(id("sword"),()->new SwordItem(TIER,like(Items.NETHERITE_SWORD)));
        Wildlife.item(id("pickaxe"),()->new PickaxeItem(TIER,like(Items.NETHERITE_PICKAXE)));
        Wildlife.item(id("axe"),()->new AxeItem(TIER,like(Items.NETHERITE_AXE)));
        Wildlife.item(id("shovel"),()->new ShovelItem(TIER,like(Items.NETHERITE_SHOVEL)));
        Wildlife.item(id("hoe"),()->new HoeItem(TIER,like(Items.NETHERITE_HOE)));
        for (var type:List.of(ArmorItem.Type.HELMET,ArmorItem.Type.CHESTPLATE,ArmorItem.Type.LEGGINGS,ArmorItem.Type.BOOTS))
            Wildlife.item(id(type.getName()),()->new ArmorItem(crystal,type,
                    new Item.Properties().fireResistant().durability(type.getDurability(37))));
    }
}
