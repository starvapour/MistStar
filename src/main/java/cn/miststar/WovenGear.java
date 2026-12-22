package cn.miststar;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredRegister;

final class WovenGear {
    static final String VINE="heartbind_inner_vine_garment", FOX="shadow_fox_ceremonial_garment";
    private static final ArmorItem.Type CHEST=ArmorItem.Type.CHESTPLATE;
    private static final ResourceLocation[] WEAVE=new ResourceLocation[8];
    static {
        for (int i=0;i<WEAVE.length;i++) WEAVE[i]=Cocoon.id("textures/models/armor/"+FOX+"_layer_1"+(i==0?"":"_"+i)+".png");
    }

    static void register(DeferredRegister<ArmorMaterial> materials) {
        var vine=materials.register(VINE,()->cloth(VINE,Heartbind.SEGMENT,1));
        var fur=materials.register(FOX,()->cloth(FOX,ShadowFox.DROP,2));
        Wildlife.item(VINE,()->new ArmorItem(vine,CHEST,new Item.Properties().durability(48)));
        Wildlife.item(FOX,()->new ArmorItem(fur,CHEST,new Item.Properties().durability(80)) {
            @Override public ResourceLocation getArmorTexture(ItemStack stack,Entity entity,EquipmentSlot slot,ArmorMaterial.Layer layer,boolean inner) {
                return WEAVE[phase(entity.tickCount)];
            }
        });
    }

    // 织纹按穿戴者本身的时间轮转，不增加同步数据
    static int phase(int tick) {return Math.floorMod(tick,80)/10;}

    private static ArmorMaterial cloth(String id,String fiber,int armor) {
        var leather=ArmorMaterials.LEATHER.value();
        return new ArmorMaterial(Map.of(CHEST,armor),leather.enchantmentValue(),leather.equipSound(),
                ()->Ingredient.of(Wildlife.get(fiber)),List.of(new ArmorMaterial.Layer(Cocoon.id(id))),0,0);
    }
}
