package cn.miststar;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Kitchen {
    static final List<String> STATIONS=List.of("skillet","steamer","stockpot");
    private static final Map<String,DeferredHolder<Block,Stove>> BLOCKS=new LinkedHashMap<>();
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<KitchenCore>> TYPE=
            Miststar.ANCHORS.register("kitchen",()->BlockEntityType.Builder.of(KitchenCore::new,
                    BLOCKS.values().stream().map(e->e.get()).toArray(Block[]::new)).build(null));
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<KitchenMenu>> MENU=MENUS.register("kitchen",()->
            IMenuTypeExtension.create((id,inventory,buf)->new KitchenMenu(id,inventory,STATIONS.get(buf.readVarInt()))));

    static void register(IEventBus bus) {
        for (String station:STATIONS) {
            String id="kitchen_"+station;
            var block=Miststar.BLOCKS.register(id,()->new Stove(station));
            BLOCKS.put(station,block);
            Wildlife.item(id,()->new BlockItem(block.get(),new Item.Properties()));
        }
        MENUS.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->{
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TYPE.get(),SidedInvWrapper::new);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,TYPE.get(),(core,side)->core.waterPort);
        });
        if (FMLEnvironment.dist==Dist.CLIENT) KitchenScreen.register(bus);
    }

    static Stove block(String id) {
        return BLOCKS.get(id.startsWith("kitchen_")?id.substring(8):id).get();
    }

    static Item item(String id) {
        return BuiltInRegistries.ITEM.get(id.contains(":")?ResourceLocation.parse(id):ResourceLocation.fromNamespaceAndPath("miststar",id));
    }

    static Component text(String name,Object... args) {
        return Component.translatable("kitchen.miststar."+name,args);
    }

    static final class Stove extends Block implements EntityBlock {
        final String station;
        private final Map<Direction,VoxelShape> shapes=new EnumMap<>(Direction.class);

        private Stove(String station) {
            super(Properties.of().mapColor(MapColor.STONE).instrument(NoteBlockInstrument.BASEDRUM).strength(3.5F)
                    .noOcclusion().pushReaction(PushReaction.BLOCK)
                    .lightLevel(state->state.getValue(BlockStateProperties.LIT)?12:0));
            this.station=station;
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH)
                    .setValue(BlockStateProperties.LIT,false));
            var base=box(1,0,1,15,7,15);
            for (var face:Direction.Plane.HORIZONTAL) {
                var vessel=switch (station) {
                    case "skillet" -> Shapes.or(turn(face,1,7,3,12,10,13),turn(face,12,8,7,16,10,9));
                    case "stockpot" -> Shapes.or(box(2,7,2,14,15,14),turn(face,0,10,6,16,12,10));
                    default -> box(2,7,2,14,16,14);
                };
                shapes.put(face,Shapes.or(base,vessel));
            }
        }

        private static VoxelShape turn(Direction face,int x,int y,int z,int X,int Y,int Z) {
            return switch (face) {
                case EAST -> box(16-Z,y,x,16-z,Y,X);
                case SOUTH -> box(16-X,y,16-Z,16-x,Y,16-z);
                case WEST -> box(z,y,16-X,Z,Y,16-x);
                default -> box(x,y,z,X,Y,Z);
            };
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING,BlockStateProperties.LIT);
        }
        @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
            return shapes.get(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,ctx.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState state,Rotation rotation) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING,rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override protected BlockState mirror(BlockState state,Mirror mirror) {
            return rotate(state,mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new KitchenCore(pos,state); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            return !level.isClientSide && type==TYPE.get()?(w,p,s,e)->((KitchenCore)e).tick():null;
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level world,BlockPos pos,
                                                           Player player,InteractionHand hand,BlockHitResult hit) {
            if (!station.equals("skillet") && stack.is(Items.WATER_BUCKET) && !player.isShiftKeyDown()) {
                if (world.isClientSide) return ItemInteractionResult.SUCCESS;
                if (player.mayBuild() && !player.isSpectator() && world.mayInteract(player,pos)
                        && world.getBlockEntity(pos) instanceof KitchenCore core) {
                    if (core.pour()) {
                        if (!player.isCreative()) player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,new ItemStack(Items.BUCKET)));
                    } else player.displayClientMessage(text("no_room"),true);
                }
                return ItemInteractionResult.CONSUME;
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
            if (player.isShiftKeyDown()) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && !p.isSpectator() && world.mayInteract(p,pos)
                    && world.getBlockEntity(pos) instanceof KitchenCore core)
                p.openMenu(core,buf->buf.writeVarInt(STATIONS.indexOf(station)));
            return InteractionResult.sidedSuccess(world.isClientSide);
        }

        @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
        @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {
            return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!next.is(this) && !level.isClientSide && level.getBlockEntity(pos) instanceof KitchenCore core) {
                Containers.dropContents(level,pos,core);
                level.updateNeighbourForOutputSignal(pos,this);
            }
            super.onRemove(state,level,pos,next,moving);
        }

        @Override public void animateTick(BlockState state,Level world,BlockPos pos,RandomSource random) {
            if (!state.getValue(BlockStateProperties.LIT)) return;
            var dir=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            double x=pos.getX()+.5,z=pos.getZ()+.5;
            world.addParticle(ParticleTypes.FLAME,x+dir.getStepX()*.45,pos.getY()+.2,z+dir.getStepZ()*.45,0,0,0);
            if (random.nextBoolean()) world.addParticle(ParticleTypes.SMOKE,
                    x+(random.nextDouble()-.5)*.42,pos.getY()+(station.equals("skillet")?.65:1.01),
                    z+(random.nextDouble()-.5)*.42,0,.035,0);
            if (random.nextInt(8)==0) world.playLocalSound(x,pos.getY()+.25,z,SoundEvents.FURNACE_FIRE_CRACKLE,
                    SoundSource.BLOCKS,.45f,1f,false);
        }
    }
}
