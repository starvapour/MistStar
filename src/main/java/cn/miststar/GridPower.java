package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class GridPower {
    private static final List<String> TIERS=List.of("wood","stone","iron","cnc","super","vein","ice");
    private static final List<String> TYPES=List.of("generator","cell");
    private static final List<DeferredHolder<Block,Unit>> UNITS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GridPowerEntity>> TYPE=ENTITIES.register("grid_power",()->
            BlockEntityType.Builder.of(GridPowerEntity::new,UNITS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    static List<String> ids() {
        return TYPES.stream().flatMap(kind->TIERS.stream().map(tier->tier+"_"+kind)).toList();
    }

    static void register(IEventBus bus) {
        for (String id:ids()) {
            int tier=TIERS.indexOf(id.substring(0,id.indexOf('_')));
            if (tier<2 || tier==6) {
                var display=Miststar.BLOCKS.register(id,()->new Machines.Housing(tier));
                Wildlife.item(id,()->new BlockItem(display.get(),new Item.Properties()));
                continue;
            }
            boolean generator=id.endsWith("_generator");
            var block=Miststar.BLOCKS.register(id,()->new Unit(tier,generator));
            UNITS.add(block);
            Wildlife.item(id,()->generator?new BlockItem(block.get(),new Item.Properties()):new Cell(block.get()));
        }
        ENTITIES.register(bus);
        GridPowerMenu.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->{
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,TYPE.get(),GridPowerEntity::power);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TYPE.get(),GridPowerEntity::fuelPort);
        });
    }

    static int rate(int tier) { return 1000<<(2*(tier-2)); }
    static int production(int tier) { return 32<<(2*(tier-2)); }
    static int capacity(int tier,boolean generator) { return rate(tier)*(generator?32:256); }

    // 单独核算固体燃料，容器、压缩块和可重复使用的炉用物品不参与
    static int baseFuel(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)) return 25600;
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("miststar")) return 0;
        if (id.getPath().equals("lignite_coal")) return 12800;
        if (stack.is(ItemTags.LOGS)) return 4800;
        if (stack.is(ItemTags.PLANKS)) return 600;
        return 0;
    }

    static int yieldFE(int base,int tier) {
        return switch (tier) {
            case 2 -> base;
            case 3 -> base*5/4;
            case 4 -> base*3/2;
            case 5 -> base*2;
            default -> 0;
        };
    }

    // 与其他带电装备共用物品能力及数据组件，每只电池独立结算
    private static final class Cell extends BlockItem {
        Cell(Unit unit) {
            super(unit,new Properties().stacksTo(1).component(DataComponents.CUSTOM_DATA,EquipmentEnergy.cell(capacity(unit.tier,false))));
        }
        @Override public boolean isBarVisible(ItemStack stack) { return EquipmentEnergy.get(stack)>0; }
        @Override public int getBarColor(ItemStack stack) { return 0x48d8cf; }
        @Override public int getBarWidth(ItemStack stack) {
            return Math.max(1,Math.round(13f*EquipmentEnergy.get(stack)/EquipmentEnergy.max(stack)));
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(Component.translatable("menu.miststar.grid.stored",EquipmentEnergy.get(stack),EquipmentEnergy.max(stack))
                    .withColor(0x94d9dc));
        }
    }

    static final class Unit extends Machines.Housing implements EntityBlock {
        final boolean generator;
        Unit(int tier,boolean generator) {
            super(tier);
            this.generator=generator;
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new GridPowerEntity(pos,state); }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (level.isClientSide || type!=TYPE.get()) return null;
            return (world,pos,block,entity)->((GridPowerEntity)entity).tick();
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof GridPowerEntity e)
                sp.openMenu(e,buf->buf.writeBlockPos(pos).writeBoolean(generator).writeByte(tier));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
            if (!generator && !level.isClientSide && level.getBlockEntity(pos) instanceof GridPowerEntity e) {
                e.energy=EquipmentEnergy.get(stack);
                e.setChanged();
            }
        }

        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            var drops=super.getDrops(state,params);
            // 电量只写入实际掉落的一件机身，拆机时充电槽中的物品单独掉落
            if (!generator && params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof GridPowerEntity e)
                for (var stack:drops) if (stack.is(asItem())) {
                    EquipmentEnergy.set(stack,e.energy);
                    break;
                }
            return drops;
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!next.is(this) && !level.isClientSide && !level.restoringBlockSnapshots
                    && level.getBlockEntity(pos) instanceof GridPowerEntity e && !MachineWrench.packing(e)) {
                Containers.dropContents(level,pos,e.inventory);
                e.inventory.clearContent();
            }
            super.onRemove(state,level,pos,next,moving);
        }
    }
}
