package cn.miststar;

import cn.miststar.AtlasTree.Node;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// 工作站、图鉴与 JEI 引用同一份食材清单。显示样品只在注册完成后建立一次。
final class CuisineGuide {
    private CuisineGuide() {}

    static Node page() {
        var groups=new Node[Kitchen.STATIONS.size()];
        for (int i=0;i<groups.length;i++) {
            var station=Kitchen.STATIONS.get(i);
            var key="kitchen_"+station;
            var dishes=KitchenBook.of(station).recipes.stream()
                    .map(r->new Node(r.dish().id(),r.plate(),r.dish().id())).toArray(Node[]::new);
            groups[i]=new Node(key,Kitchen.block(station),key,dishes);
        }
        return new Node("tech1_cuisine",Wildlife.get("feast_wild_pot"),null,groups);
    }

    private static final class Index {
        static final Map<String,Sample> ALL=new HashMap<>();
        static {
            for (var stove:Kitchen.STATIONS) for (var recipe:KitchenBook.of(stove).recipes) {
                var dish=recipe.dish();
                var slots=new ItemStack[10];
                java.util.Arrays.fill(slots,ItemStack.EMPTY);
                for (int i=0;i<recipe.inputs().size();i++) slots[i]=new ItemStack(recipe.inputs().get(i));
                slots[5]=new ItemStack(Items.BOWL);
                slots[6]=new ItemStack(Kitchen.block(stove));
                slots[7]=new ItemStack(Items.CHARCOAL);
                if (!stove.equals("skillet")) slots[8]=new ItemStack(Items.WATER_BUCKET);
                slots[9]=new ItemStack(recipe.plate());
                ALL.put(dish.id(),new Sample(slots,time(dish),water(dish)));
            }
        }
    }

    record Sample(ItemStack[] slots,Component time,Component water) {}

    static Sample find(String key) { return key.startsWith("feast_")?Index.ALL.get(key):null; }
    static Component time(Cuisine.Dish d) {
        return Component.translatable("pda.miststar.kitchen_time",d.ticks()/20,d.servings());
    }
    static Component water(Cuisine.Dish d) {
        return Component.translatable(d.station().equals("skillet")?"pda.miststar.kitchen_dry":"pda.miststar.kitchen_wet");
    }
}
