package cn.miststar;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

final class StasisCare {
    private static final String SINCE="StasisCareSince",PAUSED="StasisCareTicks";
    private static final int INTERVAL=200;

    // 用游戏总刻数结算，箱子、展示方块和未加载的区块都不需要逐刻访问
    static void start(CompoundTag data,Level level) {
        data.putLong(SINCE,level.getGameTime()-data.getLong(PAUSED));
        data.remove(PAUSED);
    }

    static long cycles(CompoundTag data,Level level) {
        if (data.contains(SINCE) && level!=null) return Math.max(0,level.getGameTime()-data.getLong(SINCE))/INTERVAL;
        return data.getLong(PAUSED)/INTERVAL;
    }

    static void crafted(PlayerEvent.ItemCraftedEvent event) {
        var result=event.getCrafting();
        if (!(event.getEntity() instanceof ServerPlayer player) || !StasisJar.filled(result.getItem())) return;
        // 快速移入背包时事件拿到的是结果副本，实际物品已进入背包
        var inventory=player.getInventory();
        int slot=inventory.findSlotMatchingItem(result);
        transfer(result,player.serverLevel());
        if (slot>=0) inventory.getItem(slot).set(DataComponents.CUSTOM_DATA,result.get(DataComponents.CUSTOM_DATA));
        Wildlife.award(player,"stasis_transfer");
    }

    static void transfer(ItemStack result,ServerLevel level) {
        var view=StasisJar.preview(result);
        boolean active=StasisJar.metal(result)==StasisJar.Metal.EMERALD;
        if (active==view.contains(SINCE) || view.contains("PlayerLook")) return;
        var archive=StasisArchive.get(level);
        var data=archive.find(view.getUUID("StasisToken"));
        if (data==null) return;
        // 取出成品时才切换计时，保留不足一个周期的余数
        if (active && !data.contains(SINCE)) start(data,level);
        if (!active && data.contains(SINCE)) {
            data.putLong(PAUSED,level.getGameTime()-data.getLong(SINCE));
            data.remove(SINCE);
        }
        archive.setDirty();
        CustomData.update(DataComponents.CUSTOM_DATA,result,tag->{
            tag.remove(active?PAUSED:SINCE);
            String key=active?SINCE:PAUSED;
            tag.putLong(key,data.getLong(key));
        });
    }

    static List<MobEffectInstance> effects(LivingEntity mob) {
        return mob.getActiveEffects().stream().sorted(Comparator.<MobEffectInstance>naturalOrder()
                .thenComparing(MobEffectInstance::getDescriptionId)).toList();
    }

    static boolean harmful(MobEffectInstance effect) {
        return effect.getEffect().value().getCategory()==MobEffectCategory.HARMFUL || effect.is(Radiation.EFFECT);
    }

    static void restore(LivingEntity mob,CompoundTag data) {
        long steps=cycles(data,mob.level());
        if (steps==0) return;
        long remaining=steps;
        // 按提示中的顺序解除效果，让实体同时卸下冻伤等效果附带的属性修饰符
        for (var effect:effects(mob)) {
            if (harmful(effect) && mob.removeEffect(effect.getEffect()) && --remaining==0) break;
        }
        mob.setTicksFrozen(0);
        mob.setHealth(mob.getHealth()+steps);
    }
}
