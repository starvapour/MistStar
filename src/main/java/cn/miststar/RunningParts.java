package cn.miststar;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.entity.BlockEntity;

// 零件与原料分仓，传送带和自动出料不遍历安装槽
final class RunningParts extends SimpleContainer {
    static final String KEY="RunningParts";
    private record Spec(String family,int tier) {}
    private static final Map<String,Spec> PARTS=new LinkedHashMap<>();
    private static final List<String> GRADES=List.of("iron","cnc","super","vein");
    static final List<String> IDS=ids();

    private static List<String> ids() {
        for (String family:List.of("grinding_head","screen_mesh","press_die","saw_blade","rolling_die","drawing_die",
                "impeller","drill_bit","tool_head","wind_wheel","water_wheel","steam_rotor","compute_chip","agitator")) {
            for (int tier=minimum(family);tier<=5;tier++)
                PARTS.put(GRADES.get(tier-2)+"_"+family,new Spec(family,tier));
        }
        PARTS.put("precision_rotor",new Spec("rotor",4));
        PARTS.put("maglev_rotor",new Spec("rotor",5));
        var ids=new ArrayList<>(PARTS.keySet());
        PARTS.put("rotor",new Spec("rotor",2));
        PARTS.put("galvanized_rotor",new Spec("rotor",3));
        for (String gem:List.of("diamond","ruby","sapphire","peridot","emerald","quartz","lapis","amethyst","ender_pearl","iridescent_gem"))
            ids.add(gem+"_micropowder");
        ids.addAll(List.of("patterned_wafer","sapphire_wafer","iridescent_wafer","iridescent_multilayer_chip",
                "annealed_blank","cryo_blank","coated_lens","exposure_mask","mercury_lamp"));
        return List.copyOf(ids);
    }

    private static int minimum(String family) { return family.equals("steam_rotor") || family.equals("compute_chip") || family.equals("agitator")?3:2; }

    private static Spec spec(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("miststar")?PARTS.get(id.getPath()):null;
    }

    static int grade(ItemStack stack) {
        var part=spec(stack);
        return part==null?0:part.tier;
    }

