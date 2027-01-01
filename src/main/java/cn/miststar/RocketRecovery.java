package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

final class RocketRecovery {
    private static final String PAD_ID="miststar:pad_id",POSITION="miststar:pad_position";

    private RocketRecovery() {}

    // 只有驾驶员携带本航次的回收凭证，原地重建的发射台不接收前一台的箭段
    static void capture(RocketCore pad,CompoundTag record) {
        var data=pad.getPersistentData();
        if (!data.hasUUID(PAD_ID)) {
            data.putUUID(PAD_ID,UUID.randomUUID());
            pad.setChanged();
        }
        record.putUUID(PAD_ID,data.getUUID(PAD_ID));
        record.putLong(POSITION,pad.getBlockPos().asLong());
    }

    private static RocketCore original(ServerPlayer player,CompoundTag record) {
        var key=ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(record.getString("world")));
        var level=player.server.getLevel(key);
        var pos=BlockPos.of(record.getLong(POSITION));
        if (level==null || !level.getWorldBorder().isWithinBounds(pos)
                || !(level.getChunkAt(pos).getBlockEntity(pos) instanceof RocketCore pad) || !pad.pad || pad.isRemoved()) return null;
        var data=pad.getPersistentData();
        return data.hasUUID(PAD_ID) && data.getUUID(PAD_ID).equals(record.getUUID(PAD_ID))?pad:null;
    }

    static boolean arrived(ServerPlayer player,CompoundTag record) { return recover(player,record,false); }
    static void diverted(ServerPlayer player,CompoundTag record) { recover(player,record,true); }

    private static boolean recover(ServerPlayer player,CompoundTag record,boolean diverted) {
        if (!record.hasUUID(PAD_ID)) return false;
        var pad=original(player,record);
        record.remove(PAD_ID);
        boolean overflow=false;
        for (String id:RocketPlan.STAGES) {
            if (!diverted && id.equals(Rocket.LANDER)) continue;
            var part=new ItemStack(Rocket.get(id));
            if (pad!=null) part=ItemHandlerHelper.insertItemStacked(pad.items,part,false);
            if (part.isEmpty()) continue;
            overflow=true;
            LanderRecovery.deliver(player,part);
        }
        player.displayClientMessage(Rocket.text(overflow?"recovery_overflow":"recovered_stages"),false);
        return overflow;
    }
}
