package cn.miststar;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.ModConfigSpec;

// 需求按已成型机组而非单格控制器计算，基础车削、蚀刻和真空冶炼可在架设首台服务器前独立运行
final class ComputeLoad {
    private static final Map<String,Load> LINES=new LinkedHashMap<>();

    private static final class Load {
        final int[] defaults;
        final ModConfigSpec.IntValue[] values;

        Load(String name,int... defaults) {
            LINES.put(name,this);
            this.defaults=defaults;
            values=new ModConfigSpec.IntValue[defaults.length];
        }

        int firstTier() { return 6-defaults.length; }

        int demand(int tier) {
            int index=tier-firstTier();
            if (index<0 || index>=defaults.length) return 0;
            return values[index]==null?defaults[index]:MachineTuning.get(values[index]);
        }
    }

    static {
        new Load("wash",8,32,128);
        new Load("sorting",12,48,192);
        new Load("optics",16,64,256);
        new Load("flotation",48,192);
        new Load("fraction",64,256);
        new Load("cryo",96,384);
        new Load("resonance",512);
        new Load("fusion",1024);
        new Load("evaporation",8,32,128);
        new Load("micronizer",8,32,128);
        new Load("coating",16,64,256);
        new Load("lithography",16,64,256);
        new Load("annealing",16,64,256);
        new Load("deposition",384);
        new Load("distillation",8,32,128);
        new Load("cracking",8,32,128);
        new Load("polymerization",12,48,192);
        new Load("compression",8,32,128);
        new Load("liquefaction",64,256);
    }

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Computing demand of formed machines in GFLOP per tick at full speed.").push("compute_load");
        LINES.forEach((name,load)->{
            builder.push(name);
            for (int i=0;i<load.defaults.length;i++)
                load.values[i]=builder.defineInRange(MachineGuide.TIERS.get(load.firstTier()+i),load.defaults[i],1,Integer.MAX_VALUE);
            builder.pop();
        });
        builder.pop();
    }

    static int demand(String line,int tier) {
        var entry=LINES.get(line);
        return entry==null?0:entry.demand(tier);
    }

    static int demand(BlockEntity tile) {
        if (tile instanceof RocketCore rocket) return rocket.demand();
        int tier;
        if (tile instanceof MachineEntity e && e.tier>=3 && e.tier<=5) tier=e.tier;
        else if (tile instanceof GridPowerEntity e && e.tier==5 && e.kind.equals("generator")) tier=e.tier;
        else return 0;
        // 接口与仪表只关心装配图，无需再扫描各插槽的性能加成
        var plan=Factories.workingPlan(tile);
        return plan==null?0:demand(plan.id(),tier);
    }

    // 加工以百分之一工步计，发电以 FE 计，余数只属于同一额定需求，供算为零时连余数也不动
    private int remainder,divisor;

    int advance(BlockEntity machine,int demand,int rate) {
        int supplied=ComputeNetwork.draw(machine,demand);
        if (supplied<=0) return -1;
        long credit=(long)supplied*rate+(demand==divisor?remainder:0);
        divisor=demand;
        remainder=(int)(credit%demand);
        return (int)(credit/demand);
    }

    void reset() { remainder=divisor=0; }

    void save(CompoundTag tag) {
        if (remainder!=0) {
            tag.putInt("ComputeRemainder",remainder);
            tag.putInt("ComputeDivisor",divisor);
        }
    }

    void load(CompoundTag tag) {
        divisor=tag.getInt("ComputeDivisor");
        remainder=Math.clamp(tag.getInt("ComputeRemainder"),0,Math.max(0,divisor-1));
    }
}
