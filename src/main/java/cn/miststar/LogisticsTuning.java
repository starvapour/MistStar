package cn.miststar;

import net.neoforged.neoforge.common.ModConfigSpec;

final class LogisticsTuning {
    private LogisticsTuning() {}

    private record Settings(ModConfigSpec.IntValue cost,ModConfigSpec.IntValue capacity,
                            ModConfigSpec.IntValue rate,ModConfigSpec.IntValue[] limits) {}
    private static final Settings[] TIERS=new Settings[6];

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("铁制及以上物流驱动器每面每刻最多转运一批，成功才扣费。energyRate 为所有电力接口合计的 FE/t。",
                "各介质上限为每批件数或 mB，0 表示跟随同代管道满速。实际流量仍受整条管路限制。")
                .push("logistics");
        for (int tier=2;tier<=5;tier++) {
            builder.push(MachineGuide.TIERS.get(tier));
            var cost=builder.defineInRange("energyPerBatch",8<<(tier-2),1,1_000_000_000);
            var capacity=builder.defineInRange("energyCapacity",MachineEntity.CAPACITY,1,1_000_000_000);
            var rate=builder.defineInRange("energyRate",1000<<(2*(tier-2)),1,1_000_000_000);
            var limits=new ModConfigSpec.IntValue[]{
                    builder.defineInRange("itemLimit",0,0,Conduits.Kind.ITEM.maximumRate()),
                    builder.defineInRange("liquidLimit",0,0,Conduits.Kind.LIQUID.maximumRate()),
                    builder.defineInRange("gasLimit",0,0,Conduits.Kind.GAS.maximumRate())};
            TIERS[tier]=new Settings(cost,capacity,rate,limits);
            builder.pop();
        }
        builder.pop();
    }

    static int cost(int tier) { return tier<2?0:MachineTuning.get(TIERS[tier].cost); }
    static int capacity(int tier) { return tier<2?0:Math.max(cost(tier),MachineTuning.get(TIERS[tier].capacity)); }
    static int rate(int tier) { return tier<2?0:MachineTuning.get(TIERS[tier].rate); }

    static int limit(Conduits.Kind kind,int tier) {
        if (!kind.cargo()) return 0;
        if (tier<2) return kind.rate(tier);
        int limit=MachineTuning.get(TIERS[tier].limits[kind.ordinal()]);
        return limit==0?kind.rate(tier):limit;
    }
}
