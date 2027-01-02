package cn.miststar;

import java.util.Collection;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class PlantRemains {
    private static final String DRIED="MistStarDried";

    static boolean dried(ItemStack stack) {
        var data=stack.get(DataComponents.CUSTOM_DATA);
        return data!=null && data.copyTag().getBoolean(DRIED);
    }

    @SubscribeEvent
    public static void onDeath(LivingDropsEvent event) {
        var mob=event.getEntity();
        if (mob instanceof RoamingReef) {
            limitFragments(event.getDrops());
            return;
        }
        String id;
        if (mob instanceof Trileaf) id=Trileaf.SPECIMEN;
        else if (mob instanceof BoatLotus) id=BoatLotus.DROP;
        else return;
        // 枯叶仍能入染料配方，生死状态独立于铁砧可改的显示名
        for (var drop:event.getDrops()) {
            if (!drop.getItem().is(Wildlife.get(id))) continue;
            drop.setItem(wither(drop.getItem().copy(),id));
        }
    }

    static ItemStack wither(ItemStack stack,String id) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putBoolean(DRIED,true));
        stack.set(DataComponents.ITEM_NAME,Component.translatable("item.miststar."+id+".dried"));
        return stack;
    }

    static void limitFragments(Collection<ItemEntity> drops) {
        // 抢夺可增加碎片，单次死亡不能凑齐下一座游礁
        int remaining=RoamingReef.PLANT_COST-1;
        var it=drops.iterator();
        while (it.hasNext()) {
            var drop=it.next();
            var stack=drop.getItem();
            if (!stack.is(Wildlife.get(RoamingReef.FRAGMENT))) continue;
            if (remaining==0) {
                it.remove();
                continue;
            }
            if (stack.getCount()>remaining) drop.setItem(stack.copyWithCount(remaining));
            remaining-=drop.getItem().getCount();
        }
    }

    private PlantRemains() {}
}
