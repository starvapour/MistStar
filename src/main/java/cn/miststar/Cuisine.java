package cn.miststar;

import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

final class Cuisine {
    // 一次烹调消耗每种食材各一件，另需一只碗。营养和饱和修正按每一份计
    record Dish(String id,String station,int servings,int nutrition,float saturation,int ticks,List<String> ingredients) {}

    static final List<Dish> DISHES=List.of(
            new Dish("feast_cap_griddle","skillet",3,2,0.36f,160,
                    List.of("miststar:bubble_cap","miststar:leaf_meal","miststar:auk_egg")),
            new Dish("feast_auk_roll","skillet",4,2,0.38f,180,
                    List.of("miststar:auk_egg","miststar:dried_ribbonweed","miststar:leaf_meal","miststar:sunback_milk_bucket")),
            new Dish("feast_leaper_cutlet","skillet",3,3,0.48f,200,
                    List.of("miststar:leaper","miststar:leaf_meal","miststar:auk_egg")),
            new Dish("feast_sunback_hash","skillet",4,3,0.59f,240,
                    List.of("miststar:sunback","miststar:bubble_cap","miststar:dried_anchorgrass","miststar:leaf_meal")),
            new Dish("feast_violet_venison","skillet",3,4,0.55f,240,
                    List.of("miststar:bellhart","miststar:irrigator_violet_berry","miststar:hollow_gourd_sap","miststar:bubble_cap")),
            new Dish("feast_glazed_eel","skillet",3,3,0.52f,260,
                    List.of("miststar:bipolar_eel_meat","miststar:golden_nectar","miststar:dried_ribbonweed","miststar:hollow_gourd_sap")),
            new Dish("feast_reef_fritters","skillet",4,2,0.48f,180,
                    List.of("miststar:whitestone_clam_meat","miststar:auk_egg","miststar:dried_ribbonweed")),
            new Dish("feast_honey_folds","skillet",3,3,0.40f,200,
                    List.of("miststar:leaf_meal","miststar:auk_egg","miststar:sunback_milk_bucket","miststar:golden_nectar","miststar:hollow_gourd_sap")),

            new Dish("feast_cap_buns","steamer",3,2,0.38f,220,
                    List.of("miststar:leaf_meal","miststar:bubble_cap","miststar:dried_anchorgrass","miststar:sunback_milk_bucket")),
            new Dish("feast_gourd_custard","steamer",3,2,0.36f,200,
                    List.of("miststar:hollow_gourd_sap","miststar:bellhart_milk_bucket","miststar:auk_egg")),
            new Dish("feast_striped_parcels","steamer",4,2,0.45f,220,
                    List.of("miststar:sevenstripe_slice","miststar:auk_egg","miststar:dried_ribbonweed","miststar:leaf_meal")),
            new Dish("feast_stonehide_patties","steamer",4,3,0.59f,300,
                    List.of("miststar:stonehide","miststar:bubble_cap","miststar:dried_ribbonweed","miststar:leaf_meal")),
            new Dish("feast_bream_pillows","steamer",3,3,0.48f,240,
                    List.of("miststar:silver_bream_meat","miststar:auk_egg","miststar:leaf_meal")),
            new Dish("feast_berry_blossoms","steamer",4,2,0.37f,260,
                    List.of("miststar:irrigator_violet_berry","miststar:leaf_meal","miststar:sunback_milk_bucket","miststar:rain_canopy_nectar","miststar:hollow_gourd_sap")),
            new Dish("feast_chaff_dumplings","steamer",3,3,0.53f,280,
                    List.of("miststar:sea_chaff_bug_egg","miststar:dried_ribbonweed","miststar:leaf_meal","miststar:bubble_cap")),
            new Dish("feast_snow_clouds","steamer",4,3,0.54f,320,
                    List.of("miststar:snowfield_furball_meat","miststar:bubble_cap","miststar:leaf_meal","miststar:sunback_milk_bucket","miststar:auk_egg")),

            new Dish("feast_cream_caps","stockpot",3,2,0.39f,240,
                    List.of("miststar:bellhart_milk_bucket","miststar:bubble_cap","miststar:leaf_meal","miststar:dried_anchorgrass")),
            new Dish("feast_shore_broth","stockpot",4,2,0.47f,240,
                    List.of("miststar:whitestone_clam_meat","miststar:dried_ribbonweed","miststar:dried_anchorgrass","miststar:bubble_cap")),
            new Dish("feast_auk_stew","stockpot",3,3,0.52f,300,
                    List.of("miststar:white_auk","miststar:bubble_cap","miststar:leaf_meal")),
            new Dish("feast_violet_braise","stockpot",4,3,0.59f,360,
                    List.of("miststar:stonehide","miststar:irrigator_violet_berry","miststar:hollow_gourd_sap")),
            new Dish("feast_river_chowder","stockpot",4,3,0.56f,320,
                    List.of("miststar:leaper","miststar:silver_bream_meat","miststar:bellhart_milk_bucket","miststar:dried_ribbonweed")),
            new Dish("feast_honey_gourd","stockpot",3,2,0.36f,200,
                    List.of("miststar:hollow_gourd_sap","miststar:sunback_milk_bucket","miststar:rain_canopy_nectar","miststar:leaf_meal")),
            new Dish("feast_eel_clam_pot","stockpot",3,4,0.56f,380,
                    List.of("miststar:bipolar_eel_meat","miststar:whitestone_clam_meat","miststar:dried_ribbonweed","miststar:bubble_cap")),
            new Dish("feast_wild_pot","stockpot",4,5,0.68f,480,
                    List.of("miststar:sunback","miststar:white_auk","miststar:sevenstripe_fish","miststar:dried_ribbonweed","miststar:bubble_cap")),

            new Dish("feast_eel_club","skillet",3,4,0.52f,300,
                    List.of("miststar:bipolar_eel_meat","miststar:dried_anchorgrass","miststar:leaf_meal","miststar:auk_egg","miststar:dried_ribbonweed"))
    );

    static MobEffectInstance bonus(Dish dish) {
        return switch (dish.id()) {
            case "feast_violet_venison" -> new MobEffectInstance(MobEffects.MOVEMENT_SPEED,20*60,0);
            case "feast_glazed_eel" -> new MobEffectInstance(MobEffects.NIGHT_VISION,20*60,0);
            case "feast_chaff_dumplings" -> new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,20*30,0);
            case "feast_snow_clouds" -> new MobEffectInstance(MobEffects.SLOW_FALLING,20*40,0);
            case "feast_river_chowder" -> new MobEffectInstance(MobEffects.DOLPHINS_GRACE,20*45,0);
            case "feast_wild_pot" -> new MobEffectInstance(Conditions.AMPHIBIOUS,20*75,0);
            case "feast_eel_club" -> new MobEffectInstance(Conditions.polar(),20*90,0);
            default -> null;
        };
    }

    private Cuisine() {}
}
