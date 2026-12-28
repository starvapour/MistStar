package cn.miststar;

import net.neoforged.neoforge.common.ModConfigSpec;

final class TankTuning {
    private TankTuning() {}

    static final int MAX_CAPACITY=100_000_000;
    private static final int[] DEFAULT_CAPACITY={16000,16000,64000,256000,1024000,4096000};
    // 自动端口的默认值沿用机械管道和加压管道四档的每刻抽取量。
    private static final int[] LIQUID_RATES={0,0,250,1000,8000,32000};
    private static final int[] GAS_RATES={0,0,750,2000,64000,256000};
    private static final ModConfigSpec.IntValue[] CAPACITY=new ModConfigSpec.IntValue[DEFAULT_CAPACITY.length];
    private static final ModConfigSpec.IntValue[] LIQUID_RATE=new ModConfigSpec.IntValue[DEFAULT_CAPACITY.length];
    private static final ModConfigSpec.IntValue[] GAS_RATE=new ModConfigSpec.IntValue[DEFAULT_CAPACITY.length];
    private static ModConfigSpec.IntValue aggregationCapacity;

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("同材质的储液罐和储气罐共用容量设置（mB）。降低容量会保留原有存量，超量时只能取出。",
                "liquidRate、gasRate 分别为每个罐两端合计的自动输送量（mB/刻）。木、石罐仅手动装卸。")
                .push("tanks");
        aggregationCapacity=builder.comment("聚集形储罐容量（mB），上限为存档和网络允许的最大数量。")
                .defineInRange("aggregationCapacity",HyperParticles.CAPACITY,1,HyperParticles.CAPACITY);
        for (int i=0;i<CAPACITY.length;i++) {
            builder.push(MachineGuide.TIERS.get(i));
            CAPACITY[i]=builder.defineInRange("capacity",DEFAULT_CAPACITY[i],1000,MAX_CAPACITY);
            if (i>=2) {
                LIQUID_RATE[i]=builder.defineInRange("liquidRate",LIQUID_RATES[i],1,10_000_000);
                GAS_RATE[i]=builder.defineInRange("gasRate",GAS_RATES[i],1,10_000_000);
            }
            builder.pop();
        }
        builder.pop();
    }

    static int defaultCapacity(int tier) {
        return DEFAULT_CAPACITY[tier];
    }

    static int capacity(int tier) {
        return CAPACITY[tier]==null?defaultCapacity(tier):MachineTuning.get(CAPACITY[tier]);
    }

    static int rate(boolean gas,int tier) {
        var setting=(gas?GAS_RATE:LIQUID_RATE)[tier];
        return setting==null?(gas?GAS_RATES:LIQUID_RATES)[tier]:MachineTuning.get(setting);
    }

    static int aggregationCapacity() {
        return aggregationCapacity==null?HyperParticles.CAPACITY:MachineTuning.get(aggregationCapacity);
    }
}
