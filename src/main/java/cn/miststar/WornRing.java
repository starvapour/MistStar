package cn.miststar;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

// 只在 Curios 存在时解析接口，公共类签名不依赖其运行库
final class WornRing {
    // 戒指专位优先，随后是通用位，最后才使用额外允许佩戴光戒的类别
    private static final int[] ORDER={7,8,0,1,2,3,4,5,6,9,10,11};
    private static final String[] TYPES=Arrays.stream(ORDER).mapToObj(AccessoryMenu::type).distinct().toArray(String[]::new);
    private static final String[] GLOVE_TYPES={"hands","curio"};
    private record Access(Method inventory,Method groups,Method stacks,Method active,Method renders,
                          Method canToggle,Method updating) {}
    private record Group(Object handler,IItemHandler items,List<?> active,List<?> renders) {
        boolean enabled(int i) {
            return i<items.getSlots() && i<active.size() && Boolean.TRUE.equals(active.get(i));
        }
        boolean visible(int i) { return i<renders.size() && Boolean.TRUE.equals(renders.get(i)); }
    }
    private record Match(String type,int index,ItemStack stack) {}
    private static final Access API=resolve();

    private static Access resolve() {
        if (Accessories.builtin()) return null;
        try {
            String api="top.theillusivec4.curios.api.";
            var slots=Class.forName(api+"type.inventory.ICurioStacksHandler");
            var inventory=Class.forName(api+"type.capability.ICuriosItemHandler");
            return new Access(Class.forName(api+"CuriosApi").getMethod("getCuriosInventory",LivingEntity.class),
                    inventory.getMethod("getCurios"),slots.getMethod("getStacks"),slots.getMethod("getActiveStates"),
                    slots.getMethod("getRenders"),slots.getMethod("canToggleRendering"),inventory.getMethod("getUpdatingInventories"));
        } catch (ReflectiveOperationException | LinkageError e) {
            com.mojang.logging.LogUtils.getLogger().warn("Curios ring API unavailable",e);
            return null;
        }
    }

    private record External(Object inventory,Map<?,?> groups) {
        Group group(String name) {
            var handler=groups.get(name);
            if (handler==null) return null;
            try {
                return new Group(handler,(IItemHandler)API.stacks.invoke(handler),(List<?>)API.active.invoke(handler),
                        (List<?>)API.renders.invoke(handler));
            } catch (ReflectiveOperationException | ClassCastException | LinkageError e) {
                com.mojang.logging.LogUtils.getLogger().warn("Cannot inspect Curios slot group {}",name,e);
                return null;
            }
        }

        // 只改本次迁入的槽，Curios 下一次实体刻会连同 Renders 一起推送此组
        @SuppressWarnings("unchecked")
        void show(Group group,int index,boolean visible) {
            if (group.visible(index)==visible || index>=group.renders.size()) return;
            try {
                if (!Boolean.TRUE.equals(API.canToggle.invoke(group.handler))) return;
                var updates=(Set<Object>)API.updating.invoke(inventory);
                ((List<Boolean>)group.renders).set(index,visible);
                updates.add(group.handler);
            } catch (ReflectiveOperationException | ClassCastException | UnsupportedOperationException | LinkageError e) {
                com.mojang.logging.LogUtils.getLogger().warn("Cannot transfer Curios slot visibility",e);
            }
        }
    }

    private static External external(ServerPlayer player) {
        if (API==null) return null;
        try {
            var inventory=(Optional<?>)API.inventory.invoke(null,player);
            return inventory.isEmpty()?null:new External(inventory.get(),(Map<?,?>)API.groups.invoke(inventory.get()));
        } catch (ReflectiveOperationException | ClassCastException | LinkageError e) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot inspect Curios ring slots",e);
            return null;
        }
    }

    static IItemHandler slots(ServerPlayer player) { return slots(player,"ring"); }

    static IItemHandler slots(ServerPlayer player,String name) {
        var gear=external(player);
        var group=gear==null?null:gear.group(name);
        return group==null?null:group.items;
    }

    // 每次只迁入一件，允许第三方饰品，装备校验与事件由功能槽的 insertItem 执行
    static boolean equip(ServerPlayer player,String type,int preferred,ItemStack stack,boolean visible) {
        if (stack.getCount()!=1) return false;
        var gear=external(player);
        if (gear==null) return false;
        var group=gear.group(type);
        if (group==null) return false;
        // 同部位有多个槽时保留原来的位置。外部栏缩容或目标已占用时再考虑其他空槽
        for (int attempt=-1;attempt<group.items.getSlots();attempt++) {
            if (attempt==preferred) continue;
            int i=attempt<0?preferred:attempt;
            if (!group.enabled(i) || !group.items.getStackInSlot(i).isEmpty()) continue;
            if (!group.items.insertItem(i,stack.copy(),true).isEmpty()) continue;
            if (!group.enabled(i) || !group.items.getStackInSlot(i).isEmpty()) continue;
            if (!group.items.insertItem(i,stack.copy(),false).isEmpty()) continue;
            gear.show(group,i,visible);
            return true;
        }
        return false;
    }

    private static Match select(ServerPlayer player,boolean visible) {
        return select(player,visible,RiftRing.class,TYPES);
    }

    static boolean gloves(ServerPlayer player,boolean visible) {
        return select(player,visible,DiveSuit.Gloves.class,GLOVE_TYPES)!=null;
    }

    private static Match select(ServerPlayer player,boolean visible,Class<? extends Item> kind,String[] types) {
        if (Accessories.builtin()) {
            var store=Accessories.storage(player);
            for (int i:ORDER) {
                var stack=store.getItem(i);
                if (kind.isInstance(stack.getItem()) && AccessoryMenu.accepts(i,stack) && (!visible || store.visible(i)))
                    return new Match(AccessoryMenu.type(i),i,stack);
            }
            return null;
        }
        var gear=external(player);
        if (gear==null) return null;
        for (var type:types) {
            var group=gear.group(type);
            if (group==null) continue;
            for (int i=0;i<group.items.getSlots();i++) {
                if (!group.enabled(i) || visible && !group.visible(i)) continue;
                var stack=group.items.getStackInSlot(i);
                if (kind.isInstance(stack.getItem())) return new Match(type,i,stack);
            }
        }
        return null;
    }

    // 镶嵌期间固定为同一槽中的同一件物品，其他槽即使有相同光戒也不能接管菜单
    static Supplier<ItemStack> source(ServerPlayer player) {
        var match=select(player,false);
        if (match==null) return ()->ItemStack.EMPTY;
        return ()->{
            int i=match.index;
            if (match.stack.isEmpty()) return ItemStack.EMPTY;
            if (Accessories.builtin())
                return Accessories.storage(player).getItem(i)==match.stack && AccessoryMenu.accepts(i,match.stack)
                        ?match.stack:ItemStack.EMPTY;
            var gear=external(player);
            var group=gear==null?null:gear.group(match.type);
            return group!=null && group.enabled(i) && group.items.getStackInSlot(i)==match.stack?match.stack:ItemStack.EMPTY;
        };
    }

    static ItemStack find(ServerPlayer player) {
        var match=select(player,false);
        return match==null?ItemStack.EMPTY:match.stack;
    }

    static ItemStack visibleRing(ServerPlayer player) {
        var match=select(player,true);
        return match==null?ItemStack.EMPTY:match.stack;
    }
}
