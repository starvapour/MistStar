package cn.miststar;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

import cn.miststar.ResearchCore.Status;

record ParticleRoute(ResearchCore target,List<BlockPos> pipes,Status status,BlockPos fault) {
    enum Medium { CHARGED_ANTIMATTER,GRAVITY_ONLY }

    private static final ResearchPlan.Part OUTLET=ResearchPlan.layout(false).stream()
            .filter(part->part.port()!=null && part.id().equals("vacuum_beam_tube")).findFirst().orElseThrow();

    static boolean pipe(BlockState state) { return state.getBlock() instanceof Research.Pipe; }

    // 管身可以互接，能否通过则逐节按当前束流需要的约束方式判断
    static boolean supports(BlockState state,Medium medium) {
        return state.getBlock() instanceof Research.Pipe pipe
                && (pipe.id.equals(Research.GRAVITY) || medium==Medium.CHARGED_ANTIMATTER);
    }

    private static ParticleRoute blocked(Status status,BlockPos point) {
        return new ParticleRoute(null,List.of(),status,point);
    }

    // 只在碰撞完成后遍历已加载的管路，按距离找第一个可以接收的端口
    static ParticleRoute find(ServerLevel world,ResearchCore source,Medium medium) {
        var front=ResearchPlan.turn(OUTLET.port(),source.facing());
        var outlet=ResearchPlan.pos(source.getBlockPos(),source.facing(),false,OUTLET);
        if (!VaporCloud.loaded(world,outlet)) return blocked(Status.UNLOADED,outlet);
        if (!(world.getBlockEntity(outlet) instanceof ResearchNode output) || output.tank()
                || !output.belongs(source.getBlockPos()) || !output.particle(front)) return blocked(Status.ALIGN,outlet);
        var first=outlet.relative(front);
        if (!VaporCloud.loaded(world,first)) return blocked(Status.UNLOADED,first);
        if (!supports(world.getBlockState(first),medium)) return blocked(Status.PIPE,first);
        var previous=new HashMap<BlockPos,BlockPos>();
        var queue=new ArrayDeque<BlockPos>();
        previous.put(first,null);
        queue.add(first);
        var sides=Direction.values();
        var tube=Research.get(OUTLET.id());
        ParticleRoute failure=null;
        BlockPos unloaded=null,misaligned=null;
        while (!queue.isEmpty()) {
            var point=queue.remove();
            long chunk=ChunkPos.asLong(point);
            for (var side:sides) {
                var next=point.relative(side);
                if (previous.containsKey(next)) continue;
                if (chunk!=ChunkPos.asLong(next) && !VaporCloud.loaded(world,next)) {
                    if (unloaded==null) unloaded=next;
                    continue;
                }
                var state=world.getBlockState(next);
                if (supports(state,medium)) {
                    previous.put(next,point);
                    queue.add(next);
                    continue;
                }
                if (medium!=Medium.CHARGED_ANTIMATTER || !state.is(tube)
                        || !(world.getBlockEntity(next) instanceof ResearchNode node) || !node.tank()) continue;
                if (!node.particle(side.getOpposite())) {
                    if (misaligned==null && node.particle(state.getValue(Research.FACING).getOpposite())) misaligned=next;
                    continue;
                }
                var target=node.owner();
                var status=target==null?Status.TRAP:target.reception(world.getGameTime());
                if (status!=Status.COLLECT) {
                    if (failure==null) failure=blocked(status,next);
                    continue;
                }
                var path=new ArrayList<BlockPos>();
                for (var p=point;p!=null;p=previous.get(p)) path.add(p);
                return new ParticleRoute(target,path.reversed(),Status.COLLECT,null);
            }
        }
        if (failure!=null) return failure;
        if (misaligned!=null) return blocked(Status.ALIGN,misaligned);
        if (unloaded!=null) return blocked(Status.UNLOADED,unloaded);
        return blocked(Status.PIPE,first);
    }
}
