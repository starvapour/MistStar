package cn.miststar;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid="miststar")
final class SpinningPackets {
    private record Control(int hook,int mode) implements CustomPacketPayload {
        static final Type<Control> TYPE=MiststarPayloads.type("spinning_control");
        @Override public Type<Control> type() { return TYPE; }
    }

    record Gauge(int hook,int tension,int line,int stamina,int side,double x,double y,double z) implements CustomPacketPayload {
        static final Type<Gauge> TYPE=MiststarPayloads.type("spinning_gauge");
        @Override public Type<Gauge> type() { return TYPE; }
    }

    private record Plunge() implements CustomPacketPayload {
        static final Type<Plunge> TYPE=MiststarPayloads.type("spinning_plunge");
        @Override public Type<Plunge> type() { return TYPE; }
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        var bus=event.registrar("1");
        bus.playToServer(Control.TYPE,StreamCodec.composite(ByteBufCodecs.VAR_INT,Control::hook,
                ByteBufCodecs.VAR_INT,Control::mode,Control::new),(msg,ctx)->{
            var p=(ServerPlayer)ctx.player();
            if (p.fishing!=null && p.fishing.getId()==msg.hook) SeaFishing.control(p,msg.mode);
        });
        bus.playToClient(Gauge.TYPE,StreamCodec.ofMember((s,b)->{
            b.writeVarInt(s.hook);
            b.writeByte(s.tension);
            b.writeVarInt(s.line);
            b.writeByte(s.stamina);
            b.writeByte(s.side);
            b.writeDouble(s.x);
            b.writeDouble(s.y);
            b.writeDouble(s.z);
        },b->new Gauge(b.readVarInt(),b.readByte(),b.readVarInt(),b.readByte(),b.readByte(),
                b.readDouble(),b.readDouble(),b.readDouble())),(msg,ctx)->SpinningClient.receive(msg));
        bus.playToClient(Plunge.TYPE,StreamCodec.unit(new Plunge()),(msg,ctx)->SpinningClient.plunge());
    }

    static void control(int hook,int mode) { PacketDistributor.sendToServer(new Control(hook,mode)); }

    static void send(ServerPlayer p,int tension,int line,int stamina,int side) {
        var h=p.fishing;
        if (h!=null) PacketDistributor.sendToPlayer(p,new Gauge(h.getId(),tension,line,stamina,side,h.getX(),h.getY(),h.getZ()));
    }

    static void plunge(ServerPlayer p) { PacketDistributor.sendToPlayer(p,new Plunge()); }
}
