package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid="miststar")
record ResearchBurst(BlockPos pos) implements CustomPacketPayload {
    private static final Type<ResearchBurst> TYPE=MiststarPayloads.type("containment_burst");
    @Override public Type<ResearchBurst> type() { return TYPE; }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,StreamCodec.composite(BlockPos.STREAM_CODEC,
                ResearchBurst::pos,ResearchBurst::new),(message,context)->ResearchBurstView.receive(message.pos));
    }

    static void detonate(ServerLevel level,BlockPos root,Direction front) {
        var pos=root.relative(front.getOpposite(),2).above(3);
        var center=pos.getCenter();
        PacketDistributor.sendToPlayersNear(level,null,center.x,center.y,center.z,128,new ResearchBurst(pos.immutable()));
        for (var player:List.copyOf(level.players()))
            if (player.isAlive() && !player.isSpectator() && !player.isCreative() && player.distanceToSqr(center)<=2500)
                player.kill();
    }
}
