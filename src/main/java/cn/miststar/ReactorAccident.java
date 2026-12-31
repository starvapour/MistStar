package cn.miststar;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class ReactorAccident {
    private ReactorAccident() {}

    // 跳过相邻形状更新，避免拆掉附着在机壳上的方块或引爆附近的炸药
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private record Piece(BlockPos pos,BlockState before,boolean molten) {}

    static boolean check(GridPowerEntity machine) {
        // 机头存档记录余热、批次和站型，红石停机或取下转子不会让正在裂变的燃料棒冷却
        if (machine.heat<=0 || !machine.station().equals("fission") || machine.nuclear.pending()!=NuclearFuel.FISSION
                || !(machine.getLevel() instanceof ServerLevel level)) return false;
        var origin=machine.getBlockPos();
        var face=machine.getBlockState().getValue(Machines.FACING);
        if (PowerStation.cooling(level,origin,face)!=PowerStation.Condition.COOLING) return false;
        var binding=FactoryLookup.binding(level,origin);
        if (binding==null || binding.core()!=machine || !binding.plan().id().equals("fission")) return false;
        var plan=binding.plan();

        // 先锁定装配图实际占用的格子，再将机头与三处堆底替换成熔融堆芯
        var pieces=new ArrayList<Piece>();
        var pos=new BlockPos.MutableBlockPos();
        for (var cell:plan.members()) {
            cell.locate(pos,origin,face);
            var state=Factories.loaded(level,pos);
            if (state==null || FactoryLookup.binding(level,pos)!=binding) return false;
            // 从机头向堆底弯折流出，四格逐面衔接，保留其余方块的原有处理。
            boolean molten=cell.y()==0 && (cell.z()==1 && (cell.x()==0 || cell.x()==1) || cell.z()==2 && cell.x()==1);
            pieces.add(new Piece(pos.immutable(),state,molten));
        }
        for (var slot:plan.sockets()) {
            slot.locate(pos,origin,face);
            var state=Factories.loaded(level,pos);
            if (state!=null && state.getBlock() instanceof Factories.Module module && module.option()
                    && FactoryLookup.binding(level,pos)==binding)
                pieces.add(new Piece(pos.immutable(),state,false));
        }
        var core=MoltenCore.BLOCK.get().defaultBlockState();
        if (!level.setBlock(origin,core,FLAGS)) return false;
        // 保留其他方块在移除回调期间更新过的格子
        for (var piece:pieces)
            if (Factories.loaded(level,piece.pos)==piece.before)
                level.setBlock(piece.pos,piece.molten?core:Blocks.AIR.defaultBlockState(),FLAGS);
        var center=origin.relative(face.getOpposite(),2).above();
        MoltenCore.irradiate(level,center);
        AccidentEffects.burst(level,center);
        return true;
    }
}
