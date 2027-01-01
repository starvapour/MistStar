package cn.miststar;

import java.util.function.IntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

enum MachinePortState {
    FULL(false,0,1,2,3), NO_INPUT(false,0,2,3),
    FULL_COMPUTE(false,0,1,2,3,8), NO_INPUT_COMPUTE(false,0,2,3,8), INPUT_COMPUTE(false,0,1,3,8),
    GRID_FULL(true,0,1,2,3), GRID_IN(true,0,1,2), GRID_OUT(true,0,2,3), POWER_ONLY(true,0,2),
    GRID_FULL_COMPUTE(true,0,1,2,3,8), GRID_IN_COMPUTE(true,0,1,2,8),
    GRID_OUT_COMPUTE(true,0,2,3,8), POWER_COMPUTE(true,0,2,8),
    BASIC(false,0,1,2), DRIVER(false,0,1,3), SERVER(false,0,3,8);

    // 加工机的电力为 3，发电机沿用 2，后者的尾气出口为 3
    static final int INPUT_POWER=4,OUTPUT_POWER=5,REDSTONE=6,COMPUTE=8;
    private final boolean generator;
    private final int[] modes;
    MachinePortState(boolean generator,int... modes) { this.generator=generator; this.modes=modes; }

    static MachinePortState grid(boolean generator,boolean input,boolean exhaust) {
        if (!generator) return BASIC;
        return input?(exhaust?GRID_FULL:GRID_IN):(exhaust?GRID_OUT:POWER_ONLY);
    }

    MachinePortState withCompute(boolean enabled) {
        return switch (this) {
            case FULL,FULL_COMPUTE -> enabled?FULL_COMPUTE:FULL;
            case NO_INPUT,NO_INPUT_COMPUTE -> enabled?NO_INPUT_COMPUTE:NO_INPUT;
            case GRID_FULL,GRID_FULL_COMPUTE -> enabled?GRID_FULL_COMPUTE:GRID_FULL;
            case GRID_IN,GRID_IN_COMPUTE -> enabled?GRID_IN_COMPUTE:GRID_IN;
            case GRID_OUT,GRID_OUT_COMPUTE -> enabled?GRID_OUT_COMPUTE:GRID_OUT;
            case POWER_ONLY,POWER_COMPUTE -> enabled?POWER_COMPUTE:POWER_ONLY;
            default -> this;
        };
    }

    int count() { return modes.length; }
    int at(int row) { return modes[row]; }

    static int material(int mode) {
        return switch (mode&7) {
            case 1,INPUT_POWER -> 1;
            case 2,OUTPUT_POWER -> 2;
            default -> 0;
        };
    }

    // 未设置的输入面只接收邻机送来的物料，输出面默认主动送出
    static boolean automatic(CompoundTag tag,String key) {
        return tag.contains(key)?tag.getBoolean(key):key.equals("Push");
    }

    // 没有配置物料面时不查询邻机，复合端口只看其中的物料通道
    static boolean transfers(int[] sides,boolean pull,boolean push) {
        for (int mode:sides) {
            int role=material(mode);
            if (role==1 && pull || role==2 && push) return true;
        }
        return false;
    }

    static boolean power(int mode) { int base=mode&7; return base>=3 && base<=5; }
    static boolean compute(int mode) { return (mode&COMPUTE)!=0; }

    static int gridBase(int mode) {
        return switch (mode&7) {
            case INPUT_POWER -> 1;
            case OUTPUT_POWER -> 3;
            case REDSTONE -> 0;
            default -> mode&7;
        };
    }

    static boolean gridPower(int mode) {
        int base=mode&7;
        return base==2 || base==INPUT_POWER || base==OUTPUT_POWER;
    }

    private boolean allows(int mode) {
        for (int entry:modes) if (entry==mode) return true;
        return false;
    }

    // 拆掉整机时仅暂停失效的通道，同面的供电仍保留
    int current(int mode) {
        if (mode==REDSTONE && this!=BASIC && this!=DRIVER && this!=SERVER) return mode;
        if (mode<0 || mode>13 || (mode&7)>5) return 0;
        int base=mode&7;
        if (base==INPUT_POWER || base==OUTPUT_POWER) {
            int direction=generator?gridBase(base):material(base);
            int energy=generator?2:3;
            if (this==DRIVER || this==BASIC) return 0;
            if (!allows(direction)) base=energy;
        } else if (!allows(base)) base=0;
        return base|(allows(COMPUTE)?mode&COMPUTE:0);
    }

