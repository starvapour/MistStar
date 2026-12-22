package cn.miststar;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid="miststar")
public final class HideArmor extends ArmorItem {
    enum Hide {
        SNOWDISC("snowdisc_quadruped_leather",false),
        SUNBACK("sunback_leather",false),
        LEAFBACK("leafback_leather",false),
        BELLHART("bellhart_leather",false),
        VOLT_RUNNER("volt_runner_leather",true),
        WHITE_RIDGE("white_ridge_leather",false),
        ROOST("roost_leather",true),
        HONG_TURTLE("hong_turtle_hide",true),
        SWELLBACK_WHALE("swellback_whale_observation",true),
        STONEHIDE("stonehide_molt",true),
        BURROW_TRAP("burrow_trap_beast_observation",true),
        FURBALL("furball_hide",false);

        private final ResourceLocation source;
        private final String key;
        private final boolean bonus;

        Hide(String source,boolean bonus) {
            this.source=Cocoon.id(source);
            this.key=name().toLowerCase(Locale.ROOT);
            this.bonus=bonus;
        }

        Item leather() { return BuiltInRegistries.ITEM.getOptional(source).orElseThrow(); }
        String id(Type type) { return key+"_hide_"+type.getName(); }

        boolean complete(LivingEntity wearer) {
            for (var type:SiphonArmor.PIECES)
                if (!(wearer.getItemBySlot(type.getSlot()).getItem() instanceof HideArmor piece)
                        || piece.hide!=this || piece.getType()!=type) return false;
            return true;
        }
    }

    private final Hide hide;

    static void register(DeferredRegister<ArmorMaterial> materials) {
        for (var hide:Hide.values()) {
            String name=hide.key+"_hide";
            var material=materials.register(name,()->{
                var leather=ArmorMaterials.LEATHER.value();
                var id=Cocoon.id(name);
                return new ArmorMaterial(leather.defense(),leather.enchantmentValue(),leather.equipSound(),
                        ()->Ingredient.of(hide.leather()),
                        List.of(new ArmorMaterial.Layer(id,"",true),new ArmorMaterial.Layer(id,"_overlay",false)),
                        leather.toughness(),leather.knockbackResistance());
            });
            for (var type:SiphonArmor.PIECES)
                Wildlife.item(hide.id(type),()->new HideArmor(material,type,hide));
        }
    }

    @SubscribeEvent public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(()->{
            for (var hide:Hide.values()) for (var type:SiphonArmor.PIECES)
                CauldronInteraction.WATER.map().put(Wildlife.get(hide.id(type)),CauldronInteraction.DYED_ITEM);
        });
    }

    private HideArmor(Holder<ArmorMaterial> material,Type type,Hide hide) {
        super(material,type,new Item.Properties().durability(type.getDurability(5)));
        this.hide=hide;
    }

    @Override public boolean canWalkOnPowderedSnow(ItemStack stack,LivingEntity wearer) {
        return getType()==Type.BOOTS;
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        if (hide.bonus) lines.add(Component.translatable("tooltip.miststar.hide_armor."+hide.key).withStyle(ChatFormatting.AQUA));
    }
}
