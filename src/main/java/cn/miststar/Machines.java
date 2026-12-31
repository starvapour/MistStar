package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Machines {
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty DAMAGE=IntegerProperty.create("damage",0,2);
    private static final List<DeferredHolder<Block,Processor>> PROCESSORS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<MachineEntity>> TYPE=TYPES.register("processor",()->
            BlockEntityType.Builder.of(MachineEntity::new,PROCESSORS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    static int minimum(String kind) {
        return switch (kind) {
            case "mill","kiln","alloy","sifter","press","sawmill","squeezer" -> 0;
            case "molder" -> 1;
            default -> 2;
        };
    }

    static boolean operational(String kind,int tier) {
        return tier>=minimum(kind) && tier<6;
    }

    static final List<String> MINERAL_GOODS=List.of("quartz_dust","diamond_dust","emerald_dust",
            "lapis_dust","amethyst_dust","ender_pearl_dust","iridescent_gem_dust","iridescent_gem");

    static void register(IEventBus bus) {
        for (String id:List.of("stone_ingot","ice_ingot","glass_ingot","sand_ingot","red_sand_ingot","soul_ingot",
                "snow_ingot","silicon"))
            Wildlife.item(id,()->new Item(new Item.Properties()));
        for (String id:MINERAL_GOODS) Wildlife.item(id,()->new Item(new Item.Properties()));
        for (String kind:MachineGuide.TYPES) {
            for (int i=0;i<MachineGuide.TIERS.size();i++) {
                int tier=i;
                String id=MachineGuide.TIERS.get(i)+"_"+kind;
                if (!operational(kind,tier)) {
                    display(id,tier);
                    continue;
                }
                var block=Miststar.BLOCKS.register(id,()->new Processor(id,kind,tier));
                PROCESSORS.add(block);
                Wildlife.item(id,()->new MachineItem(block.get(),tier));
            }
            display("ice_"+kind,6);
        }
        for (String id:List.of("ice_metal_crafting_table","liquid_tank_ice","gas_tank_ice")) display(id,6);
        TYPES.register(bus);
        DecorativeBricks.register();
        PortableBattery.register();
        MachineWrench.register();
        WrenchMenu.register(bus);
        MachineUpgradeRecipe.register(bus);
        MetalTable.register(bus);
        MachineRecipe.register(bus);
        IndustrialRecipe.register(bus);
        MachineMenu.register(bus);
        MachinePorts.register(bus);
    }

    static Item item(String id) { return BuiltInRegistries.ITEM.get(Cocoon.id(id)); }

    private static void display(String id,int tier) {
        var block=tier<2?IdleCrank.register(id,tier):Miststar.BLOCKS.register(id,()->new Housing(tier));
        Wildlife.item(id,()->new BlockItem(block.get(),new Item.Properties()));
    }

    static int wear(ItemStack stack) {
        return Math.clamp(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt("miststar_wear"),0,7);
    }

    private static final class MachineItem extends BlockItem {
        private final int tier;

        MachineItem(Block block,int tier) {
            super(block,new Item.Properties());
            this.tier=tier;
        }

        @Override public Component getName(ItemStack stack) {
            return wornName(super.getName(stack),wear(stack));
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            if (tier<2) lines.add(Component.translatable("machine.miststar.crank_hint"));
            if (getBlock() instanceof Processor block) RunningParts.hint(lines,block.kind,tier);
            if (tier==0) lines.add(Component.translatable("machine.miststar.uses_left",8-wear(stack)));
        }
    }

    static Component wornName(Component name,int wear) {
        return wear<3?name:Component.translatable(wear<6?"machine.miststar.chipped":"machine.miststar.damaged",name);
    }

    // 纯陈列款不创建库存、菜单或能力
    static class Housing extends Block {
        final int tier;

        Housing(int tier) {
            super(Properties.of().strength(tier==6?.6f:tier<2?2f:3.5f).noOcclusion()
                    .lightLevel(state->MachineLight.idle(tier))
                    .sound(tier==6?SoundType.GLASS:tier==0?SoundType.WOOD:tier==1?SoundType.STONE:SoundType.METAL));
            this.tier=tier;
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
        }

        @Override public boolean canConnectRedstone(BlockState state,BlockGetter world,BlockPos pos,Direction direction) {
            return tier>=3 && tier<6 && direction!=null && state.hasBlockEntity()
                    && MachineRedstone.connects(world.getBlockEntity(pos),direction.getOpposite());
        }

        @Override public boolean hasDynamicLightEmission(BlockState state) {
            return this instanceof Processor || this instanceof GridPower.Unit;
        }

        @Override public int getLightEmission(BlockState state,BlockGetter world,BlockPos pos) {
            return hasDynamicLightEmission(state)?MachineLight.read(state,world,pos):state.getLightEmission();
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(FACING,ctx.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState state,Rotation rotation) {
            return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
        }
        @Override protected BlockState mirror(BlockState state,Mirror mirror) {
            return rotate(state,mirror.getRotation(state.getValue(FACING)));
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof Factories.Module)
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            if (level.getBlockEntity(pos) instanceof MachineEntity machine)
                return machine.fluids.interact(stack,player,hand,hit.getDirection());
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable(
                    tier==6?"machine.miststar.ice_joke":"machine.miststar.unpowered_joke"),true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class Processor extends Housing implements EntityBlock {
        final String id,kind;
        Processor(String id,String kind,int tier) {
            super(tier);
            this.id=id;
            this.kind=kind;
            registerDefaultState(defaultBlockState().setValue(DAMAGE,0));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(DAMAGE);
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new MachineEntity(pos,state); }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (level.isClientSide || type!=TYPE.get()) return null;
            return (world,pos,block,entity)->((MachineEntity)entity).tick();
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof MachineEntity e) {
                if (tier<2 && hit.getDirection()==Direction.UP) e.crank(sp);
                else sp.openMenu(e,buf->buf.writeBlockPos(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
            if (tier==0 && level.getBlockEntity(pos) instanceof MachineEntity e) e.restoreWear(wear(stack));
        }

        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            var drops=super.getDrops(state,params);
            if (tier==0 && params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MachineEntity e && e.wear>0)
                for (var stack:drops) if (stack.is(asItem()))
                    CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt("miststar_wear",e.wear));
            return drops;
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!next.is(this) && !level.isClientSide && !level.restoringBlockSnapshots
                    && level.getBlockEntity(pos) instanceof MachineEntity e && !MachineWrench.packing(e)) {
                e.fluids.releaseOil();
                e.industry.dropPending();
                e.parts.drop();
                Containers.dropContents(level,pos,e);
                e.award(null);
            }
            super.onRemove(state,level,pos,next,moving);
        }
    }
}
