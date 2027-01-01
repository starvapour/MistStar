package cn.miststar;

import appeng.api.client.StorageCellModels;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartItem;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.items.parts.PartItem;
import appeng.items.storage.BasicStorageCell;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;

// 与气罐共用流体身份和全部组件，终端、普通流体元件与气体元件之间无需另建转换库存
final class AeGas {
    private static final List<Integer> SIZES=List.of(1,4,16,64,256);
    static final String IN="gas_import_bus",OUT="gas_export_bus",STORAGE="gas_storage_bus";

    private AeGas() {}

    static String cell(int size) { return "gas_storage_cell_"+size+"k"; }

    static List<String> ids() {
        var ids=new ArrayList<String>();
        for (int size:SIZES) ids.add(cell(size));
        ids.addAll(List.of(IN,OUT,STORAGE));
        return List.copyOf(ids);
    }

    static boolean accepts(AEKey key) {
        return key instanceof AEFluidKey gas && PhaseTank.accepts(true,gas.getFluid().getFluidType());
    }

    static void register(IEventBus bus) {
        for (int size:SIZES) Wildlife.item(cell(size),()->new Cell(size));
        Wildlife.item(IN,()->new Bus<>(IN,AeGasBus.Intake.class,AeGasBus.Intake::new));
        Wildlife.item(OUT,()->new Bus<>(OUT,AeGasBus.Outlet.class,AeGasBus.Outlet::new));
        Wildlife.item(STORAGE,()->new Bus<>(STORAGE,AeGasBus.Storage.class,AeGasBus.Storage::new));
        AeGasBus.registerModels();
        bus.addListener((FMLCommonSetupEvent event)->event.enqueueWork(AeGas::upgrades));
    }

    private static void upgrades() {
        for (int size:SIZES) {
            var item=Wildlife.get(cell(size));
            Upgrades.add(AEItems.INVERTER_CARD,item,1,"hint.miststar.gas_cells");
            Upgrades.add(AEItems.EQUAL_DISTRIBUTION_CARD,item,1,"hint.miststar.gas_cells");
            Upgrades.add(AEItems.VOID_CARD,item,1,"hint.miststar.gas_cells");
        }
        for (String id:List.of(IN,OUT,STORAGE)) {
            var item=Wildlife.get(id);
            Upgrades.add(AEItems.CAPACITY_CARD,item,5,"hint.miststar.gas_buses");
            if (!id.equals(STORAGE)) {
                Upgrades.add(AEItems.REDSTONE_CARD,item,1);
                Upgrades.add(AEItems.SPEED_CARD,item,4);
            }
            if (!id.equals(OUT)) Upgrades.add(AEItems.INVERTER_CARD,item,1);
        }
        Upgrades.add(AEItems.CRAFTING_CARD,Wildlife.get(OUT),1);
        Upgrades.add(AEItems.VOID_CARD,Wildlife.get(STORAGE),1);
    }

    private static final class Cell extends BasicStorageCell {
        Cell(int size) {
            super(new Properties().stacksTo(1),0.5*(SIZES.indexOf(size)+1),size,size*8,18,AEKeyType.fluids());
            if (FMLEnvironment.dist.isClient()) StorageCellModels.registerModel(this,
                    ResourceLocation.fromNamespaceAndPath("miststar","block/drive/"+cell(size)));
        }

        @Override public boolean isBlackListed(ItemStack cell,AEKey key) { return !accepts(key); }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(Component.translatable("hint.miststar.gas_cell").withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class Bus<T extends IPart> extends PartItem<T> {
        private final String id;

        Bus(String id,Class<T> type,Function<IPartItem<T>,T> factory) {
            super(new Properties(),type,factory);
            this.id=id;
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(Component.translatable("hint.miststar."+id).withStyle(ChatFormatting.GRAY));
        }
    }
}
