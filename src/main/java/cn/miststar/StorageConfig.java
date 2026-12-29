package cn.miststar;

import java.util.Locale;
import net.neoforged.neoforge.common.ModConfigSpec;

final class StorageConfig {
    private static final ModConfigSpec.IntValue[][] UNITS=new ModConfigSpec.IntValue[4][4];
    private static final ModConfigSpec.IntValue[][] RATES=new ModConfigSpec.IntValue[4][4];
    private static final ModConfigSpec.IntValue[] TYPES=new ModConfigSpec.IntValue[4];

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Capacity per installed unit. The transfer limit applies to each port separately.").push("storage");
        int[] capacity={256000,64000,64000,256};
        int[][] rates={{4000,16000,64000,256000},{1000,4000,32000,128000},{3000,8000,256000,1024000},{4,16,64,256}};
        for (var kind:Storage.Kind.values()) {
            int k=kind.ordinal();
            builder.push(kind.name().toLowerCase(Locale.ROOT));
            for (int i=0;i<4;i++) {
                builder.push(MachineGuide.TIERS.get(i+2));
                UNITS[k][i]=builder.defineInRange("capacity",capacity[k]<<(i*2),1,Integer.MAX_VALUE);
                RATES[k][i]=builder.defineInRange("transfer",rates[k][i],1,Integer.MAX_VALUE);
                if (kind==Storage.Kind.ITEM) TYPES[i]=builder.defineInRange("types",16<<i,1,1048576);
                builder.pop();
            }
            builder.pop();
        }
        builder.pop();
    }

    private static int get(ModConfigSpec.IntValue[] values,int tier) {
        return tier>=2 && tier<=5?MachineTuning.get(values[tier-2]):0;
    }

    static int unit(Storage.Kind kind,int tier) { return get(UNITS[kind.ordinal()],tier); }
    static int rate(Storage.Kind kind,int tier) { return get(RATES[kind.ordinal()],tier); }
    static int types(int tier) { return get(TYPES,tier); }
}
