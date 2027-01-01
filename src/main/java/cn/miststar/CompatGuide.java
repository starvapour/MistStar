package cn.miststar;

import cn.miststar.AtlasTree.Node;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

// 仅在检测到对应联动模组时动态生成兼容分页和下属词条，避免未安装联动模组时出现空页或缺失物品图标
final class CompatGuide {
    static final String ROOT="compat";
    static final List<String> GAS_CELL_RECIPES=List.of(
            "compat/ae2/gas_storage_cell_1k",
            "compat/ae2/gas_storage_cell_4k",
            "compat/ae2/gas_storage_cell_16k",
            "compat/ae2/gas_storage_cell_64k",
            "compat/ae2/gas_storage_cell_256k");

    private CompatGuide() {}

    static boolean ae2() { return ModList.get().isLoaded("ae2"); }
    static boolean mekanism() { return ModList.get().isLoaded("mekanism"); }
    static boolean curios() { return ModList.get().isLoaded("curios"); }
    static boolean foodTooltip() { return ModList.get().isLoaded("appleskin") || ModList.get().isLoaded("applecore"); }
    static boolean enabled() { return ae2() || mekanism() || curios() || foodTooltip(); }

    static boolean owns(String key) {
        return key.equals(ROOT) || key.startsWith("compat_")
                || key.equals("gas_storage_cell")
                || key.equals("gas_import_bus")
                || key.equals("gas_export_bus")
                || key.equals("gas_storage_bus");
    }

    static Node page() {
        var branches=new ArrayList<Node>();
        if (ae2()) {
            var cellIcon=Wildlife.get("gas_storage_cell_16k");
            branches.add(new Node("compat_ae2",cellIcon,null,
                    new Node("compat_ae2_meteorites",Items.COMPASS,null),
                    new Node("gas_storage_cell",cellIcon,"compat/ae2/gas_storage_cell_1k"),
                    new Node("gas_import_bus",Wildlife.get("gas_import_bus"),"compat/ae2/gas_import_bus"),
                    new Node("gas_export_bus",Wildlife.get("gas_export_bus"),"compat/ae2/gas_export_bus"),
                    new Node("gas_storage_bus",Wildlife.get("gas_storage_bus"),"compat/ae2/gas_storage_bus")));
        }
        if (mekanism()) branches.add(new Node("compat_mekanism",MachineGuide.item("super_gas_pipe"),null));
        if (curios()) branches.add(new Node("compat_curios",Wildlife.get(RiftRing.ID),null));
        if (foodTooltip()) branches.add(new Node("compat_appleskin",Wildlife.get("golden_confection"),null));
        if (branches.isEmpty()) return null;
        return new Node(ROOT,branches.getFirst().icon,null,branches.toArray(Node[]::new));
    }
}
