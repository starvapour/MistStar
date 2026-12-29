package cn.miststar;

import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.interfaces.ISideConfiguration;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

// Mek 的 FE 包装器会同时声明可收可发。只对有电力面板的设备进一步收窄端口方向。
final class MekPowerPort {
    static int filter(BlockEntity entity,Direction side,int roles) {
        if (!(entity instanceof ISideConfiguration machine)) return roles;
        var config=machine.getConfig();
        if (config==null || !config.supports(TransmissionType.ENERGY)) return roles;
        var slot=config.getSlotInfo(TransmissionType.ENERGY,side);
        if (slot==null) return 0;
        return roles & ((slot.canInput()?ConduitEnergy.RECEIVE:0) | (slot.canOutput()?ConduitEnergy.SUPPLY:0));
    }
}
