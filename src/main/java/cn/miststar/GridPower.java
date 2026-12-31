package cn.miststar;

import cn.miststar.GridPowerEntity.Access;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
    private static final List<DeferredHolder<Block,Unit>> UNITS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GridPowerEntity>> TYPE=ENTITIES.register("grid_power",()->
            BlockEntityType.Builder.of(GridPowerEntity::new,UNITS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    static List<String> ids() {
        return MachineGuide.POWER.stream().flatMap(kind->TIERS.stream().skip(kind.equals(MachineGuide.ISOTOPE)?3:0)
                .map(tier->tier+"_"+kind)).toList();
    }

    static void register(IEventBus bus) {
        for (String id:ids()) {
            int tier=TIERS.indexOf(id.substring(0,id.indexOf('_')));
            String kind=id.substring(id.indexOf('_')+1);
            if (tier<2 || tier==6) {
                var display=tier<2 && kind.equals(MachineGuide.HAND)?IdleCrank.register(id,tier)
                        :Miststar.BLOCKS.register(id,()->new Machines.Housing(tier));
                Wildlife.item(id,()->new BlockItem(display.get(),new Item.Properties()));
                continue;
            }
            boolean generator=!kind.equals("cell");
            var block=Miststar.BLOCKS.register(id,()->new Unit(tier,kind));
            UNITS.add(block);
            Wildlife.item(id,()->generator?new BlockItem(block.get(),new Item.Properties()):new Cell(block.get()));
        }
        ENTITIES.register(bus);
        IdleCrank.register(bus);
        GridPowerMenu.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->{
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,TYPE.get(),GridPowerEntity::power);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TYPE.get(),GridPowerEntity::fuelPort);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,TYPE.get(),GridPowerEntity::fluidPort);
        });
    }

    static int rate(int tier) { return PowerTuning.TRANSFER.get(tier); }
    static int production(int tier) { return production("generator",tier); }
    static int production(String kind,int tier) { return PowerTuning.production(kind,tier); }
    static int capacity(int tier,boolean generator) {
        return (generator?PowerTuning.BUFFER:PowerTuning.STORAGE).get(tier);
    }

    // 单独核算固体燃料，容器、压缩块和可重复使用的炉用物品不参与
    static String thermalGroup(ItemStack stack) {
        if (stack.isEmpty()) return "";
        if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)) return "coal";
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("miststar")) return "";
        if (id.getPath().equals("lignite_coal")) return "lignite";
        if (stack.is(ItemTags.LOGS)) return "log";
        if (stack.is(ItemTags.PLANKS)) return "planks";
        return "";
    }

    static int baseFuel(ItemStack stack) { return PowerTuning.fuel(thermalGroup(stack)); }

    static int yieldFE(int base,int tier) {
        return PowerTuning.scale(base,PowerTuning.EFFICIENCY.get(tier));
    }

    // 与其他带电装备共用物品能力及数据组件，每只电池独立结算
    private static final class Cell extends BlockItem {
        Cell(Unit unit) {
            super(unit,new Properties().stacksTo(1).component(DataComponents.CUSTOM_DATA,EquipmentEnergy.cell(capacity(unit.tier,false))));
        }
        @Override public boolean isBarVisible(ItemStack stack) { return EquipmentEnergy.get(stack)>0; }
        @Override public int getBarColor(ItemStack stack) { return 0x48d8cf; }
        @Override public int getBarWidth(ItemStack stack) {
            return Math.clamp(Math.round(13f*EquipmentEnergy.get(stack)/EquipmentEnergy.max(stack)),1,13);
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(Component.translatable("menu.miststar.grid.stored",EquipmentEnergy.get(stack),EquipmentEnergy.max(stack))
                    .withColor(0x94d9dc));
        }
    }

    static ItemInteractionResult interact(GridPowerEntity e,ItemStack stack,Player player,InteractionHand hand,Access face) {
        if (!player.isSecondaryUseActive() && stack.getItem() instanceof PhaseTankItem) {
            var sample=PhaseTank.contents(stack);
            var fuel=GridHydrogen.fuel(sample);
            var line=Factories.inspect(e);
            if (fuel!=null && GridHydrogen.accepts(e,line) && face.configured(e)==1)
                return new GridHydrogen(e,face,fuel.gas(),line.id().equals(GridHydrogen.STATION)).interact(player,hand);
            if (e.nuclear!=null && !PhaseTankItem.isGasTank(stack) && (sample.isEmpty()?e.nuclear.coolant()>0:
                    line.id().equals("fusion") && NuclearFuel.cryogen(sample)))
                return e.nuclear.coolantInteraction(player,hand,face);
        }
        if (e.steam!=null && !player.isSecondaryUseActive() && stack.getItem() instanceof PhaseTankItem) {
            var result=e.steam.interact(player,hand,face);
            if (result!=ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) return result;
        }
        if (e.nuclear!=null && !player.isSecondaryUseActive() && PhaseTankItem.isGasTank(stack) && e.reactorAccess())
            return e.nuclear.interact(player,hand,face);
        if (e.steam!=null && (stack.is(Items.WATER_BUCKET) || stack.is(Items.BUCKET)
                && (e.tank!=null || e.water()>=1000 || e.geothermal==null)))
            return e.steam.feed.interact(player,hand,face);
        if (e.geothermal!=null && !player.isSecondaryUseActive() && GeothermalTank.container(stack))
            return e.geothermal.interact(player,hand,face);
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    static boolean canUseContainer(GridPowerEntity machine,Player player,ItemStack stack,Access face) {
        var pos=machine.getBlockPos();
        if (!machine.canHandleFluid() || player.level()!=machine.getLevel() || !player.isAlive() || player.isSpectator()
                || !player.mayBuild() || !player.level().mayInteract(player,pos) || !player.mayUseItemAt(pos,face.side(),stack)
                || player.getCooldowns().isOnCooldown(stack.getItem())) return false;
        return face.port()==null?player.canInteractWithBlock(pos,0):face.port().core()==machine && face.live();
    }

    static final class Unit extends Machines.Housing implements EntityBlock {
        final boolean generator;
        final String kind;
        Unit(int tier,String kind) {
            super(tier);
            this.kind=kind;
            generator=!kind.equals("cell");
        }

        @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
            RunningParts.hint(lines,kind,tier);
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new GridPowerEntity(pos,state); }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (level.isClientSide || type!=TYPE.get()) return null;
            return (world,pos,block,entity)->((GridPowerEntity)entity).tick();
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                          Player player,InteractionHand hand,BlockHitResult hit) {
            if (level.getBlockEntity(pos) instanceof GridPowerEntity e) {
                var result=GridPower.interact(e,stack,player,hand,Access.at(hit.getDirection()));
                if (result!=ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) return result;
            }
            return super.useItemOn(stack,state,level,pos,player,hand,hit);
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof GridPowerEntity e) {
                if (e.crank!=null && hit.getDirection()==Direction.UP && !sp.isShiftKeyDown()) e.crank.start(e,sp);
                else {
                    if (e.crank!=null) e.crank.release(sp);
                    if (sp.openMenu(e,buf->buf.writeBlockPos(pos).writeUtf(kind).writeByte(tier)).isPresent()
                            && sp.containerMenu instanceof GridPowerMenu menu) menu.awardTower();
                }
            }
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
                    EquipmentEnergy.restore(stack,e.energy);
                    break;
                }
            return drops;
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!next.is(this) && !level.isClientSide && !level.restoringBlockSnapshots
                    && level.getBlockEntity(pos) instanceof GridPowerEntity e && !MachineWrench.packing(e)) {
                Containers.dropContents(level,pos,e.inventory);
                e.inventory.clearContent();
                e.parts.drop();
            }
            super.onRemove(state,level,pos,next,moving);
        }
    }
}
