package cn.miststar;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

final class MineralGuide {
    private MineralGuide() {}

    // 保留目录次序，矿物由两种岩性和各自的采出物共同指向
    static final String AMBER="mineral_amber";
    static final Map<String,ResourceLocation> ENTRIES;
    private static final Map<String,List<ResourceLocation>> SPECIMENS=new HashMap<>();
    private static final Map<String,Map<String,List<ResourceLocation>>> LUNAR=new HashMap<>();
    private static final Map<ResourceLocation,String> SOURCES=new HashMap<>();

    private static void register(Map<String,ResourceLocation> entries,String key,String namespace,String icon,String... products) {
        var id=ResourceLocation.fromNamespaceAndPath(namespace,icon);
        entries.put(key,id);
        SOURCES.put(id,key);
        for (var product:products) SOURCES.put(id.withPath(product),key);
    }

    static {
        var entries=new LinkedHashMap<String,ResourceLocation>();
        for (var material:List.of("coal","copper","iron","gold","redstone","lapis","emerald","diamond")) {
            String key="mineral_"+material;
            String ore=material+"_ore";
            register(entries,key,"minecraft",ore,"deepslate_"+ore,material+"_block");
            if (Set.of("copper","iron","gold").contains(material)) {
                SOURCES.put(ResourceLocation.fromNamespaceAndPath("miststar",material+"_dust"),key);
                for (var id:List.of("raw_"+material,"raw_"+material+"_block",material+"_ingot"))
                    SOURCES.put(ResourceLocation.withDefaultNamespace(id),key);
            } else SOURCES.put(ResourceLocation.withDefaultNamespace(material.equals("lapis")?"lapis_lazuli":material),key);
        }
        var netherGold=ResourceLocation.withDefaultNamespace("nether_gold_ore");
        SOURCES.put(netherGold,"mineral_gold");
        SOURCES.put(ResourceLocation.withDefaultNamespace("gold_nugget"),"mineral_gold");
        SOURCES.put(ResourceLocation.withDefaultNamespace("iron_nugget"),"mineral_iron");
        SOURCES.put(Cocoon.id("copper_nugget"),"mineral_copper");
        register(entries,"mineral_quartz","minecraft","nether_quartz_ore","quartz","quartz_block");
        register(entries,"mineral_amethyst","minecraft","amethyst_cluster","amethyst_shard","amethyst_block",
                "budding_amethyst","small_amethyst_bud","medium_amethyst_bud","large_amethyst_bud");
        register(entries,"mineral_ancient_debris","minecraft","ancient_debris","netherite_scrap","netherite_ingot","netherite_block");
        for (var metal:Minerals.METALS) {
            boolean manganese=metal.equals("manganese");
            String key=manganese?"mineral_manganese_nodule":"mineral_"+metal;
            String raw="raw_"+metal,ingot=metal+"_ingot",block=metal+"_block";
            String ore=manganese?"manganese_nodule":metal+"_ore";
            register(entries,key,"miststar",ore,raw,raw+"_block",ingot,metal+"_nugget",metal+"_dust",block);
            if (!manganese) SOURCES.put(ResourceLocation.fromNamespaceAndPath("miststar","deepslate_"+ore),key);
            if (metal.equals("aluminum")) SOURCES.put(ResourceLocation.fromNamespaceAndPath("miststar","bauxite_dust"),key);
        }
        for (var crystal:Minerals.CRYSTALS) {
            String key="mineral_"+crystal,ore=crystal+"_ore";
            String item=crystal.equals("salt")?"rock_salt":crystal;
            register(entries,key,"miststar",ore,"deepslate_"+ore,item,item+"_block",crystal+"_dust");
        }
        register(entries,"mineral_silicate_bloom","miststar","silicate_bloom");
        register(entries,"mineral_quartz_sand","miststar","quartz_sand");
        register(entries,"mineral_banded_ore","miststar","banded_ore");
        register(entries,"mineral_oil_sand","miststar","oil_sand","bitumen");
        register(entries,"mineral_crude_oil","miststar","crude_oil_bucket","crude_oil");
        register(entries,"mineral_natural_gas","miststar","gas_sandstone","depleted_sandstone","natural_gas");
        register(entries,"mineral_molten_sulfur","miststar","molten_sulfur_bucket","molten_sulfur");
        register(entries,AMBER,"miststar",StasisTree.AMBER);
        for (String material:MaterialPhases.MATERIALS) {
            String key=switch (material) {
                case "netherite" -> "mineral_ancient_debris";
                case "manganese" -> "mineral_manganese_nodule";
                case "bauxite" -> "mineral_aluminum";
                case "mercury" -> "mineral_cinnabar";
                case "bitumen" -> "mineral_oil_sand";
                case "amber" -> AMBER;
                default -> "mineral_"+material;
            };
            if (entries.containsKey(key)) {
                SOURCES.putIfAbsent(Cocoon.id(MaterialPhases.liquidId(material)+"_bucket"),key);
                SOURCES.put(Cocoon.id(material+"_vapor"),key);
            }
        }
        ENTRIES=Collections.unmodifiableMap(entries);

        // 同页只展示原矿。仅收录已登记的深层变体，避免误配条带矿等单一形态
        entries.forEach((key,id)->{
            var deep=id.withPath("deepslate_"+id.getPath());
            // 月岩原矿单独保留实物，扫描和拾取沿用该矿种的图鉴进度。
            if (key.equals(SOURCES.get(deep))) {
                var samples=new HashMap<String,List<ResourceLocation>>();
                for (String moon:List.of("shuanglin","gangli","qingshang")) {
                    var pair=List.of(Cocoon.id(moon+"_"+id.getPath()),Cocoon.id(moon+"_deep_"+id.getPath()));
                    for (var sample:pair) SOURCES.put(sample,key);
                    samples.put(moon,pair);
                }
                LUNAR.put(key,samples);
            }
            if (key.equals("mineral_gold")) SPECIMENS.put(key,List.of(id,deep,netherGold));
            else SPECIMENS.put(key,key.equals(SOURCES.get(deep))?List.of(id,deep):List.of(id));
        });
    }

    static List<ResourceLocation> specimens(String key) { return SPECIMENS.getOrDefault(key,List.of()); }

    static List<ResourceLocation> specimens(String key,net.minecraft.world.level.Level level) {
        if (level!=null && Transit.lunar(level) && LUNAR.containsKey(key))
            return LUNAR.get(key).get(level.dimension().location().getPath());
        return specimens(key);
    }

    static String source(ResourceLocation id) { return SOURCES.getOrDefault(id,""); }
}
