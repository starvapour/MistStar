package cn.miststar;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class MetalTable extends CraftingTableBlock implements EntityBlock {
    static final String ID="metal_crafting_table";
    static final DirectionProperty FACING=HorizontalDirectionalBlock.FACING;
    private static final MapCodec<MetalTable> TABLE_CODEC=simpleCodec(MetalTable::new);
    static final DeferredHolder<Block,MetalTable> BLOCK=Miststar.BLOCKS.register(ID,()->
            new MetalTable(Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(3.5f).noOcclusion()));
    static final DeferredHolder<Item,BlockItem> ITEM=Miststar.ITEMS.register(ID,()->new BlockItem(BLOCK.get(),new Item.Properties()));
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Grid>> TYPE=TYPES.register(ID,()->
            BlockEntityType.Builder.of(Grid::new,BLOCK.get()).build(null));

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(MetalTableChoices::register);
    }

    private MetalTable(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
    }

    @Override public MapCodec<MetalTable> codec() { return TABLE_CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state,Rotation rotation) {
        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state,Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override public Grid newBlockEntity(BlockPos pos,BlockState state) { return new Grid(pos,state); }
    @Override protected MenuProvider getMenuProvider(BlockState state,Level level,BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Grid grid?grid:null;
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if (!level.isClientSide && !next.is(this) && !level.restoringBlockSnapshots
                && level.getBlockEntity(pos) instanceof Grid grid && !MachineWrench.packing(grid)) {
            Containers.dropContents(level,pos,grid.input);
            grid.input.clearContent();
        }
        super.onRemove(state,level,pos,next,moving);
    }

    // 方块实体只保有九个原料格，不把菜单的预览格存入区块或暴露给漏斗
    static final class Grid extends BlockEntity implements MenuProvider {
        final Inputs input=new Inputs();

        Grid(BlockPos pos,BlockState state) {
            super(TYPE.get(),pos,state);
            input.addListener(c->setChanged());
        }

        @Override public Component getDisplayName() { return BLOCK.get().getName(); }

        @Override public MetalTableMenu createMenu(int id,Inventory inv,Player player) {
            return player instanceof ServerPlayer server && !isRemoved()?new MetalTableMenu(id,inv,server,this):null;
        }

        @Override protected void applyImplicitComponents(DataComponentInput components) {
            super.applyImplicitComponents(components);
            components.get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE);
        }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            ContainerHelper.saveAllItems(tag,input.getItems(),lookup);
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            input.getItems().clear();
            ContainerHelper.loadAllItems(tag,input.getItems(),lookup);
        }
    }

    // 合成扣料、容器返还和配方书摆放都可能修改多格，完成整步后再通知所有观察者
    static final class Inputs extends SimpleContainer implements CraftingContainer {
        private int editing;
        Inputs() { super(9); }

        void begin() { editing++; }
        boolean editing() { return editing>0; }
        void finish() { if (--editing==0) setChanged(); }
        @Override public void setChanged() { if (editing==0) super.setChanged(); }
        @Override public int getWidth() { return 3; }
        @Override public int getHeight() { return 3; }
        @Override public void fillStackedContents(StackedContents contents) {
            for (var stack:getItems()) contents.accountSimpleStack(stack);
        }
    }
}
