package cn.miststar;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

final class FishNursery {
    static final String REST="MiststarRestUntil", YOUNG="MiststarYoung";
    private FishNursery() {}

    // 冷却按世界时间走，幼体在桶里暂停成长。只复制这两项，不带入上次投喂的配对状态。
    static void save(Mob fish,ItemStack bucket) {
        var data=fish.getPersistentData();
        long until=data.getLong(REST);
        int remaining=data.getInt(YOUNG);
        if (until<=0 && remaining<=0) return;
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,bucket,tag->{
            if (until>0) tag.putLong(REST,until);
            if (remaining>0) tag.putInt(YOUNG,remaining);
        });
    }

    static void load(Mob fish,CompoundTag tag) {
        long until=tag.getLong(REST);
        int remaining=tag.getInt(YOUNG);
        if (until>0) fish.getPersistentData().putLong(REST,until);
        if (remaining>0) Husbandry.young(fish,remaining);
    }
}
