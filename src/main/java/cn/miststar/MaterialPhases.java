package cn.miststar;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.FluidType;

final class MaterialPhases {
    private MaterialPhases() {}

    private record Temperature(int celsius,int light) {
        static Temperature from(com.google.gson.JsonObject entry) {
            return new Temperature(entry.get("celsius").getAsInt(),entry.get("light").getAsInt());
        }
    }

    private record Material(int rgb,String family,String surface,Temperature liquid,Temperature gas) {}
    private record Forms(MineralFluids liquid, Supplier<? extends Fluid> vapor, Supplier<VaporCloud> cloud) {}
    private static final Map<String,Material> DEFINITIONS=definitions();
    static final List<String> MATERIALS=List.copyOf(DEFINITIONS.keySet());
    private static final Map<String,Forms> FORMS=new LinkedHashMap<>();

    // 注册表只读随包发布的清单，资源包重载不改变已注册的材料
    private static Map<String,Material> definitions() {
        var result=new LinkedHashMap<String,Material>();
        try (var stream=MaterialPhases.class.getResourceAsStream("/data/miststar/material_phases.json")) {
            if (stream==null) throw new IllegalStateException("Missing material phases");
            var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            for (var entry:json.entrySet()) {
                var mat=entry.getValue().getAsJsonObject();
                result.put(entry.getKey(),new Material(Integer.parseInt(mat.get("rgb").getAsString(),16),
                        mat.get("family").getAsString(),mat.get("surface").getAsString(),
                        Temperature.from(mat.getAsJsonObject("liquid")),
                        Temperature.from(mat.getAsJsonObject("gas"))));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return result;
    }

    static String liquidId(String material) {
        return material.equals("crude_oil")?material:"molten_"+material;
    }

    static boolean existingLiquid(String material) {
        return material.equals("crude_oil") || material.equals("sulfur");
    }

    static Fluid liquid(String material) { return FORMS.get(material).liquid.source.get(); }
    static Fluid vapor(String material) { return FORMS.get(material).vapor.get(); }
    static VaporCloud cloud(String material) { return FORMS.get(material).cloud.get(); }
    static String texture(String material) { return DEFINITIONS.get(material).surface; }

    static boolean organic(String material) { return DEFINITIONS.get(material).family.equals("organic"); }

    static int color(String material) { return 0xff000000 | DEFINITIONS.get(material).rgb; }

    static int celsius(String key,boolean gas) {
        var mat=DEFINITIONS.get(key);
        return (gas?mat.gas:mat.liquid).celsius;
    }

    static int light(String key,boolean gas) {
        var mat=DEFINITIONS.get(key);
        return (gas?mat.gas:mat.liquid).light;
    }

    static String key(Fluid phase) {
        if (phase==net.minecraft.world.level.material.Fluids.EMPTY) return "";
        for (var entry:FORMS.entrySet()) {
            var forms=entry.getValue();
            if (phase==forms.vapor.get() || forms.liquid.source.get().isSame(phase)) return entry.getKey();
        }
        return "";
    }

    private static MineralFluids melt(String key,Material material) {
        if (key.equals("crude_oil")) return MineralFluids.OIL;
        if (key.equals("sulfur")) return MineralFluids.SULFUR;
        var color=mapColor(material.rgb);
        return switch (material.family) {
            case "organic" -> new MineralFluids(key,color,1100,9000);
            case "gem","powder" -> new MineralFluids(key,color,2800,7000);
            case "alloy","metal" -> switch (key) {
                case "mercury" -> new MineralFluids(key,color,13534,1500);
                case "tungsten","iridium","osmium","osmiridium" ->
                        new MineralFluids(key,color,17500,5800);
                default -> new MineralFluids(key,color,7100,4200);
            };
            default -> throw new IllegalArgumentException(material.family);
        };
    }

    private static MapColor mapColor(int rgb) {
        int best=Integer.MAX_VALUE;
        MapColor choice=MapColor.METAL;
        for (int i=1;i<64;i++) {
            var test=MapColor.byId(i);
            if (test==MapColor.NONE) continue;
            int r=(test.col>>16&255)-(rgb>>16&255);
            int g=(test.col>>8&255)-(rgb>>8&255);
            int b=(test.col&255)-(rgb&255);
            int score=r*r+g*g+b*b;
            if (score<best) {
                best=score;
                choice=test;
            }
        }
        return choice;
    }

    static void register(IEventBus bus) {
        PhaseTank.register(bus);
        HyperParticles.register(bus);
        DEFINITIONS.forEach((key,material)-> {
            MineralFluids liquid=melt(key,material);
            String name=key+"_vapor";
            var type=MineralFluids.TYPES.register(name,()->new FluidType(FluidType.Properties.create()
                    .density(-1).viscosity(100).temperature(material.gas.celsius+273)
                    .lightLevel(material.gas.light).canSwim(false).canDrown(false)));
            var vapor=MineralFluids.FLUIDS.register(name,()->new MaterialVapor(type));
            var cloud=Miststar.BLOCKS.register(name,()->new VaporCloud(key));
            FORMS.put(key,new Forms(liquid,vapor,cloud));
        });
    }
}
