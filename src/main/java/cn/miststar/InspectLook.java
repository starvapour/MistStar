package cn.miststar;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// WTHIT 只为方块实体查询服务端，普通构件用同一命中格单独请求摘要
@EventBusSubscriber(modid="miststar")
final class InspectLook {
    private static final WeakHashMap<ServerPlayer,Integer> LAST=new WeakHashMap<>();

    private record Query(int id,ResourceLocation world,BlockPos pos,Direction side) implements CustomPacketPayload {
        static final Type<Query> TYPE=MiststarPayloads.type("assembly_look");
        @Override public Type<Query> type() { return TYPE; }
    }

    private record Answer(int id,CompoundTag data) implements CustomPacketPayload {
        static final Type<Answer> TYPE=MiststarPayloads.type("assembly_reading");
        @Override public Type<Answer> type() { return TYPE; }
    }

    private static boolean part(Block block) {
        return block instanceof Factories.Module || block instanceof Rocket.Part || block instanceof ColliderShell
                || block instanceof Lander.Shell || block instanceof Storage.Unit;
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1").optional();
        registrar.playToServer(Query.TYPE,StreamCodec.composite(ByteBufCodecs.VAR_INT,Query::id,
                ResourceLocation.STREAM_CODEC,Query::world,BlockPos.STREAM_CODEC,Query::pos,
                Direction.STREAM_CODEC,Query::side,Query::new),(q,ctx)->{
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level=player.serverLevel();
            if (!level.dimension().location().equals(q.world) || !player.canInteractWithBlock(q.pos,0)
                    || !VaporCloud.loaded(level,q.pos)) return;
            var last=LAST.put(player,player.tickCount);
            if (last!=null && last==player.tickCount) return;
            var state=level.getBlockState(q.pos);
            var data=new CompoundTag();
            if (!state.hasBlockEntity() && part(state.getBlock())) Inspect.writeAt(data,player,q.pos,q.side);
            ctx.reply(new Answer(q.id,data));
        });
        registrar.playToClient(Answer.TYPE,StreamCodec.composite(ByteBufCodecs.VAR_INT,Answer::id,
                ByteBufCodecs.COMPOUND_TAG,Answer::data,Answer::new),(a,ctx)->Client.receive(ctx.player().level(),a));
    }

    static final class Client {
        private static WeakReference<Level> world=new WeakReference<>(null);
        private static BlockPos hit;
        private static Direction face;
        private static BlockState state;
        private static int serial;
        private static long sent;
        private static CompoundTag reading;

        static CompoundTag read(Player player,BlockPos pos,Direction side) {
            var level=player.level();
            if (!player.canInteractWithBlock(pos,0) || !VaporCloud.loaded(level,pos)) return null;
            var current=level.getBlockState(pos);
            if (!part(current.getBlock())) return null;
            long now=level.getGameTime();
            if (world.get()!=level || now<sent) {
                world=new WeakReference<>(level);
                sent=now-4;
                hit=null;
            }
            // 同一帧的标题、图标和正文只发一次，切换目标后丢弃迟到的回复
            if (!pos.equals(hit) || face!=side || current!=state || now-sent>4) {
                hit=pos.immutable();
                face=side;
                state=current;
                serial++;
                reading=null;
            }
            if (now-sent>=(reading==null?1:4)) {
                sent=now;
                var connection=net.minecraft.client.Minecraft.getInstance().getConnection();
                if (connection!=null && connection.hasChannel(Query.TYPE))
                    PacketDistributor.sendToServer(new Query(serial,level.dimension().location(),hit,side));
            }
            return reading;
        }

        private static void receive(Level level,Answer answer) {
            if (level==world.get() && answer.id==serial) reading=answer.data;
        }
    }
}
