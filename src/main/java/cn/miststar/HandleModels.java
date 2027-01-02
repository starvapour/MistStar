package cn.miststar;

import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class HandleModels {
    private static ModelResourceLocation handle(ResourceLocation item) {
        return new ModelResourceLocation(Cocoon.id("item/ironbark_handle/"+item.getPath()),"standalone");
    }

    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event) {
        for (var item:ToolHandles.tools()) event.register(handle(BuiltInRegistries.ITEM.getKey(item)));
    }

    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event) {
        var models=event.getModels();
        for (var item:ToolHandles.tools()) {
            var id=BuiltInRegistries.ITEM.getKey(item);
            var variant=models.get(handle(id));
            models.computeIfPresent(new ModelResourceLocation(id,"inventory"),(key,base)->new ToolModel(base,variant));
        }
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (ToolHandles.reinforced(event.getItemStack()))
            event.getToolTip().add(Component.translatable("tooltip.miststar.ironbark_handle").withStyle(ChatFormatting.AQUA));
    }

    private static final class ToolModel extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides variants;

        ToolModel(BakedModel base,BakedModel variant) {
            super(base);
            // 两种弓身分别解析自己的拉弓帧
            variants=new ItemOverrides() {
                @Override public BakedModel resolve(BakedModel model,ItemStack stack,ClientLevel level,LivingEntity user,int seed) {
                    var selected=ToolHandles.reinforced(stack)?variant:base;
                    return selected.getOverrides().resolve(selected,stack,level,user,seed);
                }
            };
        }

        @Override public ItemOverrides getOverrides() { return variants; }
    }
}
