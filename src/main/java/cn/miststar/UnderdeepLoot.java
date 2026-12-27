package cn.miststar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

final class UnderdeepLoot {
    record Policy(boolean enabled,double placementMultiplier,double quantityMultiplier,
                  int maxChests,int maxItems,int maxPerItem,Set<String> banned) {
        Policy { banned=Set.copyOf(banned); }

        boolean active() {
            return enabled && placementMultiplier>0 && quantityMultiplier>0 && maxChests>0 && maxItems>0 && maxPerItem>0;
        }

        boolean place(int index,RandomSource random) {
            return active() && index>=0 && index<Math.min(3,maxChests) && random.nextDouble()<placementMultiplier;
        }

        boolean allows(Item item) {
            var key=BuiltInRegistries.ITEM.getKey(item);
            return !banned.contains(key.toString()) && !(key.getNamespace().equals("miststar") && banned.contains(key.getPath()));
        }
    }

    private record Tier(int minRolls,int maxRolls,int cap) {}
    private record Drop(Item item,int weight,int min,int max) {
        int room(Policy policy,Map<Item,Integer> amounts) {
            if (!policy.allows(item)) return 0;
            return Math.min(6,Math.min(policy.maxPerItem,item.getDefaultMaxStackSize()))-amounts.getOrDefault(item,0);
        }
    }
    private static final Policy RULES=CityLoot.underdeepPolicy();
    private static final List<Tier> TIERS=List.of(
            new Tier(1,1,6),new Tier(1,2,8),new Tier(2,2,9),new Tier(2,3,11));
    private static final List<Drop> SUPPLY=List.of(
            new Drop(Items.TORCH,5,2,4),new Drop(Items.FLINT,3,1,2),new Drop(Items.CHARCOAL,2,1,2));
    private static final Map<String,List<Drop>> POOLS=Map.of(
            "salt",List.of(new Drop(Wildlife.get("rock_salt"),5,1,2),new Drop(Items.CLAY_BALL,3,1,2),new Drop(Items.IRON_NUGGET,2,1,3)),
            "glare",List.of(new Drop(Wildlife.get("raw_aluminum"),3,1,1),new Drop(Items.COPPER_INGOT,2,1,1),new Drop(Items.IRON_NUGGET,5,2,3)),
            "coal",List.of(new Drop(Wildlife.get("lignite_coal"),6,1,3),new Drop(Wildlife.get("raw_tin"),3,1,1),new Drop(Items.IRON_NUGGET,1,2,4)),
            "rail",List.of(new Drop(Items.RAIL,5,2,4),new Drop(Items.IRON_NUGGET,4,2,3),new Drop(Items.IRON_INGOT,1,1,1)),
            "dive",List.of(new Drop(Wildlife.get("dried_ribbonweed"),5,1,3),new Drop(Items.COPPER_INGOT,3,1,2),new Drop(Items.IRON_NUGGET,2,2,4)),
            "silver",List.of(new Drop(Wildlife.get("raw_silver"),2,1,1),new Drop(Items.COPPER_INGOT,4,1,2),new Drop(Items.IRON_NUGGET,4,2,4)),
            "frost",List.of(new Drop(Wildlife.get("fluorite"),3,1,1),new Drop(Items.IRON_NUGGET,4,2,3),new Drop(Items.CHARCOAL,3,1,3)),
            "winch",List.of(new Drop(Items.IRON_INGOT,3,1,1),new Drop(Wildlife.get("raw_zinc"),4,1,2),new Drop(Items.COPPER_INGOT,3,1,2)));

    // 箱号由遗址布局固定，从零起算，不受相邻区块生成先后影响
    static boolean place(int index,RandomSource random) { return RULES.place(index,random); }

    static void fill(ChestBlockEntity chest,String site,String pool,int rank,RandomSource random) {
        if (chest.getLootTable()!=null || chest.getCustomName()!=null || !chest.isEmpty()) return;
        var amounts=roll(pool,rank,random,RULES);
        if (amounts.isEmpty()) return;
        int free=chest.getContainerSize();
        var slots=new int[free];
        for (int i=0;i<free;i++) slots[i]=i;
        var stacks=NonNullList.withSize(free,ItemStack.EMPTY);
        for (var entry:amounts.entrySet()) {
            int pick=random.nextInt(free);
            stacks.set(slots[pick],new ItemStack(entry.getKey(),entry.getValue()));
            slots[pick]=slots[--free];
        }
        // 新箱随生成区块一并保存，直接写入普通物品栏，避免逐格触发邻块更新
        var box=new ItemStack(Items.CHEST);
        box.set(DataComponents.CUSTOM_NAME,Component.translatable("atlas.miststar."+site));
        box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(stacks));
        chest.applyComponentsFromItemStack(box);
    }

    static Map<Item,Integer> roll(String pool,int rank,RandomSource random,Policy policy) {
        var local=POOLS.get(pool);
        if (!policy.active() || local==null || rank<1 || rank>TIERS.size()) return Map.of();
        var tier=TIERS.get(rank-1);
        int remaining=Math.min(tier.cap,policy.maxItems);
        var amounts=new LinkedHashMap<Item,Integer>();
        int rolls=random.nextIntBetweenInclusive(tier.minRolls,tier.maxRolls);
        int[] room=new int[Math.max(SUPPLY.size(),local.size())];
        // 公共补给和地区池共用累计件数，霜缝两次抽中的木炭也只占一个槽
        for (int i=0;i<=rolls && remaining>0;i++) {
            var choices=i==0?SUPPLY:local;
            int weight=0;
            for (int j=0;j<choices.size();j++) {
                var drop=choices.get(j);
                room[j]=drop.room(policy,amounts);
                if (room[j]>0) weight+=drop.weight;
            }
            if (weight==0) continue;
            int pick=random.nextInt(weight);
            for (int j=0;j<choices.size();j++) {
                var drop=choices.get(j);
                if (room[j]<=0 || (pick-=drop.weight)>=0) continue;
                double scaled=random.nextIntBetweenInclusive(drop.min,drop.max)*policy.quantityMultiplier;
                int amount=Math.min(Math.min(room[j],remaining),(int)(scaled+random.nextDouble()));
                if (amount>0) amounts.merge(drop.item,amount,Integer::sum);
                remaining-=amount;
                break;
            }
        }
        return amounts;
    }
}
