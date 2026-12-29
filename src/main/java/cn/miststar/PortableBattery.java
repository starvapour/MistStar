package cn.miststar;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

final class PortableBattery extends Item {
    private static final List<String> IDS=List.of("wood_battery","stone_battery","iron_battery","cnc_battery",
            "super_battery","vein_battery","ice_battery");
    private static final int[] CAPACITY={0,0,32000,128000,512000,2048000,0};

    static List<String> ids() { return IDS; }

    static void register() {
        for (int i=0;i<IDS.size();i++) {
            int capacity=CAPACITY[i];
            Wildlife.item(IDS.get(i),()->new PortableBattery(capacity));
        }
    }

    // 仅有电芯的款式声明储能组件，木、石与冰制品不会注册物品能源能力
    private PortableBattery(int capacity) {
        super(capacity>0?new Properties().stacksTo(1).component(DataComponents.CUSTOM_DATA,EquipmentEnergy.cell(capacity))
                :new Properties().stacksTo(1));
    }

    @Override public boolean isBarVisible(ItemStack stack) { return EquipmentEnergy.get(stack)>0; }
    @Override public int getBarColor(ItemStack stack) { return 0x48d8cf; }
    @Override public int getBarWidth(ItemStack stack) {
        int stored=EquipmentEnergy.get(stack);
        return stored==0?0:Math.clamp(Math.round(13f*stored/EquipmentEnergy.max(stack)),1,13);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        int capacity=EquipmentEnergy.max(stack);
        if (capacity>0) lines.add(Component.translatable("menu.miststar.grid.stored",EquipmentEnergy.get(stack),capacity)
                .withColor(0x94d9dc));
    }
}
