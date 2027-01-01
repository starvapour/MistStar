package cn.miststar;

import java.util.List;

final class RocketRecipes {
    static final List<String> BLOCKS=List.of(
            "rocket_foundation","rocket_girder","rocket_rail","rocket_actuator",
            "rocket_umbilical","rocket_deflector","rocket_lander");
    static final List<String> ITEMS=List.of(
            "rocket_alcu","rocket_sheet","rocket_hot_alloy","rocket_liner",
            "rocket_chamber","rocket_nozzle","rocket_pump_rotor","rocket_turbopump",
            "rocket_valve","rocket_inertial","rocket_tracker","rocket_guidance",
            "rocket_barrel","rocket_dome","rocket_ring","rocket_interstage",
            "rocket_hydrogen_tank","rocket_oxygen_tank","rocket_main_engine","rocket_vacuum_engine",
            "rocket_descent_engine","rocket_first_stage","rocket_booster","rocket_second_stage",
            "rocket_transfer_stage","rocket_cabin","rocket_fairing");

    static void register() {
        Rocket.recipe("rocket_former","rocket_barrel",1,180,"rocket_sheet",4);
        Rocket.recipe("rocket_former","rocket_dome",2,180,"rocket_sheet",3,"aluminum_rod",1);
        Rocket.recipe("rocket_former","rocket_ring",2,140,"rocket_sheet",2,"magnalium_rod",2);
        Rocket.recipe("rocket_former","rocket_interstage",1,200,"carbon_composite",3,"rocket_ring",2,"servo",2);
        Rocket.recipe("rocket_welder","rocket_hydrogen_tank",1,360,
                "rocket_barrel",2,"rocket_dome",2,"rocket_ring",2,"rocket_valve",2,"vacuum_jacket",2);
        Rocket.recipe("rocket_welder","rocket_oxygen_tank",1,280,
                "rocket_barrel",1,"rocket_dome",2,"rocket_ring",2,"rocket_valve",2,"insulating_ceramic",1);
        Rocket.recipe("rocket_engine_assembler","rocket_main_engine",1,360,
                "rocket_chamber",1,"rocket_nozzle",1,"rocket_turbopump",2,"rocket_valve",2,"servo",2,"control_unit",1);
        Rocket.recipe("rocket_engine_assembler","rocket_vacuum_engine",1,360,
                "rocket_chamber",1,"rocket_nozzle",1,"rocket_turbopump",2,"rocket_valve",2,"rocket_hot_alloy",2,"control_unit",1);
        Rocket.recipe("rocket_engine_assembler","rocket_descent_engine",1,240,
                "rocket_chamber",1,"rocket_nozzle",1,"rocket_valve",4,"control_unit",1,"servo",2,"heat_exchanger",1);
        Rocket.recipe("rocket_shipyard","rocket_first_stage",1,520,
                "rocket_main_engine",3,"rocket_hydrogen_tank",2,"rocket_oxygen_tank",2,"rocket_interstage",1,"rocket_guidance",1,"rocket_ring",2);
        Rocket.recipe("rocket_shipyard","rocket_booster",1,320,
                "rocket_main_engine",1,"rocket_hydrogen_tank",1,"rocket_oxygen_tank",1,"rocket_dome",1,"rocket_ring",2,"servo",2);
        Rocket.recipe("rocket_shipyard","rocket_second_stage",1,400,
                "rocket_vacuum_engine",1,"rocket_hydrogen_tank",1,"rocket_oxygen_tank",1,"rocket_interstage",1,"control_unit",1);
        Rocket.recipe("rocket_shipyard","rocket_transfer_stage",1,360,
                "rocket_vacuum_engine",1,"rocket_hydrogen_tank",1,"rocket_oxygen_tank",1,"rocket_guidance",1,"lithium_cell",2);
        Rocket.recipe("rocket_welder","rocket_cabin",1,260,
                "rocket_barrel",1,"rocket_dome",2,"rocket_guidance",1,"lithium_cell",4,"rocket_valve",2,"heat_exchanger",2);
        Rocket.recipe("rocket_shipyard","rocket_lander",1,460,
                "rocket_cabin",1,"rocket_descent_engine",1,"magnalium_rod",4,"insulating_ceramic",4,"rocket_hydrogen_tank",1,"rocket_oxygen_tank",1);
        Rocket.recipe("rocket_shipyard","rocket_fairing",1,240,
                "carbon_composite",6,"rocket_ring",1,"servo",2,"insulating_ceramic",2);
    }
}
