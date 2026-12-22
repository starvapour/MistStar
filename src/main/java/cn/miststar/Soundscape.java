package cn.miststar;

import net.minecraft.util.RandomSource;
import java.util.LinkedHashMap;
import java.util.List;

final class Soundscape {
    static final List<String> TRACKS=List.of("drift","prayer","forest_echo","meteor","glade","silverleaf",
            "falling","ripples","weightless","wilds","tide","lanterns","ice_hymn","ember_march","storm_whisper",
            "stellar_escapement","meteor_expanse","silicon_hymn","frost_gate");

    record Scene(String biome,int altitude,boolean underwater,boolean sheltered,boolean night,boolean rain,int moons) {}

    static String pick(Scene scene,String last,RandomSource random) {
        switch (scene.biome) {
            case "past_cocoon": {
                var themes=List.of("stellar_escapement","weightless","meteor","meteor_expanse");
                int previous=themes.indexOf(last);
                int pick=random.nextInt(previous<0?themes.size():themes.size()-1);
                return themes.get(previous>=0 && pick>=previous?pick+1:pick);
            }
            case "shuanglin": return "ice_hymn";
            case "gangli": return "ember_march";
            case "qingshang": return "storm_whisper";
        }
        var pool=new LinkedHashMap<String,Integer>();
        // 海面为高度零，深潜和洞穴有独立的曲库
        if (scene.underwater && scene.altitude<=-10) {
            pool.put("ripples",5);
            pool.put("wilds",3);
            pool.put("falling",2);
        } else if (!scene.underwater && (scene.biome.equals("deep_caverns") || scene.sheltered && scene.altitude<0)) {
            pool.put("wilds",4);
            pool.put("falling",3);
        } else {
            if (scene.biome.equals("cloud_vault")) {
                pool.put("weightless",6);
                pool.put("meteor",5);
                pool.put("drift",3);
            } else if (scene.underwater || List.of("star_isles","xiankong_mountain","abyss","rainbow_shelf","polar_sea").contains(scene.biome)) {
                pool.put("drift",5);
                pool.put("tide",4);
                pool.put("ripples",2);
            } else if (List.of("moonlight_forest","gulong_rainforest","indigo_glade").contains(scene.biome)) {
                pool.put("forest_echo",5);
                pool.put("silverleaf",4);
                pool.put("glade",3);
            } else {
                pool.put("lanterns",4);
                pool.put("glade",3);
                pool.put("drift",2);
            }
            if (!scene.underwater && !scene.sheltered) {
                if (scene.rain) {
                    pool.put("ripples",7);
                    pool.put("falling",5);
                } else {
                    if (scene.night) pool.put("prayer",12);
                    if (scene.altitude>=40 || List.of("prairie","northern_plains","qiumo_desert","tianhuang_barrens","xundi_rift","polar_ice","tianzhu_mountain","xiankong_mountain").contains(scene.biome))
                        pool.put("meteor",scene.night ? 6 : 3);
                    if (scene.moons==3) {
                        pool.put("weightless",28);
                        pool.put("meteor",14);
                    }
                }
            }
        }
        pool.remove(last);
        int draw=random.nextInt(pool.values().stream().mapToInt(Integer::intValue).sum());
        for (var entry : pool.entrySet()) {
            draw-=entry.getValue();
            if (draw<0) return entry.getKey();
        }
        throw new IllegalStateException();
    }
}
