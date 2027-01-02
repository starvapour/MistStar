package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import cn.miststar.AtlasTree.Node;

// 星图、配方跳转和检索共用个人制作记录，附属条目不单独发送未读通知
final class ExpeditionGuide {
    static final String ANTIMATTER="charged_antimatter";
    private static final String FLIGHT="machine_age_vein";
    private static final Set<String> RESEARCH=Set.copyOf(Research.IDS);
    private static final Set<String> GEAR=Set.copyOf(Suit.IDS);
    private static final Map<String,String> PROCESS=Map.ofEntries(
        Map.entry("rocket_alcu","melter/annealing"),Map.entry("rocket_hot_alloy","alloy/vacuum"),
        Map.entry("rocket_chamber","alloy/vacuum"),Map.entry("rocket_sheet","roller"),
        Map.entry("rocket_liner","roller/lathe"),Map.entry("rocket_pump_rotor","roller/lathe"),
        Map.entry("rocket_valve","roller/lathe"),Map.entry("rocket_nozzle","molder"),
        Map.entry("rocket_inertial","fitter"),Map.entry("rocket_tracker","fitter"),
        Map.entry("rocket_turbopump","fitter"));

    private ExpeditionGuide() {}

    static String gate(String key) {
        if (key.startsWith("rocket_") || GEAR.contains(key) || key.equals("suit_systems")) return FLIGHT;
        if (key.startsWith("research_") || key.equals(MachineGuide.RESEARCH) || RESEARCH.contains(key)
                || key.equals(ANTIMATTER) || key.equals(Research.DATA)) return MachineGuide.RESEARCH;
        return null;
    }

    static boolean structure(String key) {
        return key.equals(Research.COLLIDER) || key.equals(Research.TRAP) || RocketPlan.IDS.contains(key);
    }

    private static Node item(String id,Node... children) {
        var path=RESEARCH.contains(id)?"fitter":PROCESS.get(id);
        return new Node(id,MachineGuide.item(id),id.equals(Research.GRAVITY)?null:path==null?id:"industry/"+path+"/"+id,children);
    }

    private static Node group(String key,List<String> ids) {
        return new Node(key,MachineGuide.item(ids.getFirst()),null,ids.stream().map(ExpeditionGuide::item).toArray(Node[]::new));
    }

    static Node research() {
        var antimatter=new Node(ANTIMATTER,null,null,item(Research.TRAP));
        var data=new Node(Research.DATA,MachineGuide.item(Research.DATA),null);
        return new Node(MachineGuide.RESEARCH,Research.get(Research.COLLIDER),null,
                item(Research.COLLIDER,antimatter,data),
                group("research_pipes",List.of(Research.MAGNETIC,Research.GRAVITY)),
                group("research_structure",Research.IDS.subList(4,Research.IDS.size())),
                new Node("research_modules",Research.get("beam_synchronizer"),null));
    }

    record Order(String machine,Rocket.Recipe recipe) {}
    private static class Catalog {
        static final Map<String,Order> WORK=new HashMap<>();
        static {
            for (var machine:RocketPlan.IDS) for (var recipe:Rocket.recipes(machine)) {
                String key=BuiltInRegistries.ITEM.getKey(recipe.result().getItem()).getPath();
                WORK.put(key,new Order(machine,recipe));
            }
        }
    }

    static Order order(String key) { return key.startsWith("rocket_")?Catalog.WORK.get(key):null; }

    static Node rocket() {
        var rows=new ArrayList<Node>();
        rows.add(new Node("rocket_propellant",MachineGuide.item("super_electrolyzer"),null));
        var parts=new ArrayList<String>();
        for (String id:RocketRecipes.ITEMS) if (order(id)==null) parts.add(id);
        rows.add(group("rocket_components",parts));
        rows.add(group("rocket_building",RocketRecipes.BLOCKS.stream().filter(id->order(id)==null).toList()));
        for (var machine:RocketPlan.IDS) {
            var children=Rocket.recipes(machine).stream().map(r->item(BuiltInRegistries.ITEM.getKey(r.result().getItem()).getPath()));
            rows.add(new Node(machine,Rocket.get(machine),machine,children.toArray(Node[]::new)));
        }
        return new Node("rocket_industry",Rocket.get(RocketPlan.PAD),null,rows.toArray(Node[]::new));
    }

    static Node lifeSupport() { return group("suit_systems",Suit.IDS); }

    // 沿用第一类科技投影的局部左轴。科研装配表的横坐标从朝北时的西边开始
    static List<Factories.Cell> layout(String key) {
        var cells=new ArrayList<Factories.Cell>();
        if (RocketPlan.IDS.contains(key)) {
            for (var p:RocketPlan.parts(key)) cells.add(new Factories.Cell(p.x(),p.y(),p.z(),p.id()));
        } else {
            boolean tank=key.equals(Research.TRAP);
            for (var p:ResearchPlan.layout(tank)) cells.add(new Factories.Cell(ResearchPlan.half(tank)-p.x(),p.y(),p.z(),p.id()));
        }
        cells.sort(java.util.Comparator.comparing(c->!c.part().equals(key)));
        return List.copyOf(cells);
    }
}
