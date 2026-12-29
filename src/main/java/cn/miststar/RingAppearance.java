package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class RingAppearance {
    static final byte HIDDEN=0, EMPTY=1, SOCKETED=2;
    private static final int RING_MASK=3,GLOVES=4,SHOW_GLOVES=8;
    private static final Map<UUID,Byte> sent=new HashMap<>();
    // 客户端只记当前实体的外观，换世界后不沿用同名玩家的旧外观
    private static final Map<Player,Byte> shown=new WeakHashMap<>();

    private record State(int id,byte look) implements CustomPacketPayload {
        static final Type<State> TYPE=MiststarPayloads.type("ring_appearance");
        @Override public Type<State> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(State.TYPE,StreamCodec.composite(
                ByteBufCodecs.VAR_INT,State::id,ByteBufCodecs.BYTE,State::look,State::new),(msg,ctx)->{
            Player self=ctx.player();
            var entity=self.getId()==msg.id?self:self.level().getEntity(msg.id);
            if (entity instanceof Player player) {
                // 重生时实体编号可能复用，先去掉弱引用中的旧对象
                shown.remove(player);
                if (msg.look!=HIDDEN) shown.put(player,msg.look);
            }
        });
    }

    static byte look(Player player) { return (byte)(shown.getOrDefault(player,HIDDEN)&RING_MASK); }

    static boolean gloves(Player player,boolean visible) {
        return (shown.getOrDefault(player,HIDDEN)&(visible?SHOW_GLOVES:GLOVES))!=0;
    }

    static void register() {
        var bus=NeoForge.EVENT_BUS;
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e)->refresh(e.getEntity(),true));
        bus.addListener((PlayerEvent.PlayerRespawnEvent e)->refresh(e.getEntity(),true));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->refresh(e.getEntity(),true));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e)->sent.remove(e.getEntity().getUUID()));
        bus.addListener((ServerStoppedEvent e)->sent.clear());
        bus.addListener(RingAppearance::track);
        bus.addListener((PlayerTickEvent.Post e)->{
            if (e.getEntity() instanceof ServerPlayer player && player.tickCount%5==0)
                refresh(player,false);
        });
    }

    private static byte inspect(ServerPlayer player) {
        var ring=WornRing.visibleRing(player);
        byte state=ring.isEmpty()?HIDDEN:RiftRing.anchor(ring).getItem() instanceof RiftRing.Anchor?SOCKETED:EMPTY;
        // 隐藏的手套依旧影响客户端采掘速度，外观与功能分开同步
        if (WornRing.gloves(player,false)) {
            state|=GLOVES;
            if (WornRing.gloves(player,true)) state|=SHOW_GLOVES;
        }
        return state;
    }

    private static void refresh(Player entity,boolean force) {
        if (!(entity instanceof ServerPlayer player) || player.connection==null || player instanceof FakePlayer) return;
        byte look=inspect(player);
        Byte prior=sent.put(player.getUUID(),look);
        if (force || prior==null || prior!=look)
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,new State(player.getId(),look));
    }

    private static void track(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && viewer.connection!=null && !(viewer instanceof FakePlayer)
                && event.getTarget() instanceof ServerPlayer target && !(target instanceof FakePlayer)) {
            // 以最近一次广播为准，紧接着的轮询会把间隔内的变化同步给所有观察者
            Byte current=sent.get(target.getUUID());
            byte look=current==null?inspect(target):current;
            PacketDistributor.sendToPlayer(viewer,new State(target.getId(),look));
        }
    }
}
