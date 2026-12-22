package cn.miststar;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class NpcBubble {
    enum Mode { bubble_and_chat, chat_only, bubble_only }
    static ModConfigSpec.EnumValue<Mode> mode;
    static void register(ModConfigSpec.Builder config) {
        mode = config.defineEnum("npcDialogue", Mode.bubble_and_chat);
    }

    static boolean say(LanxingNpc npc, Component text, ServerPlayer listener) {
        var data = npc.getEntityData();
        long now = npc.level().getGameTime();
        if (data.get(LanxingNpc.BUBBLE_END) > now && data.get(LanxingNpc.BUBBLE_TEXT).equals(text)) return false;
        data.set(LanxingNpc.BUBBLE_TEXT, text);
        data.set(LanxingNpc.BUBBLE_LISTENER, listener == null ? 0 : listener.getId());
        data.set(LanxingNpc.BUBBLE_END, now + 80);
        return true;
    }

    // 私聊不进入实体同步数据，只有收件人的客户端可以将其切换为头顶显示
    record Message(int id, Component name, Component text) implements CustomPacketPayload {
        static final Type<Message> TYPE = MiststarPayloads.type("npc_dialogue");
        @Override public Type<Message> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        var component = ComponentSerialization.TRUSTED_CONTEXT_FREE_STREAM_CODEC;
        registrar.playToClient(Message.TYPE, StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Message::id, component, Message::name, component, Message::text, Message::new),
                (msg, ctx) -> NpcBubbleView.receive(msg));
    }

    static void tell(LanxingNpc npc, ServerPlayer listener, Component text) {
        if (listener.connection != null)
            PacketDistributor.sendToPlayer(listener, new Message(npc.getId(), npc.getDisplayName(), text));
    }
}
