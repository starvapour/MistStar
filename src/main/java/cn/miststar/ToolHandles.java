package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ToolHandles {
    static final DeferredRegister.DataComponents COMPONENTS=DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,"miststar");
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<Unit>> HANDLE=COMPONENTS.registerComponentType(
            "ironbark_handle",builder->builder.persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    private ToolHandles() {}

    public static boolean reinforced(ItemStack stack) {
        return stack.has(HANDLE.get());
    }

    // 锻造时继承的是旧工具的组件，耐久上限必须按新工具的基础值重算
    public static void reinforce(ItemStack stack) {
        int base=stack.getItem().components().get(DataComponents.MAX_DAMAGE);
        stack.set(HANDLE.get(),Unit.INSTANCE);
        stack.set(DataComponents.MAX_DAMAGE,(base*3+1)/2);
    }

    static List<Item> tools() {
        var items=new ArrayList<Item>();
        for (String kind:List.of("sword","pickaxe","axe","shovel","hoe")) {
            for (String tier:List.of("wooden","stone","iron","golden","diamond","netherite"))
                items.add(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(tier+"_"+kind)));
            items.add(Wildlife.get("ironbark_"+kind));
            items.add(Wildlife.get("flowing_crystal_"+kind));
        }
        for (String id:MineralTools.ids()) items.add(Wildlife.get(id));
        items.add(Items.BOW);
        return List.copyOf(items);
    }
}
