package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// 同一件食物仍能在手中使用。桌上只记录朝向与已取份数，不复制物品组件或保存方块实体。
@EventBusSubscriber(modid="miststar")
abstract class TableFood extends HorizontalDirectionalBlock {
    private static final Map<String,Supplier<? extends Block>> TABLES=new HashMap<>();
    private static final IntegerProperty TWO=IntegerProperty.create("bites",0,1);
    private static final IntegerProperty THREE=IntegerProperty.create("bites",0,2);
    private static final IntegerProperty FOUR=IntegerProperty.create("bites",0,3);
    private static final MapCodec<TableFood> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
            Codec.STRING.fieldOf("food").forGetter((TableFood b)->b.id),
            BlockBehaviour.<TableFood>propertiesCodec()).apply(i,TableFood::create));
    private final String id;
    private final VoxelShape[] shapes;
    private final int portions;

    static void register() {
        for (String id:CreativeCatalog.FOOD_ORDER) {
            if (!id.equals(Vinefruit.JUICE)) register(id);
        }
        TABLES.put(Vinefruit.JUICE,()->Shore.block(Vinefruit.JUICE));
        register("hollow_gourd_sap");
    }

    private static void register(String id) {
        TABLES.put(id,Miststar.BLOCKS.register("served_"+id,()->create(id)));
    }

    private static int portions(String id) {
        return switch (id) {
            case "syrup_pie" -> 4;
            case "dull_sedge_soup","leaf_soup","leaper_chowder" -> 3;
            case "honey_crisp",Vinefruit.JUICE,"snowdisc_quadruped_cooked_meat" -> 2;
            default -> id.startsWith("cooked_")?2:1;
        };
    }

    @Nullable static Component hint(ItemStack stack) {
        var key=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!key.getNamespace().equals("miststar")) return null;
        String id=key.getPath();
        if (!TABLES.containsKey(id)) return null;
        return switch (id) {
            case "sea_chaff_bug_egg" -> Component.translatable("tooltip.miststar.table.egg");
            case "leaf_meal" -> Component.translatable("tooltip.miststar.table.retrieve");
            default -> Component.translatable("tooltip.miststar.table",portions(id));
        };
    }

    static TableFood create(String id) {
        return create(id,BlockBehaviour.Properties.of().instabreak().noOcclusion().noCollission()
                .sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY));
    }

    private static TableFood create(String id,BlockBehaviour.Properties properties) {
        return switch (portions(id)) {
            case 2 -> new TableFood(id,properties) { @Override IntegerProperty bites() { return TWO; } };
            case 3 -> new TableFood(id,properties) { @Override IntegerProperty bites() { return THREE; } };
            case 4 -> new TableFood(id,properties) { @Override IntegerProperty bites() { return FOUR; } };
            default -> new TableFood(id,properties) { @Override IntegerProperty bites() { return null; } };
        };
    }

    @Nullable abstract IntegerProperty bites();

    private TableFood(String id,BlockBehaviour.Properties properties) {
        super(properties);
        this.id=id;
        portions=portions(id);
        shapes=TableFoodShapes.shapes(id);
        var state=stateDefinition.any().setValue(FACING,Direction.NORTH);
        registerDefaultState(bites()==null?state:state.setValue(bites(),0));
    }

    @Override public Item asItem() { return BuiltInRegistries.ITEM.get(Cocoon.id(id)); }
    @Override protected MapCodec<TableFood> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING);
        if (bites()!=null) builder.add(bites());
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return context.getLevel().getFluidState(context.getClickedPos()).isEmpty()
                ?defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite()):null;
    }

    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP);
    }

    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState other,LevelAccessor level,
                                               BlockPos pos,BlockPos neighbor) {
        return side==Direction.DOWN && !state.canSurvive(level,pos)?Blocks.AIR.defaultBlockState()
                :super.updateShape(state,side,other,level,pos,neighbor);
    }

    private int eaten(BlockState state) { return bites()==null?0:state.getValue(bites()); }
    private VoxelShape shape(BlockState state) {
        return shapes[eaten(state)*4+state.getValue(FACING).get2DDataValue()];
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return shape(state);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {
        return 15*(portions-eaten(state))/portions;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void serve(PlayerInteractEvent.RightClickBlock event) {
        Player player=event.getEntity();
        if (!player.isShiftKeyDown() || event.getFace()!=Direction.UP || player.isSpectator() || !player.mayBuild()) return;
        var stack=event.getItemStack();
        if (stack.isEmpty()) return;
        var key=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!key.getNamespace().equals("miststar")) return;
        var block=TABLES.get(key.getPath());
        if (block==null || !ItemStack.isSameItemSameComponents(stack,stack.getItem().getDefaultInstance())) return;
        var world=event.getLevel();
        var base=event.getPos();
        var pos=base.above();
        if (key.getPath().equals("sea_chaff_bug_egg") && !world.getBlockState(base).is(BlockTags.PLANKS)) return;
        if (!world.isInWorldBounds(pos) || !world.isLoaded(pos) || !world.isEmptyBlock(pos)
                || !world.mayInteract(player,pos) || !player.mayUseItemAt(pos,Direction.UP,stack)) return;
        var state=block.get().defaultBlockState().setValue(FACING,player.getDirection().getOpposite());
        if (!state.canSurvive(world,pos)) return;
        if (!world.isClientSide) {
            var before=BlockSnapshot.create(world.dimension(),world,pos);
            if (!world.setBlock(pos,state,UPDATE_CLIENTS)) return;
            if (EventHooks.onBlockPlace(player,before,Direction.UP)) {
                before.restore(UPDATE_CLIENTS);
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
                return;
            }
            stack.consume(1,player);
            world.updateNeighborsAt(pos,state.getBlock());
            world.gameEvent(player,GameEvent.BLOCK_PLACE,pos);
            world.playSound(null,pos,SoundEvents.WOOD_PLACE,SoundSource.BLOCKS,.55f,1.25f);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(world.isClientSide));
        event.setCanceled(true);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || player.isSpectator() || !player.isAlive() || player.level()!=world
                || !player.canInteractWithBlock(pos,1) || !world.mayInteract(player,pos) || world.getBlockState(pos)!=state)
            return InteractionResult.PASS;
        var stack=new ItemStack(asItem());
        var food=stack.getFoodProperties(player);
        if (food!=null && !player.canEat(food.canAlwaysEat())) return InteractionResult.PASS;
        if (!(world instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        int count=eaten(state);
        boolean last=count+1==portions;
        if (!(last?server.removeBlock(pos,false):server.setBlock(pos,state.setValue(bites(),count+1),UPDATE_ALL)))
            return InteractionResult.FAIL;
        if (food!=null && portions>1) {
            int n=food.nutrition()*(count+1)/portions-food.nutrition()*count/portions;
            food=new FoodProperties(n,food.saturation()/portions,food.canAlwaysEat(),
                    food.eatSeconds(),food.usingConvertsTo(),food.effects());
            stack.set(DataComponents.FOOD,food);
        }
        // 末份走原物品的用完逻辑，药效、成就与容器只结算一次。青叶粉仅从桌上取回。
        if (last) {
            var rest=id.equals("leaf_meal")?stack:stack.finishUsingItem(server,player);
            if (!rest.isEmpty() && !player.hasInfiniteMaterials()) player.getInventory().placeItemBackInInventory(rest);
        } else {
            player.getFoodData().eat(food);
            server.gameEvent(player,GameEvent.EAT,pos);
            server.playSound(null,pos,id.equals(Vinefruit.JUICE)?SoundEvents.GENERIC_DRINK:SoundEvents.GENERIC_EAT,
                    SoundSource.PLAYERS,.7f,1f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random) {
        if (portions==3 && random.nextInt(4)==0) FeastBlock.Steam.emit(level,pos,shape(state).max(Direction.Axis.Y),random);
        else if (id.equals(Vinefruit.JUICE) && random.nextInt(8)==0)
            level.addParticle(ParticleTypes.BUBBLE_POP,pos.getX()+.5,pos.getY()+shape(state).max(Direction.Axis.Y),
                    pos.getZ()+.5,0,.01,0);
    }
}
