package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid="miststar")
record AccidentEffects(BlockPos pos) implements CustomPacketPayload {
    private static final Type<AccidentEffects> TYPE=MiststarPayloads.type("reactor_burst");
    @Override public Type<AccidentEffects> type() { return TYPE; }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,StreamCodec.composite(BlockPos.STREAM_CODEC,
                AccidentEffects::pos,AccidentEffects::new),(message,context)->AccidentEffectsView.receive(message.pos));
    }

    // 每次事故只同步一次堆心坐标，不发送物理爆炸包
    static void burst(ServerLevel level,BlockPos pos) {
        var center=pos.getCenter();
        PacketDistributor.sendToPlayersNear(level,null,center.x,center.y,center.z,128,new AccidentEffects(pos.immutable()));
    }
}