    int next(int mode,boolean reverse) {
        return next(mode,reverse,false);
    }

    int next(int mode,boolean reverse,boolean signal) {
        int candidate=current(mode);
        do candidate=Math.floorMod(candidate+(reverse?-1:1),14);
        while (candidate!=current(candidate) || candidate==REDSTONE && !signal);
        return candidate;
    }

    boolean overlays() { return this!=BASIC && this!=DRIVER; }
    boolean hasCompute() { return allows(COMPUTE); }

    int toggle(int mode,boolean computing) {
        int value=current(mode);
        if (!overlays() || value==REDSTONE) return value;
        if (computing) return hasCompute()?value^COMPUTE:value;
        int energy=generator?2:3;
        int base=value&7;
        int changed=switch (base) {
            case 0 -> energy;
            case INPUT_POWER,OUTPUT_POWER -> generator?gridBase(base):material(base);
            default -> base==energy?0:base==1?INPUT_POWER:OUTPUT_POWER;
        };
        return changed|(value&COMPUTE);
    }

    boolean includes(int mode,int channel) {
        if (channel==COMPUTE) return compute(mode);
        if (channel==0) return mode==0;
        if (this==BASIC || this==DRIVER) return mode==channel;
        if (generator) return channel==2?gridPower(mode):gridBase(mode)==channel;
        return channel==3?power(mode):material(mode)==channel;
    }

    Component labels(int mode,IntFunction<Component> label) {
        if (mode==REDSTONE) return Component.translatable("menu.miststar.machine.port.6");
        if (allows(mode)) return label.apply(mode);
        var result=Component.empty();
        boolean first=true;
        for (int channel:modes) if (includes(mode,channel)) {
            if (!first) result.append(" + ");
            result.append(label.apply(channel));
            first=false;
        }
        return result;
    }

    static Component describe(int mode) {
        return describe(mode,false,false);
    }

    static Component describe(int mode,boolean pull,boolean push) {
        return FULL_COMPUTE.labels(mode,channel->{
            if (channel==1 && pull) return PhaseTank.Mode.PULL.label();
            if (channel==2 && push) return PhaseTank.Mode.PUSH.label();
            return Component.translatable("menu.miststar.machine.port."+channel);
        });
    }

    static Component describe(GridPowerEntity grid,Factories.Line line,int mode) {
        return grid.portOptions(line).labels(mode,channel->switch (channel) {
            case 0 -> PhaseTank.Mode.OFF.label();
            case 1 -> Inspect.powerInput(grid,line,grid.pull);
            case 2 -> Component.translatable("inspect.miststar.power_out");
            case 3 -> Inspect.powerExhaust(grid,line);
            default -> describe(channel);
        });
    }

    // 低十位保留原有五面，16 起存各面的扩展位，中间仍给主动开关与整机标记
    static int encode(int[] sides,boolean pull,boolean push) {
        int bits=(pull?1024:0)|(push?2048:0);
        for (int i=0;i<sides.length;i++) bits|=((sides[i]&3)|((sides[i]&12)<<14))<<(2*i);
        return bits;
    }

    static void decode(int bits,int[] sides) {
        for (int i=0;i<sides.length;i++) {
            int face=bits>>>(2*i);
            sides[i]=(face&3)|((face>>>14)&12);
        }
    }

    // 只刷新当前面的已加载导管，不等待外部设备的轮询周期
    static void changed(BlockEntity machine,int index) {
        var level=machine.getLevel();
        if (level==null || level.isClientSide || machine.isRemoved()) return;
        var front=machine.getBlockState().getValue(Machines.FACING);
        var side=MachinePorts.side(machine,front,index);
        dirty(level,machine.getBlockPos().relative(side));
        MachineRedstone.refreshWire(machine,side);
        FactoryPorts.changed(machine,index,front);
    }

    static void dirty(Level level,BlockPos pos) {
        if (level.isClientSide || !level.hasChunkAt(pos)) return;
        if (level.getBlockState(pos).getBlock() instanceof Conduits.DecorativeWire wire) {
            wire.changed(level,pos);
        } else if (level.getBlockEntity(pos) instanceof ConduitEntity pipe) {
            pipe.dirty=true;
            pipe.invalidateRoutes();
        }
    }
}
