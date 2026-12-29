package cn.miststar;

import net.neoforged.neoforge.common.ModConfigSpec;

final class PipeAssemblerTuning {
    private PipeAssemblerTuning() {}

    private record Settings(ModConfigSpec.IntValue ticks,ModConfigSpec.IntValue cost,ModConfigSpec.IntValue capacity,
                            ModConfigSpec.IntValue rate,ModConfigSpec.IntValue items) {}
    private static final Settings[] TIERS=new Settings[6];

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("管道装配机装配与拆解共用工作时间，物品速率为整机每刻的收发总量")
                .push(PipeAssembler.KIND);
        int[] durations={100,80,40,20,10,5};
        for (int tier=0;tier<TIERS.length;tier++) {
            builder.push(MachineGuide.TIERS.get(tier));
            var ticks=builder.defineInRange("ticks",durations[tier],1,32000);
            if (tier<2) TIERS[tier]=new Settings(ticks,null,null,null,null);
            else TIERS[tier]=new Settings(ticks,
                    builder.defineInRange("energyPerTick",16<<(tier-2),1,1_000_000_000),
                    builder.defineInRange("energyCapacity",MachineEntity.CAPACITY,1,1_000_000_000),
                    builder.defineInRange("energyRate",1000<<(2*(tier-2)),1,1_000_000_000),
                    builder.defineInRange("itemsPerTick",1<<(2*(tier-2)),1,4096));
            builder.pop();
        }
        builder.pop();
    }

    static int duration(int tier) { return MachineTuning.get(TIERS[tier].ticks); }
    static int cost(int tier) { return tier<2?0:MachineTuning.get(TIERS[tier].cost); }
    static int capacity(int tier) { return tier<2?0:Math.max(cost(tier),MachineTuning.get(TIERS[tier].capacity)); }
    static int rate(int tier) { return tier<2?0:MachineTuning.get(TIERS[tier].rate); }
    static int items(int tier) { return tier<2?0:MachineTuning.get(TIERS[tier].items); }
}
