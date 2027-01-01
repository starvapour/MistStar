package cn.miststar;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// WTHIT 不为普通植物请求方块实体数据。两个提示模组共用一个按需查询，服务端不需要安装提示模组。
@EventBusSubscriber(modid="miststar")
final class InspectHarvest {
    private static final int SWITCH_DELAY=4;
    private static final WeakHashMap<ServerPlayer,Integer> LAST=new WeakHashMap<>();

    private static boolean plant(Block block) {
        return HarvestTempo.supported(block) || block==Shore.block(Grove.LIGHT+"_log");
    }

    private static boolean animal(Entity target) {
        return target instanceof HarvestAnimal.Target && (!(target instanceof Understory plant) || plant.gourd())
                || target instanceof LongTube.Segment;
    }

    static int remaining(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();
        if (!player.isAlive() || !player.canInteractWithBlock(pos,0) || !level.hasChunkAt(pos)
                || !level.getWorldBorder().isWithinBounds(pos)) return 0;
        if (level.getBlockState(pos).is(Shore.block(Grove.LIGHT+"_log")))
            return GlowdanceInsect.resinRemaining(level,pos);
        return HarvestTempo.remaining(level,pos);
    }

    static int remaining(ServerPlayer player,Entity entity,@Nullable Vec3 offset) {
        if (entity==null || !animal(entity) || !entity.isAlive() || !player.isAlive()
                || entity.level()!=player.level() || !player.canInteractWithEntity(entity,0)) return 0;
        Vec3 hit=null;
        if (entity instanceof Roost) {
            if (offset==null) return 0;
            hit=entity.position().add(offset);
            double reach=player.entityInteractionRange()+1;
            if (!entity.getBoundingBox().inflate(1.25).contains(hit)
                    || !(player.getEyePosition().distanceToSqr(hit)<=reach*reach)) return 0;
        }
        return HarvestAnimal.remaining(entity,hit);
    }

    static Component label(int seconds) {
        int s=seconds%60;
        return Component.translatable("inspect.miststar.harvest",seconds/60+(s<10?":0":":")+s).withColor(0xffcb78);
    }

    // 游标移开、跨维度或重连时，旧目标的回复不能写入新目标。一个目标只缓存一个按秒更新的组件。
    static final class Timer {
        private int serial,shown;
        private long refreshed,until;
        private Component text;

        int reset() {
            shown=0;
            text=null;
            until=0;
            return ++serial;
        }

        void receive(int id,long now,long stamp,int ticks) {
            if (id!=serial) return;
            refreshed=now;
            until=Math.min(stamp,now)+Math.max(0,ticks);
        }

        @Nullable Component line(long now) {
            if (now<refreshed || now-refreshed>60 || now>=until) return null;
            int seconds=(int)Math.ceilDiv(until-now,20L);
            if (seconds!=shown) {
                shown=seconds;
                text=label(seconds);
            }
            return text;
        }
    }