    static Item item(String id) {
        var part=PARTS.get(id);
        if (part==null) return new Item(new Item.Properties());
        return new Item(new Item.Properties()) {
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
                lines.add(Component.translatable("part.miststar."+part.family).withColor(0x87d8f5));
                if (part.family.equals("compute_chip")) lines.add(ComputeServer.chipStats(part.tier).copy().withColor(0xafdae5));
                else {
                    boolean wheel=part.family.endsWith("_wheel") || part.family.equals("steam_rotor");
                    int steps=part.tier-minimum(part.family);
                    if (part.family.equals("rotor")) lines.add(Component.translatable("part.miststar.output",100+steps*20).withColor(0xafdae5));
                    lines.add(Component.translatable(wheel?"part.miststar.output":"part.miststar.stats",100+steps*20,steps*5).withColor(0xafdae5));
                }
                lines.add(Component.translatable("part.miststar.permanent").withColor(0x97d6a5));
            }
        };
    }

    private static String family(String kind) {
        return switch (kind) {
            case "mill" -> "grinding_head";
            case "sifter" -> "screen_mesh";
            case "molder","press","squeezer" -> "press_die";
            case "sawmill" -> "saw_blade";
            case "roller" -> "rolling_die";
            case "wiremill" -> "drawing_die";
            case "pump","generator","biomass_generator" -> "rotor";
            case "rock_former" -> "drill_bit";
            case "fitter" -> "tool_head";
            case "server" -> "compute_chip";
            default -> "";
        };
    }

    private static int count(String kind,int tier) {
        if (tier<2 || tier>5 || family(kind).isEmpty()) return 0;
        return switch (kind) {
            case "server" -> ComputeServer.chipSlots(tier);
            case "pump" -> 2;
            default -> 1;
        };
    }

    static void hint(List<Component> lines,String kind,int tier) {
        if (count(kind,tier)==0) return;
        var name=Component.translatable("part.miststar."+family(kind));
        if (kind.equals("pump")) name.append(" + ").append(Component.translatable("part.miststar.impeller"));
        lines.add(Component.translatable("part.miststar.requires",name).withColor(0x87d8f5));
    }

    private final BlockEntity owner;
    private final int tier;
    private final String first;
    private final boolean station,pump,squeezer;
    private String installed="",second="";
    private int speed,saving;
    private short appearance;
    private static final String APPEARANCE="Fittings";

    // 每槽只同步三位等级，发电机另以两位标记转子类型，库存和组件留在服务端
    private short encode() {
        int bits=0;
        for (int i=0;i<getContainerSize();i++) {
            var part=spec(getItem(i));
            if (part==null || !canPlaceItem(i,getItem(i))) continue;
            bits|=part.tier<<(3*i);
            if (station) bits|=rotorCode(part.family)<<12;
            if (first.equals("press_die")) bits|=(part.family.equals("agitator")?2:part.family.equals("rotor")?1:0)<<12;
            if (i==1 && part.family.equals("drill_bit")) bits|=1<<12;
        }
        return (short)bits;
    }

    private static int rotorCode(String family) {
        return switch (family) {
            case "wind_wheel" -> 1;
            case "water_wheel" -> 2;
            case "steam_rotor" -> 3;
            default -> 0;
        };
    }

    int visual(String line,int slot) {
        if (appearance==0 || slot<0 || slot>=getContainerSize()) return 0;
        if (station && (appearance>>>12)!=rotorCode(family(line,slot))) return 0;
        if (first.equals("press_die") && (appearance>>>12)!=(line.equals("polymerization")?2:line.equals("compression")?1:0)) return 0;
        if (slot==1 && first.equals("rotor") && ((appearance>>>12)!=0)!=line.equals("drilling")) return 0;
        return appearance>>>(3*slot)&7;
    }

    void send(CompoundTag tag) { if (appearance!=0) tag.putShort(APPEARANCE,appearance); }
    void receive(CompoundTag tag) { appearance=tag.getShort(APPEARANCE); }

    RunningParts(BlockEntity owner,String kind,int tier) {
        super(count(kind,tier));
        this.owner=owner;
        this.tier=tier;
        first=family(kind);
        station=kind.equals("generator");
        pump=kind.equals("pump");
        squeezer=kind.equals("squeezer");
        refresh();
    }

    private String family(String line,int slot) {
        if (slot==1 && !first.equals("compute_chip")) return line.equals("drilling")?"drill_bit":"impeller";
        if (first.equals("press_die") && line.equals("polymerization")) return "agitator";
        if (first.equals("press_die") && line.equals("compression")) return "rotor";
        if (!station) return first;
        return switch (line) {
            case "wind" -> "wind_wheel";
            case "hydro" -> "water_wheel";
            case "turbine","combined_cycle" -> "steam_rotor";
            default -> first;
        };
    }

    Component required(String line,int slot) { return Component.translatable("part.miststar."+family(line,slot)); }

    boolean accepts(String line,int slot,ItemStack stack) {
        var part=spec(stack);
        return part!=null && slot>=0 && slot<getContainerSize() && part.family.equals(family(line,slot))
                && (!part.family.equals("compute_chip") || part.tier<=tier);
    }

    @Override public boolean canPlaceItem(int slot,ItemStack stack) {
        if (station && slot==0 && getContainerSize()>0) {
            var part=spec(stack);
            return part!=null && switch (part.family) {
                case "rotor","wind_wheel","water_wheel","steam_rotor" -> true;
                default -> false;
            };
        }
        // 拆下专件后仍要能读出原零件，作业和菜单再按当前机组核对
        if (tier>=3 && tier<=5) {
            if (squeezer && (accepts("polymerization",slot,stack) || accepts("compression",slot,stack))) return true;
            if (pump && slot==1 && accepts("drilling",slot,stack)) return true;
        }
        return accepts("",slot,stack);
    }

    @Override public int getMaxStackSize() { return 1; }

    // 只在换件和读档时计算档位，双槽泵以两个部件的平均性能为准
    private void refresh() {
        appearance=encode();
        int slots=getContainerSize();
        speed=100;
        saving=0;
        installed=second="";
        if (slots==0 || first.equals("compute_chip")) return;
        int steps=0;
        for (int i=0;i<slots;i++) {
            var part=spec(getItem(i));
            if (part==null || !canPlaceItem(i,getItem(i))) {
                speed=0;
                return;
            }
            if (i==0) installed=part.family;
            else second=part.family;
            steps+=Math.max(0,Math.min(tier,part.tier)-minimum(part.family));
        }
        speed+=steps*20/slots;
        saving=steps*5/slots;
    }

    int percent(String line) {
        if (getContainerSize()==0 || first.equals("compute_chip")) return speed;
        if (!installed.equals(family(line,0))) return 0;
        return getContainerSize()>1 && !second.equals(family(line,1))?0:speed;
    }
    int saving() { return saving; }

    @Override public void setChanged() {
        short before=appearance;
        refresh();
        super.setChanged();
        if (owner!=null) owner.setChanged();
        if (appearance!=before && owner instanceof MachineLight machine) machine.updateLight(true);
    }

    void save(CompoundTag tag,HolderLookup.Provider lookup) {
        if (!isEmpty()) tag.put(KEY,ContainerHelper.saveAllItems(new CompoundTag(),getItems(),lookup));
    }

    void load(CompoundTag tag,HolderLookup.Provider lookup) {
        getItems().clear();
        if (tag.contains(KEY)) ContainerHelper.loadAllItems(tag.getCompound(KEY),getItems(),lookup);
        refresh();
    }

    void drop() {
        if (!isEmpty() && !MachineWrench.packing(owner)) Containers.dropContents(owner.getLevel(),owner.getBlockPos(),this);
    }
}
