package cn.miststar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

final class AlloyGuide {
    private AlloyGuide() {}

    static final String ROOT="alloys";
    static final String RARE_ROOT="rare_earths";
    static final Set<String> GROUPS=Set.of(
            "alloy_group_steels","alloy_group_copper","alloy_group_light","alloy_group_precious",
            "alloy_group_solders","alloy_group_magnetic","alloy_group_special");
    private static final Map<String,List<ResourceLocation>> SAMPLES=new HashMap<>();
    private static final Map<String,String> SOURCES=new HashMap<>();
    static final List<String> ALLOYS=Alloys.ALLOYS.stream().map(id->page("alloy_",id)).toList();
    static final List<String> RARE_EARTHS=Alloys.RARE_EARTHS.stream().map(id->page("rare_earth_",id)).toList();
    static final Set<String> KEYS=Set.copyOf(Stream.concat(ALLOYS.stream(),RARE_EARTHS.stream()).toList());

    static {
        for (String tool:MineralTools.ids()) {
            String ingot=tool.substring(0,tool.lastIndexOf('_'))+"_ingot";
            if (SOURCES.containsKey(ingot)) SOURCES.put(tool,SOURCES.get(ingot));
        }
    }

    private static String page(String category,String id) {
        String key=category+id;
        SAMPLES.put(key,List.of(Cocoon.id(id+"_ingot"),Cocoon.id(id+"_block")));
        for (String suffix:List.of("_ingot","_dust","_nugget","_block","_vapor"))
            SOURCES.put(id+suffix,key);
        SOURCES.put(MaterialPhases.liquidId(id)+"_bucket",key);
        return key;
    }

    static boolean category(String key) { return ROOT.equals(key) || RARE_ROOT.equals(key) || GROUPS.contains(key); }

    static String source(ResourceLocation id) {
        return id.getNamespace().equals("miststar")?SOURCES.getOrDefault(id.getPath(),""):"";
    }

    static List<ResourceLocation> specimens(String key) { return SAMPLES.getOrDefault(key,List.of()); }
}
