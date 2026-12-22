package cn.miststar;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredRegister;

final class SiphonArmor extends ArmorItem {
    static final List<Type> PIECES=List.of(Type.HELMET,Type.CHESTPLATE,Type.LEGGINGS,Type.BOOTS);

    static void register(DeferredRegister<ArmorMaterial> materials) {
        var material=materials.register(SiphonAlgae.ID,()->{
            var iron=ArmorMaterials.IRON.value();
            return new ArmorMaterial(iron.defense(),iron.enchantmentValue(),iron.equipSound(),
                    ()->Ingredient.of(Wildlife.get(SiphonAlgae.LAMINATE)),
                    List.of(new ArmorMaterial.Layer(Cocoon.id(SiphonAlgae.ID))),iron.toughness(),iron.knockbackResistance());
        });
        for (var type:PIECES)
            Wildlife.item(id(type),()->new SiphonArmor(material,type));
    }

    static String id(Type type) { return SiphonAlgae.ID+"_"+type.getName(); }

    private SiphonArmor(net.minecraft.core.Holder<ArmorMaterial> material,Type type) {
        super(material,type,new Item.Properties().durability(type.getDurability(15)));
    }

    static boolean complete(LivingEntity wearer) {
        for (var type:PIECES)
            if (!(wearer.getItemBySlot(type.getSlot()).getItem() instanceof SiphonArmor piece) || piece.getType()!=type) return false;
        return true;
    }
}
