package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class IndustryGoods {
    private IndustryGoods() {}

    static final List<String> METALS=List.of(
            "copper","iron","gold","tin","zinc","aluminum",
            "osmium","lead","silver","nickel","uranium","antimony",
            "tungsten","platinum","iridium","cobalt","magnesium","lithium",
            "manganese","bronze","brass","aluminum_bronze","constantan","shape_memory_bronze",
            "magnalium","silumin","solder","hard_lead","silver_braze","steel",
            "manganese_steel","spring_steel","nickel_steel","tungsten_steel","cast_iron","invar",
            "kovar","alnico","silicon_steel","nickel_aluminide","magnetocaloric_alloy","electrum",
            "rose_gold","iron_platinum","osmiridium","aluminum_cerium","lanthanum_nickel","samarium_cobalt",
            "cerium","lanthanum","samarium");
    private static final Set<String> WIRES=Set.of(
            "copper","gold","silver","aluminum","iron","steel",
            "constantan","electrum","nickel","platinum","invar","solder");
    private static final List<String> PARTS=List.of(
            "sawdust","press_cake","rare_earth_concentrate","casting_mold_ingot","casting_mold_plate","casting_mold_gear",
            "casting_mold_rod","insulating_ceramic","ceramic_filter","graphite_electrode","precision_bearing","rotor",
            "field_winding","servo","etchant","polished_wafer","etched_board","capacitor",
            "control_unit","vacuum_substrate","superconducting_core","flux_crystal","resonant_matrix","vein_core",
            "manganese_tin_charge","manganese_iron_charge","aluminum_copper_charge",
            "spring_steel_billet","alnico_billet","rocket_alcu_billet","ancient_debris_concentrate",
            "nickel_contact_board","tinned_copper_wire","galvanized_rotor","silver_clad_wire",
            "gold_contact_substrate","ceramic_coated_winding","nickel_sealed_magnet","iridium_contact_plate",
            "drive_shaft","heat_exchanger","laminated_stator","flux_coupler",
            "lithium_cell","heavy_water_sample","deuterium_pellet","sealed_uranium_rod","spent_fuel_rod",
            "copper_boiler_coil","activated_carbon","sorption_filter","turbine_blade",
            "resin_gasket","stasis_valve","thornfruit_nozzle","servo_wing","levitation_core");
    static final List<String> IDS=items();

    private static List<String> items() {
        var ids=new ArrayList<String>();
        for (String form:List.of("plate","rod","gear","wire")) for (String metal:METALS) {
            if (form.equals("wire") && !WIRES.contains(metal)) continue;
            ids.add(metal+"_"+form);
        }
        ids.addAll(PARTS);
        ids.addAll(RunningParts.IDS);
        ids.addAll(List.of("petroleum_coke","coke","semi_coke","resin_char","industrial_plastic","synthetic_rubber",
                "polymer_resin","photoresist","primed_wafer","plastic_sheet","high_pressure_seal","carbon_fiber",
                "carbon_composite","vacuum_jacket","relief_valve","cryo_coupler","cryogenic_magnet"));
        return List.copyOf(ids);
    }

    static void register() {
        for (String id:IDS) Wildlife.item(id,()->id.equals("vacuum_jacket")?ProcessFluids.jacketItem():RunningParts.item(id));
    }
}
