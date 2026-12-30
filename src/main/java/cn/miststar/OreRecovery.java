package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

import static java.util.Map.entry;

final class OreRecovery {
    private OreRecovery() {}

    // 以无时运自然掉落范围核算增量，候选表按整矿记录伴生物
    private record Deposit(int low,int high,List<String> minerals) {
        Deposit(String... items) { this(1,1,List.of(items)); }
        Deposit(int low,int high,String... items) { this(low,high,List.of(items)); }
    }

    private static final Map<String,Deposit> DEPOSITS=Map.ofEntries(
            entry("iron",new Deposit("apatite","copper_dust")),
            entry("gold",new Deposit("silver_dust","minecraft:quartz","copper_dust")),
            entry("copper",new Deposit(2,5,"iron_dust","zinc_dust","minecraft:quartz")),
            entry("tin",new Deposit("minecraft:quartz","fluorite","tungsten_dust")),
            entry("zinc",new Deposit("lead_dust","iron_dust","minecraft:quartz")),
            entry("aluminum",new Deposit("iron_dust","minecraft:quartz")),
            entry("lead",new Deposit("zinc_dust","silver_dust","fluorite")),
            entry("silver",new Deposit("lead_dust","zinc_dust","minecraft:quartz")),
            entry("nickel",new Deposit("copper_dust","iron_dust","cobalt_dust")),
            entry("cobalt",new Deposit("nickel_dust","copper_dust","iron_dust")),
            entry("osmium",new Deposit("copper_dust","iron_dust")),
            entry("uranium",new Deposit("lead_dust","copper_dust","fluorite")),
            entry("antimony",new Deposit("cinnabar","minecraft:quartz","lead_dust")),
            entry("tungsten",new Deposit("tin_dust","minecraft:quartz","fluorite")),
            entry("platinum",new Deposit("nickel_dust","copper_dust","iron_dust")),
            entry("iridium",new Deposit("osmium_dust","platinum_dust","iron_dust")),
            entry("magnesium",new Deposit("iron_dust","minecraft:quartz")),
            entry("lithium",new Deposit("minecraft:quartz","apatite","tin_dust")),
            entry("manganese",new Deposit("nickel_dust","copper_dust","cobalt_dust")),

            entry("fluorite",new Deposit(2,4,"minecraft:quartz","apatite","tin_dust")),
            entry("apatite",new Deposit(2,3,"iron_dust","fluorite")),
            entry("cinnabar",new Deposit("antimony_dust","iron_dust","minecraft:quartz")),
            entry("niter",new Deposit(1,3,"magnesium_dust","rock_salt")),
            entry("sulfur",new Deposit(1,3,"rock_salt","iron_dust")),
            entry("salt",new Deposit(2,4,"magnesium_dust","sulfur")),
            entry("monazite",new Deposit("iron_dust","minecraft:quartz","tin_dust")),
            entry("lignite_coal",new Deposit("minecraft:quartz","iron_dust","aluminum_dust")),
            entry("ruby",new Deposit("magnesium_dust","apatite")),
            entry("sapphire",new Deposit("iron_dust","apatite")),
            entry("peridot",new Deposit("iron_dust","magnesium_dust")),
            entry("diamond",new Deposit("peridot","iron_dust")),
            entry("emerald",new Deposit("iron_dust","minecraft:quartz")),
            entry("lapis",new Deposit(4,9,"iron_dust","magnesium_dust")),
            entry("quartz",new Deposit("fluorite","iron_dust")));

    static boolean supports(String line) {
        return switch (line) {
            case "wash","flotation","fraction","sorting" -> true;
            default -> false;
        };
    }

    record Yield(int extra,List<ItemStack> companions) {}

    record Profile(boolean ore,int low,int high,int perDrop,int dustChance,List<ItemStack> companions) {
        int bonus(RandomSource random,int level) {
            if (!ore || level==0) return 0;
            // 复用原版矿石时运分布，只取自然掉落因时运增加的部分
            int drops=low==high?low:random.nextIntBetweenInclusive(low,high);
            int extra=Math.max(0,random.nextInt(level+2)-1);
            return drops*extra*perDrop;
        }

