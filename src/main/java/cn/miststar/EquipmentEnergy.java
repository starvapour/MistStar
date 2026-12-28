package cn.miststar;

import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public final class EquipmentEnergy {
    private static final String FE="miststar_fe", CAPACITY="miststar_fe_capacity";
    static final CustomData CANOPY_CELL=cell(24000);
    private static final Map<String,Integer> SOURCES=Map.of(
            "thunderwood_tree_branch",1200,
            "thunderwood_hollow_relic_chip",600,
            "prismatic_deadthorn_leaf",800,
            "volt_runner_leather",2000,
            "bipolar_eel_meat",2500,
            "charged_mist",3000,
            "bell_crown_drifter_observation",4000,
            "thunder_shock_condensate",6000,
            "magnet_melt_folk_pulse",8000);

    private EquipmentEnergy() {}

    static void register(IEventBus bus) {
        bus.addListener(EquipmentEnergy::capabilities);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event)->{
            int amount=source(event.getItemStack());
            if (amount>0) event.getToolTip().add(Component.translatable("tooltip.miststar.fe_charge_source",amount)
                    .withColor(0x94d9dc));
        });
    }

    static int source(ItemStack stack) {
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("miststar")?SOURCES.getOrDefault(id.getPath(),0):0;
    }

    static CustomData cell(int capacity) {
        var tag=new CompoundTag();
        tag.putInt(CAPACITY,capacity);
        tag.putInt(FE,0);
        return CustomData.of(tag);
    }

    // 物品原型声明储能上限，当前读数随物品栈独立保存
    private static int capacity(Item item) {
        if (item instanceof BlockItem block && block.getBlock() instanceof GridPower.Unit unit && !unit.generator)
            return GridPower.capacity(unit.tier,false);
        var prototype=item.components().get(DataComponents.CUSTOM_DATA);
        return prototype==null?0:prototype.copyTag().getInt(CAPACITY);
    }

    public static int max(ItemStack stack) { return capacity(stack.getItem()); }

    public static boolean storesEnergy(ItemStack stack) { return max(stack)>0; }

    public static int get(ItemStack stack) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        int limit=max(stack);
        if (stack.getItem() instanceof BlockItem block && block.getBlock() instanceof GridPower.Unit unit && !unit.generator)
            limit=Math.max(limit,tag.getInt(CAPACITY));
        return Math.clamp(tag.getInt(FE),0,limit);
    }

    public static void set(ItemStack stack,int value) {
        restore(stack,Math.clamp(value,0,Math.max(max(stack),get(stack))));
    }

    // 拆装和升级只转移原电量，容量调低后超额部分仍可放出
    static void restore(ItemStack stack,int value) {
        int capacity=max(stack);
        if (capacity<=0) return;
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
            tag.putInt(CAPACITY,Math.max(capacity,value));
            tag.putInt(FE,Math.max(0,value));
        });
    }

    public static int receive(ItemStack stack,int amount,boolean simulate) {
        int stored=get(stack);
        int accepted=Math.clamp(amount,0,Math.max(0,max(stack)-stored));
        if (!simulate && accepted>0) set(stack,stored+accepted);
        return accepted;
    }

    public static int extract(ItemStack stack,int amount,boolean simulate) {
        int stored=get(stack);
        int taken=Math.clamp(amount,0,stored);
        if (!simulate && taken>0) set(stack,stored-taken);
        return taken;
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        // 注册时按物品原型筛选，读写时使用查询对应的独立物品栈
        for (var item:BuiltInRegistries.ITEM) if (capacity(item)>0)
            event.registerItem(Capabilities.EnergyStorage.ITEM,(stack,context)->new Storage(stack),item);
    }

    // 充放电一律以 FE 结算，模拟请求不写组件
    private record Storage(ItemStack stack) implements IEnergyStorage {
        @Override public int receiveEnergy(int amount,boolean simulate) { return receive(stack,amount,simulate); }
        @Override public int extractEnergy(int amount,boolean simulate) { return extract(stack,amount,simulate); }
        @Override public int getEnergyStored() { return get(stack); }
        @Override public int getMaxEnergyStored() { return Math.max(max(stack),get(stack)); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return true; }
    }

    static final class Charge extends CustomRecipe {
        Charge(CraftingBookCategory category) { super(category); }

        @Override public boolean canCraftInDimensions(int width,int height) { return width*height>=2; }

        // 每个材料格消耗一份，复制装备后仅改写电量
        private static ItemStack charge(CraftingInput grid,boolean preview) {
            if (grid.ingredientCount()<2 || grid.ingredientCount()>9) return ItemStack.EMPTY;
            ItemStack equipment=ItemStack.EMPTY;
            int total=0;
            for (int i=0;i<grid.size();i++) {
                var stack=grid.getItem(i);
                if (stack.isEmpty()) continue;
                if (storesEnergy(stack)) {
                    if (!equipment.isEmpty() || get(stack)>=max(stack)) return ItemStack.EMPTY;
                    equipment=stack;
                } else {
                    int amount=source(stack);
                    if (amount==0) return ItemStack.EMPTY;
                    total+=amount;
                }
            }
            if (preview || equipment.isEmpty()) return equipment;
            var result=equipment.copyWithCount(1);
            receive(result,total,false);
            return result;
        }

        @Override public boolean matches(CraftingInput grid,Level level) { return !charge(grid,true).isEmpty(); }

        @Override public ItemStack assemble(CraftingInput grid,HolderLookup.Provider registries) {
            return charge(grid,false);
        }

        @Override public RecipeSerializer<?> getSerializer() { return FieldRecipes.EQUIPMENT_CHARGE.get(); }
    }
}
