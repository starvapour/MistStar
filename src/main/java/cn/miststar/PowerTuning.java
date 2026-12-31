package cn.miststar;

import java.util.LinkedHashMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

final class PowerTuning {
    private PowerTuning() {}

    private static final Map<String,Scale> TIERS=new LinkedHashMap<>();
    static final Scale BUFFER=new Scale("generator_capacity_fe",32000,128000,512000,2048000);
    static final Scale STORAGE=new Scale("cell_capacity_fe",256000,1024000,4096000,16384000);
    static final Scale TRANSFER=new Scale("transfer_fe_per_tick",1000,4000,16000,64000);
    static final Scale ITEMS=new Scale("items_per_tick",1,4,16,64);
    static final Scale EFFICIENCY=new Scale("fuel_percent",100,125,150,200);
    private static final Scale WATER_RATE=new Scale("solar_water_mb_per_tick",0,1000,8000,32000);
    private static final Scale HEAT_CAPACITY=new Scale("geothermal_capacity_mb",4000,16000,64000,256000);
    private static final Scale HEAT_RATE=new Scale("geothermal_mb_per_tick",250,1000,8000,32000);
    private static ModConfigSpec.IntValue waterCapacity,waterUse,heatMinimum,stationGrowth,gasCapacity,steamCapacity;
    private static final Map<String,Scale> MACHINES=Map.of(
            MachineGuide.HAND,new Scale("hand_fe_per_tick",2,8,32,128),
            "generator",new Scale("thermal_fe_per_tick",32,128,512,2048),
            "geothermal_generator",new Scale("geothermal_fe_per_tick",48,192,768,3072),
            "biomass_generator",new Scale("biomass_fe_per_tick",24,96,384,1536),
            "solar_generator",new Scale("solar_fe_per_tick",8,32,128,512),
            "isotope_generator",new Scale("isotope_fe_per_tick",0,128,256,512));

    private static final Values STATIONS=new Values("station_fe_per_tick",
            "wind",256,"hydro",384,"turbine",8192,"geothermal",12288,"biomass",6144,
            "solar",4096,"combined_cycle",65536,"fission",98304,"fusion",262144,"gas_turbine",32768);
    private static final Values FUELS=new Values("fuel_fe",
            "coal",25600,"lignite",12800,"log",4800,"planks",600,"biomass",600,"cake",1200,
            "lava",320000,"uranium_nugget",256000,"uranium_ingot",24576000,"hydrogen",65536000,
            "deuterium_tritium",131072000);
    private static final Values MULTIPLIERS=new Values("station_percent",
            "turbine",300,"combined_cycle",600,"geothermal",400,"biomass",400,"transfer",800);

    static final class Scale {
        private final int[] defaults;
        private final ModConfigSpec.IntValue[] fields=new ModConfigSpec.IntValue[4];

        private Scale(String name,int... defaults) {
            this.defaults=defaults;
            TIERS.put(name,this);
        }

        int get(int tier) {
            if (tier<2 || tier>5) return 0;
            int index=tier-2;
            return fields[index]==null?defaults[index]:MachineTuning.get(fields[index]);
        }

        void define(ModConfigSpec.Builder builder,String key,int index) {
            if (defaults[index]==0) return;
            int max=this==ITEMS?64:this==EFFICIENCY?10000:Integer.MAX_VALUE;
            fields[index]=builder.defineInRange(key,defaults[index],this==HEAT_CAPACITY?1000:1,
                    this==HEAT_CAPACITY || this==HEAT_RATE?16000000:max);
        }
    }

    private static final class Values {
        private final String name;
        private final Map<String,Integer> defaults=new LinkedHashMap<>();
        private final Map<String,ModConfigSpec.IntValue> fields=new LinkedHashMap<>();

        Values(String name,Object... pairs) {
            this.name=name;
            for (int i=0;i<pairs.length;i+=2) defaults.put((String)pairs[i],(Integer)pairs[i+1]);
        }

