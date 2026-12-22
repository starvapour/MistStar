package cn.miststar;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandler;

// 可选桥接只读取真实戒指槽，不读取外观槽，不让主模组链接 Curios 类
final class WornRing {
    private record Access(Method inventory,Method handler,Method stacks,Method active) {}
    private static final Access API=resolve();

    private static Access resolve() {
        if (!ModList.get().isLoaded("curios")) return null;
        try {
            String api="top.theillusivec4.curios.api.";
            var slots=Class.forName(api+"type.inventory.ICurioStacksHandler");
            return new Access(Class.forName(api+"CuriosApi").getMethod("getCuriosInventory",LivingEntity.class),
                    Class.forName(api+"type.capability.ICuriosItemHandler").getMethod("getStacksHandler",String.class),
                    slots.getMethod("getStacks"),slots.getMethod("getActiveStates"));
        } catch (ReflectiveOperationException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Curios ring API unavailable",e);
            return null;
        }
    }

    static IItemHandler slots(LivingEntity player) {
        if (API==null) return null;
        try {
            var handler=handler(player);
            return handler==null?null:(IItemHandler)API.stacks.invoke(handler);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object handler(LivingEntity player) throws ReflectiveOperationException {
        var inventory=(Optional<?>)API.inventory.invoke(null,player);
        return inventory.isEmpty()?null:((Optional<?>)API.handler.invoke(inventory.get(),"ring")).orElse(null);
    }

    static ItemStack find(LivingEntity player) {
        if (API==null) return ItemStack.EMPTY;
        try {
            var handler=handler(player);
            if (handler==null) return ItemStack.EMPTY;
            var stacks=(IItemHandler)API.stacks.invoke(handler);
            var active=(List<?>)API.active.invoke(handler);
            for (int i=0;i<stacks.getSlots();i++) {
                if (i<active.size() && Boolean.FALSE.equals(active.get(i))) continue;
                var stack=stacks.getStackInSlot(i);
                if (stack.getItem() instanceof RiftRing) return stack;
            }
        } catch (ReflectiveOperationException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot inspect equipped rings",e);
        }
        return ItemStack.EMPTY;
    }
}
