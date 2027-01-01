package cn.miststar;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class ReactorAccident {
    private ReactorAccident() {}

    // 跳过相邻形状更新，避免拆掉附着在机壳上的方块或引爆附近的炸药
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private record Piece(BlockPos pos,BlockState before,boolean molten) {}

    static final int NORMAL=320,MELTDOWN=1400;

    static int heatPerUnit(int coolant) { return SteamCycle.HEAT<<coolant; }
    static int rated(int raw,int percent) { return raw<=0?0:Math.max(1,(int)((long)raw*percent/100)); }
    static int electric(int heat) { return heat-heat/8; }

    // 堆温只反映冷却是否跟得上，燃料的热值与反应速率无关
    static final class Core {
        int rate=10,demand,flow;
        double temperature=20;
        boolean rising;
        private int split,credit,medium;

        void begin() {
            demand=flow=0;
            rising=false;
        }

        void blocked(SteamCycle steam,int heat,boolean boiler) {
            int coolant=steam.coolantIndex();
            int cooling=boiler?heat:(int)(((long)heat+split)/8);
            demand=(int)(((long)cooling+(medium==coolant?credit:0))/heatPerUnit(coolant));
        }

        int exchange(SteamCycle steam,int released,boolean boiler) {
            int coolant=steam.coolantIndex();
            int cost=heatPerUnit(coolant);
            int cooling=released;
            if (!boiler) {
                // 直发时按累计热量分出八分之一，防止反复只取少量电绕过冷却
                cooling=(int)(((long)released+split)/8);
                split=(released+split)&7;
            }
            if (medium!=coolant) {
                medium=coolant;
                credit=0;
            }
            long available=(long)cooling+credit;
            demand=(int)(available/cost);
            credit=(int)(available%cost);
            flow=Math.min(demand,Math.min(steam.water(),Math.max(0,steam.capacity()-steam.amount())));
            if (flow>0) steam.exchange(flow);
            return released-cooling;
        }

        boolean update(GridPowerEntity machine,ServerLevel world) {
            boolean hot=machine.heat>0 && machine.station().equals("fission")
                    && machine.nuclear.pending()==NuclearFuel.FISSION;
            boolean running=machine.steam.output()>0 || machine.output()>0 && hot;
            double before=temperature;
            // 完成供冷后即使恰好用完最后一滴也不追扣，未带走的热量升温且不补发蒸汽
            double deficit=demand>0 && (hot || running)?(demand-flow)/(double)demand
                    :hot && (machine.water()==0 || machine.steam.amount()>=machine.steam.capacity())?1:0;
            if (deficit>0) {
                rising=true;
                temperature=Math.min(MELTDOWN,Math.max(NORMAL,temperature)+deficit*rate/20.0);
                if (temperature>=MELTDOWN) return melt(machine,world);
                AccidentEffects.warning(world,machine.getBlockPos(),machine.getBlockState().getValue(Machines.FACING),(int)temperature);
            } else if (hot || running) {
                temperature=temperature>NORMAL?Math.max(NORMAL,temperature-4):Math.min(NORMAL,temperature+4);
            } else temperature=Math.max(20,temperature-2);
            if (before!=temperature) machine.setChanged();
            return false;
        }

        void save(CompoundTag tag) {
            tag.putInt("FissionRate",rate);
            tag.putDouble("CoreTemperature",temperature);
            tag.putInt("FissionSplit",split);
            tag.putInt("FissionCredit",credit);
            tag.putInt("FissionMedium",medium);
        }

        void load(CompoundTag tag) {
            rate=tag.contains("FissionRate")?Math.clamp(tag.getInt("FissionRate"),1,100):10;
            temperature=Math.clamp(tag.getDouble("CoreTemperature"),20,MELTDOWN);
            split=tag.getInt("FissionSplit")&7;
            medium=Math.clamp(tag.getInt("FissionMedium"),0,2);
            credit=Math.clamp(tag.getInt("FissionCredit"),0,heatPerUnit(medium)-1);
            begin();
        }
    }

    private static boolean melt(GridPowerEntity machine,ServerLevel level) {
        var origin=machine.getBlockPos();
        var face=machine.getBlockState().getValue(Machines.FACING);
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
