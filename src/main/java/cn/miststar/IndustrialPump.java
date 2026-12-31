package cn.miststar;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

final class IndustrialPump {
    private static final int DEPTH=16,RADIUS=8,WIDTH=2*RADIUS+1;
    private static final GameProfile PROFILE=new GameProfile(
            UUID.nameUUIDFromBytes("miststar:industrial_pump".getBytes(StandardCharsets.UTF_8)),"[MistStarPump]");
    private final MachineEntity machine;
    private record Path(BlockPos pos,Path previous) {}
    private record Intake(Path path,Fluid fluid) {
        FluidStack bucket() { return new FluidStack(fluid,FluidType.BUCKET_VOLUME); }
    }

    private Intake target;
    private Fluid filter;
    private long checkAt;
    private boolean busy;

    IndustrialPump(MachineEntity e) { machine=e; }

    private static boolean visible(ServerLevel level,BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos) && VaporCloud.loaded(level,pos);
    }

    private boolean active(ServerLevel level) {
        return !machine.isRemoved() && visible(level,machine.getBlockPos())
                && level.getBlockEntity(machine.getBlockPos())==machine;
    }

    // 取源时流体会更新周围方块，区块交界只操作邻格也已加载的源
    private static boolean ready(ServerLevel level,BlockPos pos) {
        for (var side:Direction.Plane.HORIZONTAL) if (!VaporCloud.loaded(level,pos.relative(side))) return false;
        return true;
    }

    private static boolean liquid(BlockState state) {
        return state.getBlock() instanceof LiquidBlock && !state.hasBlockEntity()
                && PhaseTank.accepts(false,state.getFluidState().getFluidType());
    }

    private static boolean source(ServerLevel level,BlockPos pos,Fluid fluid) {
        if (!visible(level,pos)) return false;
        var state=level.getBlockState(pos);
        return liquid(state) && state.getFluidState().isSource() && state.getFluidState().getType()==fluid;
    }

    // 吸管沿正下方伸入第一片液体，流动部分只允许同种液体垂直通过
    private BlockPos surface(ServerLevel level,Fluid held) {
        Fluid column=null;
        for (int depth=1;depth<=DEPTH;depth++) {
            var pos=machine.getBlockPos().below(depth);
            if (!visible(level,pos)) return null;
            var state=level.getBlockState(pos);
            if (column==null && state.isAir() && !state.hasBlockEntity()) continue;
            if (!liquid(state)) return null;
            var fluid=state.getFluidState();
            if (column!=null && !column.isSame(fluid.getType())) return null;
            column=fluid.getType();
            if (held!=null && !held.isSame(column)) return null;
            if (fluid.isSource()) return held==null || held==column?pos:null;
        }
        return null;
    }

    // 同层广度优先遍历，最后到达的可采源先移除，留下通向吸口的近端
    private Intake search(ServerLevel level,Fluid held) {
        var start=surface(level,held);
        if (start==null) return null;
        var fluid=level.getFluidState(start).getType();
        if (!ProcessFluids.accepts(fluid,machine.tier,false)) return null;
        var queue=new ArrayDeque<Path>();
        boolean[] seen=new boolean[WIDTH*WIDTH];
        seen[RADIUS*WIDTH+RADIUS]=true;
        queue.add(new Path(start,null));
        Path last=null;
        while (!queue.isEmpty()) {
            var path=queue.remove();
            if (ready(level,path.pos)) last=path;
            for (var side:Direction.Plane.HORIZONTAL) {
                var next=path.pos.relative(side);
                int x=next.getX()-start.getX(),z=next.getZ()-start.getZ();
                if (x*x+z*z>RADIUS*RADIUS) continue;
                int index=(x+RADIUS)*WIDTH+z+RADIUS;
                if (seen[index]) continue;
                seen[index]=true;
                if (source(level,next,fluid)) queue.add(new Path(next,path));
            }
        }
        return last==null?null:new Intake(last,fluid);
    }

    private boolean valid(ServerLevel level,Intake intake) {
        if (!active(level) || !ready(level,intake.path.pos)) return false;
        var top=surface(level,intake.fluid);
        if (top==null) return false;
        var path=intake.path;
        while (path.previous!=null) {
            if (!source(level,path.pos,intake.fluid)) return false;
            path=path.previous;
        }
        return top.equals(path.pos) && source(level,top,intake.fluid);
    }

    FluidStack preview(FluidStack held) {
        if (busy || !(machine.getLevel() instanceof ServerLevel level) || !active(level)) return FluidStack.EMPTY;
        if (!held.isEmpty() && (!held.isComponentsPatchEmpty() || !PhaseTank.accepts(false,held))) {
            target=null;
            return FluidStack.EMPTY;
        }
        Fluid wanted=held.isEmpty()?null:held.getFluid();
        long now=level.getGameTime();
        // 空井短时退避，正常每刻只校验目标源，定期复核整条通路
        if (target!=null && (wanted!=null && wanted!=target.fluid || !source(level,target.path.pos,target.fluid))) {
            target=null;
            checkAt=0;
        }
        if (target!=null && now>=checkAt) {
            if (valid(level,target)) checkAt=now+10;
            else target=null;
        }
        if (target==null && (filter!=wanted || now>=checkAt)) {
            filter=wanted;
            target=search(level,wanted);
            checkAt=now+10;
        }
        return target==null?FluidStack.EMPTY:target.bucket();
    }

    boolean collect(FluidStack expected) {
        if (busy || target==null || !(machine.getLevel() instanceof ServerLevel level)
                || !FluidStack.matches(target.bucket(),expected)) return false;
        var intake=target;
        target=null;
        checkAt=0;
        busy=true;
        try {
            if (!valid(level,intake)) return false;
            var pos=intake.path.pos;
            var state=level.getBlockState(pos);
            var operator=FakePlayerFactory.get(level,PROFILE);
            operator.setPos(machine.getBlockPos().getCenter());
            if (!level.mayInteract(operator,pos) || !operator.mayUseItemAt(pos,Direction.UP,new ItemStack(Items.BUCKET))) return false;
            // 保护事件可取消、替换源、拆除本机或移走中间的液体
            var event=new BlockEvent.BreakEvent(level,pos,state,operator);
            if (NeoForge.EVENT_BUS.post(event).isCanceled() || !valid(level,intake) || level.getBlockState(pos)!=state) return false;
            if (!level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL)) return false;
            level.gameEvent(operator,GameEvent.FLUID_PICKUP,pos);
            return true;
        } finally { busy=false; }
    }
}
