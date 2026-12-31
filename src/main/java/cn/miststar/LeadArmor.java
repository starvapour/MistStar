package cn.miststar;

import cn.miststar.weather.WeatherKind;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredRegister;

final class LeadArmor extends ArmorItem {
    private static final int DURABILITY=180;
    private static final String FRACTION="miststar_lead_wear";

    static void register(DeferredRegister<ArmorMaterial> materials) {
        var lead=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("c","ingots/lead"));
        var material=materials.register("lead",()->{
            var base=ArmorMaterials.CHAIN.value();
            return new ArmorMaterial(base.defense(),base.enchantmentValue(),ArmorMaterials.IRON.value().equipSound(),
                    ()->Ingredient.of(lead),List.of(new ArmorMaterial.Layer(Cocoon.id("lead"))),0,0);
        });
        for (var type:SiphonArmor.PIECES)
            Wildlife.item("lead_"+type.getName(),()->new LeadArmor(material,type));
    }

    private LeadArmor(Holder<ArmorMaterial> material,Type type) {
        super(material,type,new Item.Properties().durability(DURABILITY));
    }

    static boolean complete(ServerPlayer player) {
        for (var type:SiphonArmor.PIECES) {
            var stack=player.getItemBySlot(type.getSlot());
            if (!(stack.getItem() instanceof LeadArmor piece) || piece.getType()!=type
                    || stack.getDamageValue()>=stack.getMaxDamage()) return false;
        }
        return true;
    }

    static boolean shield(ServerPlayer player) {
        if (!complete(player)) return false;
        Radiation.clear(player);
        if (player.isCreative() || player.isSpectator()) return true;
        Wildlife.award(player,"lead_suit_entry");
        // 不足一点的磨损留给下次结算，离开辐射区或缺件时暂停
        int ticks=WeatherKind.RADIATION.leadProtectionSeconds.get()*20;
        var data=player.getPersistentData();
        int wear=data.getInt(FRACTION)%ticks+DURABILITY;
        data.putInt(FRACTION,wear%ticks);
        if (wear>=ticks) for (var type:SiphonArmor.PIECES)
            player.getItemBySlot(type.getSlot()).hurtAndBreak(wear/ticks,player,type.getSlot());
        return true;
    }
}
