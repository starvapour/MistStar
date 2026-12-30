package cn.miststar;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

// 物品注册和无存档的配方浏览阶段使用默认值，进入世界后使用服务端同步的配置。
final class MachineTuning {
    private MachineTuning() {}

    private static final ModConfigSpec.IntValue[][] RATES=new ModConfigSpec.IntValue[Conduits.Kind.values().length][6];
    private static final ModConfigSpec.IntValue[][] MODULES=new ModConfigSpec.IntValue[6][2];
    static final ModConfigSpec SPEC;

    static {
        var builder=new ModConfigSpec.Builder();
        ProcessorTuning.define(builder);
        PowerTuning.define(builder);
        TankTuning.define(builder);
        StorageConfig.define(builder);
        LogisticsTuning.define(builder);
        ComputeServer.define(builder);
        PipeAssemblerTuning.define(builder);
        ComputeLoad.define(builder);
        builder.comment("Shared transfer limit per channel per tick, in items, mB, FE or GFLOP.").push("pipes");
        int[][] defaults={{1,1,1,4,16,64},{50,125,250,1000,8000,32000},
                {100,250,750,2000,64000,256000},{0,0,1000,4000,16000,64000},{0,0,0,64,256,1024}};
        for (var kind:Conduits.Kind.values()) {
            if (kind==Conduits.Kind.BUNDLE) continue;
            builder.push(kind.name().toLowerCase(Locale.ROOT));
            for (int t=0;t<6;t++) {
                int n=defaults[kind.ordinal()][t];
                if (n>0) RATES[kind.ordinal()][t]=builder.defineInRange(MachineGuide.TIERS.get(t),n,1,kind.maximumRate());
            }
            builder.pop();
        }
        builder.pop();
        builder.comment("Bonus per installed module in percent for each socket type.").push("modules");
        define(builder,0,"drive",25,12,100);
        define(builder,1,"return",4,8,12);
        define(builder,2,"catch",5,10,15);
        builder.comment("Overrides for energy-vein modules, independent of the host machine tier.").push("vein");
        define(builder,3,"drive",35,18,100);
        define(builder,4,"return",6,12,12);
        define(builder,5,"catch",8,15,15);
        builder.pop();
        builder.pop();
        SPEC=builder.build();
    }

    private static void define(ModConfigSpec.Builder builder,int row,String name,int drive,int recovery,int max) {
        builder.push(name);
        MODULES[row][0]=builder.defineInRange("driveSide",drive,0,max);
        MODULES[row][1]=builder.defineInRange("recoverySide",recovery,0,max);
        builder.pop();
    }

    static int get(ModConfigSpec.IntValue value) {
        return SPEC!=null && SPEC.isLoaded()?value.getAsInt():value.getDefault();
    }

    static int rate(Conduits.Kind kind,int tier) {
        if (tier<0 || tier>=6) return 0;
        var field=RATES[kind.ordinal()][tier];
        return field==null?0:get(field);
    }

    static int bonus(String module,boolean drive) {
        return bonus(module,drive,4);
    }

    static int bonus(String module,boolean drive,int tier) {
        if (tier<4 || tier>5) return 0;
        if (module.equals("enrich")) return tier==5?2:1;
        int index=switch (module) {
            case "drive" -> 0;
            case "return" -> 1;
            case "catch" -> 2;
            default -> -1;
        };
        return index<0?0:get(MODULES[index+(tier==5?3:0)][drive?0:1]);
    }

    static Component module(String part) {
        return module(part,4);
    }

    static Component module(String part,int tier) {
        return Component.translatable("factory.miststar."+part,bonus(part,true,tier),bonus(part,false,tier));
    }
}
