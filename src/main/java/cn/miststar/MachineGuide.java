package cn.miststar;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;

/** 机型目录可直接阅读，制作记录只开启下一个时代的介绍。 */
final class MachineGuide {
    private MachineGuide() {}

    static final String ROOT="tech1_machines";
    static final String LINES="tech1_factories";
    static final String POWER_ROOT="tech1_power";
    static final String COMPUTE_ROOT="tech1_compute";
    static final String LOGISTICS_ROOT="tech1_logistics";
    static final String STORAGE_ROOT="tech1_storage";
    static final String RESEARCH="tech2_research";
    static final List<String> ROOTS=List.of(ROOT,LINES,POWER_ROOT,COMPUTE_ROOT,LOGISTICS_ROOT,STORAGE_ROOT);
    static final String TABLE="metal_crafting_table";
    static final String WRENCH="machine_wrench";
    static final String DRIVER="machine_"+LogisticsDriver.KIND;
    static final List<String> SERVER_PARTS=List.of(ComputeServer.RACK,ComputeServer.TRAY,ComputeServer.HEAT);
    static final List<String> BASIC=List.of("mill","kiln","alloy","sifter","press","freezer");
    static final List<String> EXTRA=List.of("sawmill","squeezer","roller","wiremill","melter","caster","filler","pump","rock_former","assembler",
            "molder","fitter","electrolyzer");
    static final List<String> TYPES=java.util.stream.Stream.concat(BASIC.stream(),EXTRA.stream()).toList();
    static final String HAND="hand_generator";
    static final String ISOTOPE="isotope_generator";
    static final List<String> POWER=List.of("generator","geothermal_generator","biomass_generator",
            "solar_generator",ISOTOPE,HAND,"cell");
    static final List<String> PIPES=List.of("item_pipe","liquid_pipe","gas_pipe","energy_pipe","compute_pipe","bundle_pipe");
    static final List<String> GROUPS=List.of("machine_workshop","machine_processing","machine_shaping","machine_fluids",
            "machine_pipes","logistics_devices","machine_power","power_storage",
            "power_renewable_stations","power_thermal_stations","power_nuclear_stations",
            "compute_core","compute_array",
            "machine_assembly","machine_modules",
            "factory_ore_lines","factory_forming_lines","factory_microfab_lines","factory_thermal_lines","factory_process_lines",
            "machine_storage","storage_units","storage_parts");
    static final List<String> TIERS=List.of("wood","stone","iron","cnc","super","vein");
    static final List<String> AGES=TIERS.stream().map(t->"machine_age_"+t).toList();

    static final List<String> WRENCHES=variants(WRENCH);

    static String storagePage(Storage.Part part) {
        return "storage_"+part.name().toLowerCase(java.util.Locale.ROOT);
    }

    static String storagePage(Storage.Kind kind) {
        return storagePage(Storage.Part.valueOf(kind.name()));
    }

    private static List<String> variants(String type) {
        var ids=new ArrayList<String>();
        for (int tier=type.equals(ISOTOPE)?3:0;tier<TIERS.size();tier++) ids.add(TIERS.get(tier)+"_"+type);
        ids.add("ice_"+type);
        return List.copyOf(ids);
    }

    // Survey 建立可解锁集合时不访问任何注册对象，机型表在首次按物品查询时初始化。
    private static final class Index {
        static final Map<String,List<String>> MODELS=models();
        static final Map<String,String> PAGES=pages();

        private static Map<String,List<String>> models() {
            var result=new LinkedHashMap<String,List<String>>();
            for (var family:List.of(TYPES,POWER,PIPES)) for (String type:family)
                result.put("machine_"+type,variants(type));
            result.put("machine_battery",PortableBattery.ids());
            for (boolean gas:new boolean[]{false,true}) {
                String key=gas?PhaseTank.GAS:PhaseTank.LIQUID;
                var variants=new ArrayList<String>();
                for (int tier=0;tier<PhaseTank.TIERS;tier++) variants.add(PhaseTank.tank(gas,tier));
                variants.add(key+"_ice");
                result.put(key,List.copyOf(variants));
            }
            result.put(WRENCH,WRENCHES);
            result.put(DRIVER,LogisticsDriver.ids());
            result.put("machine_server",ComputeServer.ids());
            for (String kind:SERVER_PARTS) result.put("machine_"+kind,ComputeServer.ids(kind));
            result.put("machine_pipe_assembler",PipeAssembler.ids());
            result.put(TABLE,List.of(TABLE,"ice_"+TABLE));
            for (String part:Factories.parts()) result.put("factory_"+part,Factories.variants(part));
            for (var part:Storage.Part.values()) {
                var variants=new ArrayList<String>();
                for (int tier=0;tier<=TIERS.size();tier++) variants.add(Storage.id(part,tier));
                result.put(storagePage(part),List.copyOf(variants));
            }
            return Map.copyOf(result);
        }

        private static Map<String,String> pages() {
            var pages=new LinkedHashMap<String,String>();
            MODELS.forEach((page,ids)->ids.forEach(id->pages.put(id,page)));
            return Map.copyOf(pages);
        }
    }

    static String source(String id) { return Index.PAGES.getOrDefault(id,""); }
    static boolean machine(String page) { return Index.MODELS.containsKey(page); }
    static List<String> models(String page) { return Index.MODELS.getOrDefault(page,List.of()); }
    static Item item(String id) { return BuiltInRegistries.ITEM.get(Cocoon.id(id)); }
    static boolean serverPlan(String page) {
        return page.equals("machine_server") || page.startsWith("machine_") && SERVER_PARTS.contains(page.substring(8));
    }

    // 展示能开工的首档
    static int firstModel(String page) {
        if (serverPlan(page) || page.equals("machine_compute_pipe")) return 3;
        if (page.startsWith("storage_") && machine(page)) return 2;
        if (page.startsWith("factory_")) return Factories.minimum(page.substring(8));
        if (!page.startsWith("machine_")) return 0;
        String type=page.substring("machine_".length());
        if (type.equals(ISOTOPE)) return 0;
        if (TYPES.contains(type)) return Machines.minimum(type);
        return POWER.contains(type) || type.equals("battery") || type.equals("energy_pipe")?2:0;
    }

    static String nextAge(String id) {
        var page=source(id);
        if (page.isEmpty() || page.equals(TABLE) || page.equals(WRENCH) || serverPlan(page) && !page.equals("machine_server")
                || page.startsWith("factory_") || page.endsWith("_pipe")
                || page.equals("storage_shell") || page.equals("storage_port")) return "";
        int tier=models(page).indexOf(id);
        if (page.equals("machine_"+ISOTOPE)) tier+=3;
        return tier==5?RESEARCH:tier>=0 && tier+1<AGES.size()?AGES.get(tier+1):"";
    }

    static void crafted(ServerPlayer player,ItemStack output,Container input) {
        if (output.isEmpty() || player instanceof FakePlayer) return;
        var id=BuiltInRegistries.ITEM.getKey(output.getItem());
        if (!id.getNamespace().equals("miststar")) return;
        var next=nextAge(id.getPath());
        if (next.isEmpty() || Survey.known(player).contains(next)) return;
        // 原机修补、改装后出同款的事件不算制成一台新机。
        for (int i=0;i<input.getContainerSize();i++)
            if (input.getItem(i).is(output.getItem())) return;
        Survey.unlock(player,next);
    }
}
