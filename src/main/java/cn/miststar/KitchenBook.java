package cn.miststar;

import java.util.*;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

// 注册完成后才解析物品。服务端与菜单共用同一套厨具分类、配料和成品
final class KitchenBook {
    record Recipe(Cuisine.Dish dish,List<Item> inputs,Item plate,int index) {}

    private final Map<Set<Item>,Recipe> lookup=new HashMap<>();
    private final Set<Item> accepted=new HashSet<>();
    final List<Recipe> recipes;

    private KitchenBook(String station) {
        var list=new ArrayList<Recipe>();
        for (var dish:Cuisine.DISHES) {
            if (!dish.station().equals(station)) continue;
            var inputs=dish.ingredients().stream().map(Kitchen::item).toList();
            var key=Set.copyOf(inputs);
            var item=Kitchen.item(dish.id());
            var recipe=new Recipe(dish,inputs,item,list.size());
            if (key.size()!=inputs.size() || key.size()<3 || key.size()>KitchenCore.INPUTS || key.contains(Items.AIR)
                    || key.contains(Items.BUCKET) || item==Items.AIR || dish.ticks()<=0 || dish.ticks()>Short.MAX_VALUE
                    || lookup.putIfAbsent(key,recipe)!=null) throw new IllegalStateException("Invalid dish "+dish.id());
            list.add(recipe);
            accepted.addAll(inputs);
        }
        if (list.isEmpty()) throw new IllegalStateException("Missing dishes for "+station);
        recipes=List.copyOf(list);
    }

    private static final class Books {
        private static final Map<String,KitchenBook> ALL=new HashMap<>();
        static { for (var station:Kitchen.STATIONS) ALL.put(station,new KitchenBook(station)); }
    }

    static KitchenBook of(String station) { return Books.ALL.get(station); }
    boolean accepts(Item item) { return accepted.contains(item); }

    Recipe match(Container inventory) {
        var key=new HashSet<Item>(8);
        for (int i=0;i<KitchenCore.INPUTS;i++) {
            var input=inventory.getItem(i);
            if (input.isEmpty()) continue;
            if (!key.add(input.getItem()) || input.getCount()>1 && input.hasCraftingRemainingItem()) return null;
        }
        return lookup.get(key);
    }
}
