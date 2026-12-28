package cn.miststar;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// 成品仍走原版槽位同步，只给本次开窗的玩家发送选项位置与配方标识
record MetalTableChoices(int window,int revision,int index,int count,String recipe) implements CustomPacketPayload {
    private static final Type<MetalTableChoices> TYPE=MiststarPayloads.type("metal_table_choices");

    @Override public Type<MetalTableChoices> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,StreamCodec.composite(
                ByteBufCodecs.VAR_INT,MetalTableChoices::window,ByteBufCodecs.VAR_INT,MetalTableChoices::revision,
                ByteBufCodecs.VAR_INT,MetalTableChoices::index,ByteBufCodecs.VAR_INT,MetalTableChoices::count,
                ByteBufCodecs.STRING_UTF8,MetalTableChoices::recipe,MetalTableChoices::new),
                (message,context)->MetalTableControls.receive(message));
    }
}