        int get(String key,int fallback) {
            var field=fields.get(key);
            return field==null?defaults.getOrDefault(key,fallback):MachineTuning.get(field);
        }

        void define(ModConfigSpec.Builder builder,String comment,int max) {
            builder.comment(comment).push(name);
            defaults.forEach((key,value)->fields.put(key,builder.defineInRange(key,value.intValue(),1,max)));
            builder.pop();
        }
    }

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Power generation, storage and shared transfer limits. Values apply to new fuel charges.").push("power");
        for (int tier=2;tier<=5;tier++) {
            builder.push(MachineGuide.TIERS.get(tier));
            for (var entry:TIERS.entrySet()) entry.getValue().define(builder,entry.getKey(),tier-2);
            builder.pop();
        }
        heatMinimum=builder.defineInRange("minimum_melt_celsius",700,26,100000);
        stationGrowth=builder.defineInRange("station_percent_per_tier",400,100,10000);
        STATIONS.define(builder,"FE/t at each station's first working tier, before modules.",Integer.MAX_VALUE);
        builder.comment("Feedwater capacity per boiler and water per generating tick of a solar tower.").push("solar_tower");
        waterCapacity=builder.defineInRange("capacity_mb",16000,1000,16000000);
        waterUse=builder.defineInRange("use_mb_per_tick",10,1,16000000);
        builder.pop();
        builder.comment("Capacity in mB of each separate reactor gas tank.").push("reactor");
        gasCapacity=builder.defineInRange("capacity_mb",16000,1000,16000000);
        builder.pop();
        builder.comment("Steam storage in mB per station, independent of reactor products.").push("steam");
        steamCapacity=builder.defineInRange("capacity_mb",16000,1000,16000000);
        builder.pop();
        FUELS.define(builder,"FE per fuel item, 1000 mB of lava or one paired gas charge. The uranium_ingot setting "
                +"sets the yield of a sealed uranium rod. Isotope, fission and fusion yields are independent of tier.",Integer.MAX_VALUE);
        MULTIPLIERS.define(builder,"Station fuel yield and shared transfer limit as percentages of the controller.",10000);
        builder.pop();
    }

    static int production(String kind,int tier) {
        var scale=MACHINES.get(kind);
        return scale==null?0:scale.get(tier);
    }

    static int production(String line,String kind,int tier) {
        if (line.isEmpty()) return production(kind,tier);
        int minimum=Factories.minimum(line);
        if (tier<minimum || tier>5) return 0;
        int power=STATIONS.get(line,0);
        for (int i=minimum;i<tier;i++) power=scale(power,stationGrowth==null?400:MachineTuning.get(stationGrowth));
        return power;
    }

    // 已有世界中裂变热值的配置键保留，实际投入只接受封装组件。
    static int fuel(String group) { return FUELS.get(group.equals("sealed_uranium_rod")?"uranium_ingot":group,0); }
    static int heatMinimum() { return heatMinimum==null?700:MachineTuning.get(heatMinimum); }
    static int heatCapacity(int tier) { return HEAT_CAPACITY.get(tier); }
    static int heatRate(int tier) { return HEAT_RATE.get(tier); }
    static int waterCapacity() { return waterCapacity==null?16000:MachineTuning.get(waterCapacity); }
    static int waterUse() { return waterUse==null?10:MachineTuning.get(waterUse); }
    static int waterRate(int tier) { return WATER_RATE.get(tier); }
    static int gasCapacity() { return gasCapacity==null?16000:MachineTuning.get(gasCapacity); }
    static int steamCapacity() { return steamCapacity==null?16000:MachineTuning.get(steamCapacity); }
    static int gasRate(int tier) { return TankTuning.rate(true,tier); }
    static int percent(String key) { return MULTIPLIERS.get(key,100); }

    static int scale(int value,int percent) {
        if (value==0 || percent==0) return 0;
        return Math.clamp((long)value*percent/100,1,Integer.MAX_VALUE);
    }
}