    private record Query(int id,ResourceLocation world,@Nullable BlockPos block,int entity,@Nullable Vec3 offset)
            implements CustomPacketPayload {
        static final Type<Query> TYPE=MiststarPayloads.type("harvest_look");
        @Override public Type<Query> type() { return TYPE; }
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeResourceLocation(world);
            buf.writeByte(block!=null?0:offset==null?1:2);
            if (block!=null) buf.writeBlockPos(block);
            else {
                buf.writeVarInt(entity);
                if (offset!=null) buf.writeFloat((float)offset.x).writeFloat((float)offset.y).writeFloat((float)offset.z);
            }
        }
        static Query read(RegistryFriendlyByteBuf buf) {
            int id=buf.readVarInt();
            var dimension=buf.readResourceLocation();
            int tag=buf.readUnsignedByte();
            if (tag==0) return new Query(id,dimension,buf.readBlockPos(),0,null);
            int entity=buf.readVarInt();
            var offset=tag==2?new Vec3(buf.readFloat(),buf.readFloat(),buf.readFloat()):null;
            return new Query(id,dimension,null,entity,offset);
        }
    }

    private record Answer(int id,long time,int remaining) implements CustomPacketPayload {
        static final Type<Answer> TYPE=MiststarPayloads.type("harvest_time");
        @Override public Type<Answer> type() { return TYPE; }
    }

    @SuppressWarnings("deprecation") // 1.21.1 的 getEntityOrPart 可按 ID 直接命中管虫的分段，避免遍历所有多部件实体。
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        var bus=event.registrar("1").optional();
        bus.playToServer(Query.TYPE,StreamCodec.ofMember(Query::write,Query::read),(q,ctx)->{
            if (!(ctx.player() instanceof ServerPlayer player) || !player.level().dimension().location().equals(q.world)) return;
            Integer previous=LAST.get(player);
            if (previous!=null && player.tickCount-previous<SWITCH_DELAY) return;
            LAST.put(player,player.tickCount);
            var level=player.serverLevel();
            int ticks=q.block!=null?remaining(player,q.block):remaining(player,level.getEntityOrPart(q.entity),q.offset);
            ctx.reply(new Answer(q.id,level.getGameTime(),ticks));
        });
        bus.playToClient(Answer.TYPE,StreamCodec.ofMember((a,b)->{
            b.writeVarInt(a.id);
            b.writeVarLong(a.time);
            b.writeVarInt(a.remaining);
        },b->new Answer(b.readVarInt(),b.readVarLong(),b.readVarInt())),(a,ctx)->Client.receive(ctx.player().level(),a));
    }

    static final class Client {
        private static WeakReference<Level> world=new WeakReference<>(null);
        private static WeakReference<Entity> animal=new WeakReference<>(null);
        private static BlockState plant;
        private static BlockPos location;
        private static Vec3 point;
        private static long sent,next;
        private static final Timer TIMER=new Timer();

        @Nullable static Component block(Player viewer,BlockPos pos,BlockState state) {
            if (!plant(state.getBlock()) || !viewer.canInteractWithBlock(pos,0)) return null;
            return look(viewer,state,pos,null,null);
        }

        @Nullable static Component entity(Player viewer,Entity target,EntityHitResult result) {
            if (result!=null && result.getEntity() instanceof LongTube.Segment part) target=part;
            if (target==null || !animal(target) || !target.isAlive()) return null;
            // 客户端只做包围盒粗筛，逐部件的交互距离由服务端按查询频率确认。
            double range=viewer.entityInteractionRange();
            if (target.getBoundingBox().distanceToSqr(viewer.getEyePosition())>range*range) return null;
            var hit=target instanceof Roost && result!=null?result.getLocation().subtract(target.position()):null;
            return look(viewer,null,null,target,hit);
        }

        @Nullable private static Component look(Player viewer,BlockState state,BlockPos pos,Entity entity,Vec3 hit) {
            var level=viewer.level();
            long now=level.getGameTime();
            boolean reload=level!=world.get() || now<sent;
            if (reload || state!=plant || pos!=null && !pos.equals(location) || entity!=animal.get()
                    || (point==null)!=(hit==null) || hit!=null && point.distanceToSqr(hit)>.09) {
                if (reload) {
                    world=new WeakReference<>(level);
                    sent=now-SWITCH_DELAY;
                }
                plant=state;
                location=pos==null?null:pos.immutable();
                animal=new WeakReference<>(entity);
                point=hit;
                TIMER.reset();
                next=sent+SWITCH_DELAY;
            }
            var current=TIMER.line(now);
            if (now>=next) {
                sent=now;
                // 长冷却只需周期性纠正，剩余秒数由本地游戏刻推算。准备就绪后仍可及时发现刚采集的目标。
                next=now+(current==null?20:40);
                var connection=net.minecraft.client.Minecraft.getInstance().getConnection();
                if (connection!=null && connection.hasChannel(Query.TYPE))
                    PacketDistributor.sendToServer(new Query(TIMER.serial,level.dimension().location(),location,
                            entity==null?0:entity.getId(),point));
            }
            return current;
        }

        private static void receive(Level level,Answer a) {
            if (level==world.get()) TIMER.receive(a.id,level.getGameTime(),a.time,a.remaining);
        }
    }
}
