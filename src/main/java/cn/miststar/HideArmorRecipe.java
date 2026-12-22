package cn.miststar;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid="miststar")
public final class HideArmorRecipe extends ShapedRecipe {
    private static final RecipeSerializer<HideArmorRecipe> SERIALIZER=new RecipeSerializer<>() {
        private final MapCodec<HideArmorRecipe> codec=ShapedRecipe.Serializer.CODEC.xmap(HideArmorRecipe::new,r->r.base);
        private final StreamCodec<RegistryFriendlyByteBuf,HideArmorRecipe> network=
                ShapedRecipe.Serializer.STREAM_CODEC.map(HideArmorRecipe::new,r->r.base);

        @Override public MapCodec<HideArmorRecipe> codec() { return codec; }
        @Override public StreamCodec<RegistryFriendlyByteBuf,HideArmorRecipe> streamCodec() { return network; }
    };

    @SubscribeEvent public static void register(RegisterEvent event) {
        event.register(Registries.RECIPE_SERIALIZER,Cocoon.id("mixed_hide_armor"),()->SERIALIZER);
    }

    // 保留原始图案和字符表，以便按原版格式重新编码及同步配方书
    private final ShapedRecipe base;
    private HideArmorRecipe(ShapedRecipe base) {
        super(base.getGroup(),base.category(),
                new ShapedRecipePattern(base.getWidth(),base.getHeight(),base.getIngredients(),Optional.empty()),
                base.getResultItem(RegistryAccess.EMPTY),base.showNotification());
        this.base=base;
    }

    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER; }

    @Override public boolean matches(CraftingInput grid,Level level) {
        if (!super.matches(grid,level)) return false;
        Item first=null;
        for (var stack:grid.items()) {
            if (stack.isEmpty()) continue;
            if (first==null) first=stack.getItem();
            else if (!stack.is(first)) return true;
        }
        // 单种成品革交给各自的配方，其他模组的通用革仍可单独使用
        if (first==Items.LEATHER) return false;
        for (var hide:HideArmor.Hide.values()) if (first==hide.leather()) return false;
        return true;
    }
}