        Yield roll(RandomSource random,Factories.Line line) {
            int extra=bonus(random,line.fortune());
            if (dustChance>0 && random.nextInt(100)<dustChance) extra++;
            var products=new ArrayList<ItemStack>();
            // 每个捕集器独立判定并有放回抽样，不限制整批的伴生数量
            for (int chance:line.collectors()) {
                if (random.nextInt(100)<chance)
                    products.add(companions.get(random.nextInt(companions.size())).copy());
            }
            return new Yield(extra,products);
        }
    }

    private static boolean metal(String material) {
        return Minerals.METALS.contains(material) || material.equals("iron") || material.equals("gold") || material.equals("copper");
    }

    // 粗矿只在金属粒中抽取，先筛选候选，命中后无需补抽
    private static List<ItemStack> companions(Deposit deposit,boolean ore) {
        var choices=new ArrayList<ItemStack>();
        for (String key:deposit.minerals) {
            if (ore) {
                var id=key.contains(":")?ResourceLocation.parse(key):Cocoon.id(key);
                choices.add(new ItemStack(BuiltInRegistries.ITEM.get(id)));
            } else if (key.endsWith("_dust")) {
                var material=key.substring(0,key.length()-5);
                if (metal(material)) choices.add(new ItemStack(switch (material) {
                    case "iron" -> Items.IRON_NUGGET;
                    case "gold" -> Items.GOLD_NUGGET;
                    default -> Machines.item(material+"_nugget");
                }));
            }
        }
        return List.copyOf(choices);
    }

    // 金属粉与整颗晶体各自按同材质的矿块标签匹配，不让固定副产或再生配方参与抽取
    static Profile profile(IndustrialRecipe recipe) {
        if (!supports(recipe.line()) || recipe.firstCount()!=1 || recipe.secondCount()!=0 || recipe.mold()
                || !recipe.inputFluid().is(Fluids.WATER) || !recipe.outputFluid().isEmpty() || !recipe.byproduct().isEmpty()
                || !recipe.bark().isEmpty() || recipe.first().isCustom() || !recipe.output().getComponentsPatch().isEmpty()) return null;
        var output=BuiltInRegistries.ITEM.getKey(recipe.output().getItem());
        boolean crystal=recipe.line().equals("sorting");
        String path=output.getPath();
        String material;
        if (crystal) {
            material=switch (path) {
                case "lapis_lazuli" -> "lapis";
                case "rock_salt" -> "salt";
                default -> path;
            };
            if (!(Minerals.CRYSTALS.contains(material) && output.getNamespace().equals("miststar"))
                    && !(output.getNamespace().equals("minecraft") && switch (path) {
                        case "diamond","emerald","lapis_lazuli","quartz" -> true;
                        default -> false;
                    })) return null;
        } else {
            if (!output.getNamespace().equals("miststar") || !path.endsWith("_dust")) return null;
            material=path.substring(0,path.length()-5);
            if (!metal(material)) return null;
        }
        var deposit=DEPOSITS.get(material);
        var inputs=recipe.first().getItems();
        if (deposit==null || inputs.length==0) return null;
        var ores=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("c","ores/"+material));
        boolean ore=inputs[0].is(ores);
        if (crystal && !ore) return null;
        var tag=ore?ores:TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("c","raw_materials/"+material));
        for (var input:inputs) if (!input.is(tag)) return null;
        int factor=recipe.line().equals("fraction") || crystal && recipe.tier()==5?4:3;
        int count=ore?(deposit.low+deposit.high+1)/2:1;
        if (recipe.output().getCount()!=count*factor) return null;
        int chance=switch (recipe.line()) {
            case "flotation","fraction" -> 10;
            default -> 0;
        };
        return new Profile(ore,deposit.low,deposit.high,crystal?1:factor,chance,companions(deposit,ore));
    }
}
