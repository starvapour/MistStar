package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

/** 每个可工作的单格机型按材质独立调节。组装后的机组沿用机头数值，再应用插件。 */
final class ProcessorTuning {
    private ProcessorTuning() {}

    private static final int MAX_FE=1_000_000_000, MAX_MB=16_000_000;
    private static final int[] LIQUID_RATES={0,0,250,1000,8000,32000};
    private static final Map<String,Settings[]> PROCESSORS=new HashMap<>();
    private record Settings(ModConfigSpec.IntValue speed,ModConfigSpec.IntValue energyPerStep,
            ModConfigSpec.IntValue energyCapacity,ModConfigSpec.IntValue fluidCapacity,
            ModConfigSpec.IntValue energyRate,ModConfigSpec.IntValue fluidRate,ModConfigSpec.IntValue itemRate) {}

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("单格加工机按机种和材质设置。每刻最多完成一批，手摇设备仅在操作期间推进。",
                "speed 是每刻加工步数，energyPerStep 是每步消耗的 FE。插件效果在此基础上结算。",
                "energyCapacity 为储电上限（至少容纳一步），fluidCapacity 为每个内仓的 mB 上限。",
                "调低容量保留原有存量。单次投料或产出超过容量时，请增大对应的储量。",
                "energyRate、fluidRate、itemRate 分别为每刻所有自动接口合计的 FE、mB 和物品数量。")
                .push("processors");
        for (String kind:MachineGuide.TYPES) {
            builder.push(kind);
            var family=new Settings[MachineGuide.TIERS.size()];
            for (int tier=0;tier<family.length;tier++) {
                if (!Machines.operational(kind,tier)) continue;
                boolean electric=tier>=2;
                boolean fluid=kind.equals("freezer") || IndustrialFluids.inlet(kind,tier) || IndustrialFluids.outlet(kind);
                int speed=electric?1<<(tier-2):tier+1;
                int items=speed*speed;
                int minCost=kind.equals("electrolyzer")?Electrolysis.MIN_STEP_FE:1;
                builder.push(MachineGuide.TIERS.get(tier));
                family[tier]=new Settings(
                        builder.defineInRange("speed",speed,1,1024),
                        electric?builder.defineInRange("energyPerStep",16,minCost,1024):null,
                        electric?builder.defineInRange("energyCapacity",MachineEntity.CAPACITY,1,MAX_FE):null,
                        fluid?builder.defineInRange("fluidCapacity",MachineEntity.WATER,1000,MAX_MB):null,
                        electric?builder.defineInRange("energyRate",1000*items,1,MAX_FE):null,
                        electric && fluid?builder.defineInRange("fluidRate",LIQUID_RATES[tier],1,MAX_MB):null,
                        electric?builder.defineInRange("itemRate",items,1,64):null);
                builder.pop();
            }
            PROCESSORS.put(kind,family);
            builder.pop();
        }
        builder.pop();
    }

    private static final Settings NONE=new Settings(null,null,null,null,null,null,null);
    private static Settings settings(String kind,int tier) {
        var family=PROCESSORS.get(kind);
        if (family==null || tier<0 || tier>=family.length || family[tier]==null) return NONE;
        return family[tier];
    }

    private static int read(ModConfigSpec.IntValue setting) {
        return setting==null?0:MachineTuning.get(setting);
    }
    static int speed(String kind,int tier) { return read(settings(kind,tier).speed); }
    static int energyPerStep(String kind,int tier) { return read(settings(kind,tier).energyPerStep); }
    static int energyCapacity(String kind,int tier) {
        var s=settings(kind,tier);
        return Math.max(IndustrialWork.peakStepCost(kind,read(s.energyPerStep)),read(s.energyCapacity));
    }
    static int fluidCapacity(String kind,int tier) { return read(settings(kind,tier).fluidCapacity); }
    static int energyRate(String kind,int tier) { return read(settings(kind,tier).energyRate); }
    static int fluidRate(String kind,int tier) { return read(settings(kind,tier).fluidRate); }
    static int itemRate(String kind,int tier) { return read(settings(kind,tier).itemRate); }
}
