package cn.miststar;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import static cn.miststar.Conduits.*;

@EventBusSubscriber(modid="miststar")
final class WrenchPipes {
    private WrenchPipes() {}

    // 支臂按命中点在管心以外的那条轴判断，点上表面也能选中水平接头。
    private static Direction branch(UseOnContext ctx) {
        var offset=ctx.getClickLocation().subtract(ctx.getClickedPos().getCenter());
        for (var side:SIDES) {
            if (offset.x*side.getStepX()+offset.y*side.getStepY()+offset.z*side.getStepZ()>.25001)
                return side;
        }
        return null;
    }

    static boolean configure(ServerPlayer player,UseOnContext ctx,int tier,boolean network) {
        var level=player.serverLevel();
        var pos=ctx.getClickedPos();
        var state=level.getBlockState(pos);
        Direction side=null;
        if (level.getBlockEntity(pos) instanceof ConduitEntity line && line.mounts!=0) {
            side=DriverGrip.hit(line,state,ctx.getClickLocation().subtract(Vec3.atLowerCornerOf(pos)));
        }
        if (side==null) side=branch(ctx);
        if (side!=null) {
            if (!(level.getBlockEntity(pos) instanceof ConduitEntity pipe)) return false;
            if (!pipe.disconnected(side) && !state.getValue(LINKS[side.ordinal()])) return false;
            if (!pipe.toggleLink(side)) return false;
            player.displayClientMessage(Component.translatable(pipe.disconnected(side)?
                    "wrench.miststar.closed":"wrench.miststar.open",Component.translatable("conduit.miststar."+side.getName())),true);
        } else {
            boolean opaque=!state.getValue(OPAQUE);
            var job=new Walls(level,pos,(Pipe)state.getBlock(),tier,opaque,network);
            if (!job.step(player)) JOBS.put(player.getUUID(),job);
            else JOBS.remove(player.getUUID());
            if (job.changed==0) return false;
        }
        level.gameEvent(player,GameEvent.BLOCK_CHANGE,pos);
        return true;
    }

    // 大管网分刻刷，沿实际相接的两端前进。只处理已加载区块，不跨越关闭的接口。
    private static final Map<UUID,Walls> JOBS=new HashMap<>();

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (JOBS.isEmpty()) return;
        JOBS.entrySet().removeIf(entry->{
            var player=event.getServer().getPlayerList().getPlayer(entry.getKey());
            return player==null || entry.getValue().step(player);
        });
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) { JOBS.clear(); }

    private static final class Walls {
        private final ServerLevel level;
        private final Kind kind;
        private final int tier;
        private final boolean opaque,network;
        private final ArrayDeque<BlockPos> todo=new ArrayDeque<>();
        private final HashSet<BlockPos> seen=new HashSet<>();
        private int changed;

        Walls(ServerLevel level,BlockPos pos,Pipe pipe,int tier,boolean opaque,boolean network) {
            this.level=level;
            this.tier=tier;
            this.opaque=opaque;
            this.network=network;
            kind=pipe.kind;
            todo.add(pos);
            seen.add(pos);
        }

        private int openings(BlockPos pos,BlockState state) {
            if (level.getBlockEntity(pos) instanceof ConduitEntity e) return 63 & ~e.disconnectedMask();
            int mask=0;
            for (int i=0;i<LINKS.length;i++) if (state.getValue(LINKS[i])) mask|=1<<i;
            return mask;
        }

        private boolean shared(BlockPos pos,BlockPos next,Direction side) {
            if (!(level.getBlockEntity(pos) instanceof ConduitEntity a)
                    || !(level.getBlockEntity(next) instanceof ConduitEntity b)) return false;
            for (var kind:BundleParts.KINDS) if (a.visible(kind,side) && b.visible(kind,side.getOpposite())) return true;
            return false;
        }

        boolean step(ServerPlayer player) {
            if (player.level()!=level || !player.isAlive() || !player.mayBuild() || player.isSpectator()) return true;
            for (int budget=256;budget>0 && !todo.isEmpty();budget--) {
                var pos=todo.removeFirst();
                if (!VaporCloud.loaded(level,pos) || !level.mayInteract(player,pos)) continue;
                var state=level.getBlockState(pos);
                if (!(state.getBlock() instanceof Pipe pipe) || pipe.kind!=kind || toolTier(state)>tier) continue;
                if (state.getValue(OPAQUE)!=opaque && level.setBlock(pos,state.setValue(OPAQUE,opaque),Block.UPDATE_CLIENTS))
                    changed++;
                if (!network) continue;
                int open=openings(pos,state);
                for (var side:SIDES) {
                    if ((open & (1<<side.ordinal()))==0) continue;
                    var next=pos.relative(side);
                    if (seen.contains(next) || !VaporCloud.loaded(level,next)) continue;
                    var adjacent=level.getBlockState(next);
                    if (!(adjacent.getBlock() instanceof Pipe other) || other.kind!=kind || toolTier(adjacent)>tier
                            || other.operational()!=pipe.operational()) continue;
                    if ((openings(next,adjacent) & (1<<side.getOpposite().ordinal()))==0) continue;
                    if (kind==Kind.BUNDLE && !shared(pos,next,side)) continue;
                    seen.add(next);
                    todo.addLast(next);
                }
            }
            if (!todo.isEmpty()) return false;
            if (changed>0) player.displayClientMessage(Component.translatable(opaque?
                    "wrench.miststar.hide":"wrench.miststar.show",changed),true);
            return true;
        }
    }
}
