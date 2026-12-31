package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Storage {
    enum Kind { POWER,LIQUID,GAS,ITEM }
    enum Part { POWER,LIQUID,GAS,ITEM,SHELL,PORT }
    static final BooleanProperty FORMED=BooleanProperty.create("formed");
    static final DirectionProperty FACING=Machines.FACING;
    static final DirectionProperty NORMAL=DirectionProperty.create("normal");
    static final IntegerProperty MODE=IntegerProperty.create("mode",0,2);
    static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final List<Supplier<? extends Block>> CORES=new ArrayList<>(),PORTS=new ArrayList<>();
    private static final List<String> IDS=new ArrayList<>();

    static String id(Part part,int tier) {
        return (tier==6?"ice":MachineGuide.TIERS.get(tier))+"_storage_"+part.name().toLowerCase(Locale.ROOT);
    }

    static List<String> ids() { return List.copyOf(IDS); }

    static void register(IEventBus bus) {
        for (var part:Part.values()) for (int grade=0;grade<=6;grade++) {
            int tier=grade;
            String name=id(part,tier);
            IDS.add(name);
            var block=Miststar.BLOCKS.register(name,()->switch (part) {
                case SHELL -> new Unit(part,tier);
                case PORT -> new PortBlock(tier);
                default -> new CoreBlock(part,tier);
            });
            if (part==Part.PORT) PORTS.add(block);
            else if (part.ordinal()<4) CORES.add(block);
            Wildlife.item(name,()->new Piece(block.get()));
        }
        StorageCore.register();
        StoragePort.register(bus);
        TYPES.register(bus);
        StorageMenu.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->StorageMedia.register(event));
        if (FMLEnvironment.dist==Dist.CLIENT) {
            StorageMenu.registerClient(bus);
            StorageRenderer.register(bus);
        }
    }

    static net.minecraft.network.chat.MutableComponent text(String suffix,Object... args) {
        return Component.translatable("storage.miststar."+suffix,args);
    }

    static String units(Kind kind) {
        return switch (kind) {
            case POWER -> "FE";
            case GAS,LIQUID -> "mB";
            case ITEM -> "";
        };
    }

    private static final class Piece extends BlockItem {
        Piece(Block block) { super(block,new Properties()); }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            var block=(Unit)getBlock();
            int tier=block.tier;
            if (tier<2 || tier==6) {
                lines.add(text("display").withColor(0x96a7b8));
                return;
            }
            if (block.part==Part.PORT || block.part==Part.SHELL) {
                lines.add(text(block.part==Part.PORT?"outward":"frame").withColor(0x91cddf));
                return;
            }
            var kind=Kind.valueOf(block.part.name());
            int per=StorageConfig.unit(kind,tier);
            lines.add((kind==Kind.ITEM?text("shelves",per,StorageConfig.types(tier)):
                    text(kind==Kind.POWER?"per_cell":"per_space",per,units(kind))).withColor(0x91cddf));
            int rate=StorageConfig.rate(kind,tier);
            lines.add((kind==Kind.ITEM?text("items_rate",rate):text("rate",rate,units(kind))).withColor(0x91cddf));
            if (StorageCore.hasContents(stack)) lines.add(text("packed").withColor(0xe8b27a));
            if (kind==Kind.LIQUID && tier>=4) {
                var data=stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
                lines.add(ProcessFluids.insulation(tier,data!=null && data.contains("VacuumJacket")));
            }
        }

        @Override public boolean canFitInsideContainerItems(ItemStack stack) {
            return !StorageCore.hasContents(stack) && super.canFitInsideContainerItems(stack);
        }
    }

    static class Unit extends Block {
        final Part part;
        final int tier;

        Unit(Part part,int tier) {
            super(Properties.of().strength(tier==6?.6f:tier<2?2f:3.5f).noOcclusion()
                    .lightLevel(s->MachineLight.idle(tier)).pushReaction(PushReaction.BLOCK)
                    .sound(tier==6?SoundType.GLASS:tier==0?SoundType.WOOD:tier==1?SoundType.STONE:SoundType.METAL));
            this.part=part;
            this.tier=tier;
            registerDefaultState(defaultBlockState().setValue(FORMED,false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FORMED); }

        @Override protected void onPlace(BlockState state,Level world,BlockPos pos,BlockState old,boolean moving) {
            super.onPlace(state,world,pos,old,moving);
            if (!state.is(old.getBlock()) || state.hasProperty(FACING) && state.getValue(FACING)!=old.getValue(FACING))
                StorageStructure.changed(world,pos);
        }

        @Override protected void onRemove(BlockState state,Level world,BlockPos pos,BlockState next,boolean moving) {
            if (!world.isClientSide && !next.is(this)) {
                if (world.getBlockEntity(pos) instanceof StorageCore core) core.release();
                StorageStructure.changed(world,pos);
            }
            super.onRemove(state,world,pos,next,moving);
        }

        @Override protected void neighborChanged(BlockState state,Level world,BlockPos pos,Block block,BlockPos from,boolean moving) {
            if (state.getValue(FORMED)) StorageStructure.inside(world,pos,from);
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level world,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof Unit)
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            if (tier==4 && stack.is(Machines.item("vacuum_jacket"))) {
                if (world.isClientSide) return ItemInteractionResult.SUCCESS;
                if (player.mayBuild() && !player.isSpectator() && world.mayInteract(player,pos)
                        && player.mayUseItemAt(pos,hit.getDirection(),stack)) {
                    var core=StorageStructure.find(world,pos);
                    if (core!=null && core.kind==Kind.LIQUID && core.operational()) {
                        for (var cell:core.layout.units) if (cell.insulate()) {
                            stack.consume(1,player);
                            break;
                        }
                        player.displayClientMessage(Component.translatable("hint.miststar.jacket_array",core.stock.jackets,core.cells),true);
                    } else if (world.getBlockEntity(pos) instanceof StorageCore cell && cell.insulate()) {
                        stack.consume(1,player);
                        player.displayClientMessage(ProcessFluids.insulation(tier,true),true);
                    }
                }
                return ItemInteractionResult.CONSUME;
            }
            if (!stack.isEmpty() && state.getValue(FORMED) && part!=Part.PORT) {
                if (world.isClientSide && StorageMedia.container(stack)) return ItemInteractionResult.SUCCESS;
                var core=StorageStructure.find(world,pos);
                if (core!=null && (core.kind==Kind.LIQUID || core.kind==Kind.GAS) && !core.transfer.busy()) {
                    var result=StorageMedia.use(core,player,hand,pos);
                    if (result==InteractionResult.FAIL) return ItemInteractionResult.FAIL;
                    if (result.consumesAction()) return ItemInteractionResult.CONSUME;
                }
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
            if (player.isShiftKeyDown() || part==Part.SHELL && !state.getValue(FORMED)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer sp && !sp.isSpectator()) {
                if (tier<2 || tier==6) sp.displayClientMessage(text("display"),true);
                else if (world.getBlockEntity(pos) instanceof StoragePort port) StorageMenu.open(sp,port);
                else {
                    var core=StorageStructure.find(world,pos);
                    if (core!=null && !core.transfer.busy()) StorageMenu.open(sp,core,pos);
                    else if (world.getBlockEntity(pos) instanceof StorageCore unit) StorageMenu.open(sp,unit,pos);
                }
            }
            return InteractionResult.sidedSuccess(world.isClientSide);
        }
    }

    static final class CoreBlock extends Unit implements EntityBlock {
        CoreBlock(Part part,int tier) {
            super(part,tier);
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FORMED,FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(FACING,ctx.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState state,Rotation rotation) {
            return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
        }
        @Override protected BlockState mirror(BlockState state,Mirror mirror) {
            return rotate(state,mirror.getRotation(state.getValue(FACING)));
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new StorageCore(pos,state); }

        @Override protected List<ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder params) {
            var drops=super.getDrops(state,params);
            if (params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY)
                    instanceof StorageCore unit && (unit.local.amount()>0 || unit.jacket))
                return drops.stream().map(stack->stack.is(asItem())?unit.pack():stack).toList();
            return drops;
        }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world,BlockState state,BlockEntityType<T> type) {
            return !world.isClientSide && type==StorageCore.TYPE.get()?(w,p,s,e)->((StorageCore)e).tick():null;
        }
    }

    static final class PortBlock extends Unit implements EntityBlock {
        PortBlock(int tier) {
            super(Part.PORT,tier);
            registerDefaultState(defaultBlockState().setValue(NORMAL,Direction.NORTH).setValue(MODE,0));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FORMED,MODE,NORMAL); }
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new StoragePort(pos,state); }
    }
}
