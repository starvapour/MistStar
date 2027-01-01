package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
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
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// 每次只从桌上的菜取一份。份数属于方块状态，不需要方块实体或逐刻更新。
abstract class FeastBlock extends HorizontalDirectionalBlock {
    private static final IntegerProperty THREE=IntegerProperty.create("bites",0,2);
    private static final IntegerProperty FOUR=IntegerProperty.create("bites",0,3);
    private static final Codec<Cuisine.Dish> DISH=Codec.STRING.comapFlatMap(id->Cuisine.DISHES.stream()
            .filter(d->d.id().equals(id)).findFirst().map(DataResult::success)
            .orElseGet(()->DataResult.error(()->"Unknown dish "+id)),Cuisine.Dish::id);
    private static final MapCodec<FeastBlock> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
            DISH.fieldOf("dish").forGetter((FeastBlock b)->b.dish),
            BlockBehaviour.<FeastBlock>propertiesCodec()).apply(i,FeastBlock::create));
    private final Cuisine.Dish dish;
    private final VoxelShape[] shapes;
    private final int steamInterval;

    static void register() {
        for (var dish:Cuisine.DISHES) {
            var block=Miststar.BLOCKS.register(dish.id(),()->create(dish,BlockBehaviour.Properties.of()
                    .strength(.5f).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.DESTROY)));
            Wildlife.item(dish.id(),()->dish.id().equals("feast_eel_club")?EelClub.create(block.get())
                    :new PlateItem(block.get(),new Item.Properties().stacksTo(1)));
        }
    }

    @Nullable static Cuisine.Dish dish(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof FeastBlock feast?feast.dish:null;
    }

    static class PlateItem extends BlockItem {
        PlateItem(Block block,Item.Properties properties) { super(block,properties); }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            var dish=((FeastBlock)getBlock()).dish;
            lines.add(Component.translatable("tooltip.miststar.feast.share",dish.servings()).withColor(0x9ec8cf));
            var bonus=Cuisine.bonus(dish);
            if (bonus!=null) {
                var effect=Component.translatable(bonus.getDescriptionId());
                if (bonus.getAmplifier()>0) effect=Component.translatable("potion.withAmplifier",effect,
                        Component.translatable("potion.potency."+bonus.getAmplifier()));
                lines.add(Component.translatable("potion.withDuration",effect,MobEffectUtil.formatDuration(bonus,1,context.tickRate()))
                        .withColor(0xb0e8a9));
            }
        }
    }

    // Block 构造时已建好状态表，不能等实例字段赋值后再决定 bites 的取值范围。
    private static FeastBlock create(Cuisine.Dish dish,BlockBehaviour.Properties properties) {
        return switch (dish.servings()) {
            case 3 -> new FeastBlock(dish,properties) { @Override IntegerProperty bites() { return THREE; } };
            case 4 -> new FeastBlock(dish,properties) { @Override IntegerProperty bites() { return FOUR; } };
            default -> throw new IllegalArgumentException("Unsupported serving count for "+dish.id());
        };
    }

    abstract IntegerProperty bites();

    private FeastBlock(Cuisine.Dish dish,BlockBehaviour.Properties properties) {
        super(properties);
        this.dish=dish;
        shapes=plate(dish.id());
        steamInterval=switch (dish.station()) {
            case "stockpot" -> 3;
            case "steamer" -> dish.id().equals("feast_snow_clouds") || dish.id().equals("feast_berry_blossoms")?0:5;
            default -> 0;
        };
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(bites(),0));
    }

    // 盘底不动，叠饼、汤面和鳗段随份数下降。高度取自各份模型的最高点，保留半像素。
    private static VoxelShape[] plate(String id) {
        return switch (id) {
            case "feast_reef_fritters" -> plate(14,3);
            case "feast_bream_pillows" -> plate(13,4);
            case "feast_leaper_cutlet","feast_glazed_eel","feast_stonehide_patties" -> plate(14,4);
            case "feast_gourd_custard","feast_berry_blossoms","feast_chaff_dumplings",
                    "feast_snow_clouds" -> plate(13,5);
            case "feast_auk_roll","feast_sunback_hash","feast_violet_venison","feast_cap_buns",
                    "feast_striped_parcels" -> plate(14,5);
            case "feast_honey_folds" -> plate(13,5,4,3);
            case "feast_eel_club" -> plate(15,5,5,3);
            case "feast_cap_griddle" -> plate(13,6,4.5,3);
            case "feast_cream_caps","feast_honey_gourd" -> plate(12,6,5,4.5);
            case "feast_river_chowder" -> plate(12,6,5.5,4.5);
            case "feast_shore_broth" -> plate(13,6,5.5,4.5);
            case "feast_eel_clam_pot" -> plate(14,6,5,4.5);
            case "feast_violet_braise" -> plate(13,7,6.5,5.5,5);
            case "feast_auk_stew" -> plate(14,7,6,5);
            case "feast_wild_pot" -> plate(14,7,6.5,5.5,4.5);
            default -> plate(12,6);
        };
    }

    private static VoxelShape[] plate(int diameter,double... heights) {
        double edge=(16-diameter)/2d;
        var shapes=new VoxelShape[heights.length];
        for (int i=0;i<heights.length;i++) shapes[i]=box(edge,0,edge,16-edge,heights[i],16-edge);
        return shapes;
    }

    private VoxelShape shape(BlockState state) {
        return shapes[Math.min(state.getValue(bites()),shapes.length-1)];
    }

    @Override protected MapCodec<FeastBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING,bites());
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return shape(state);
    }
    @Override protected boolean isPathfindable(BlockState state,PathComputationType type) { return false; }
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return Block.canSupportCenter(level,pos.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState other,LevelAccessor level,
                                              BlockPos pos,BlockPos neighbor) {
        return side==Direction.DOWN && !state.canSurvive(level,pos)?Blocks.AIR.defaultBlockState()
                :super.updateShape(state,side,other,level,pos,neighbor);
    }
    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {
        return 15*(dish.servings()-state.getValue(bites()))/dish.servings();
    }

    @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random) {
        if (level.isClientSide && steamInterval>0 && random.nextInt(steamInterval)==0)
            Steam.emit(level,pos,shape(state).max(Direction.Axis.Y),random);
    }

    // 只复用客户端附近方块的随机显示刻和原版白烟，不同步温度、粒子或倒计时。
    static final class Steam {
        static void emit(Level level,BlockPos pos,double top,RandomSource random) {
            var mc=net.minecraft.client.Minecraft.getInstance();
            var setting=mc.options.particles().get();
            if (mc.level!=level || setting==net.minecraft.client.ParticleStatus.MINIMAL
                    || setting==net.minecraft.client.ParticleStatus.DECREASED && random.nextBoolean()) return;
            double x=pos.getX()+.5,y=pos.getY()+top,z=pos.getZ()+.5;
            if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(x,y,z)>144) return;
            var puff=mc.particleEngine.createParticle(ParticleTypes.WHITE_SMOKE,
                    x+(random.nextDouble()-.5)*.32,y+.02,z+(random.nextDouble()-.5)*.32,0,.014,0);
            if (puff!=null) {
                puff.scale(.52f);
                puff.setLifetime(10+random.nextInt(7));
            }
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (player.isSpectator() || !player.isAlive() || player.level()!=level || !player.canInteractWithBlock(pos,1)
                || !level.mayInteract(player,pos) || level.getBlockState(pos)!=state) return InteractionResult.PASS;
        if (!player.canEat(false)) return level.isClientSide && player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()
                ?InteractionResult.CONSUME:InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        int next=state.getValue(bites())+1;
        boolean last=next==dish.servings();
        // 先扣桌上的份数，防止邻接更新或两位食客同时取走最后一份。
        if (!(last?server.removeBlock(pos,false):server.setBlock(pos,state.setValue(bites(),next),UPDATE_ALL)))
            return InteractionResult.FAIL;
        player.getFoodData().eat(dish.nutrition(),dish.saturation());
        var bonus=Cuisine.bonus(dish);
        if (bonus!=null) player.addEffect(bonus);
        player.awardStat(Stats.ITEM_USED.get(asItem()));
        var stack=new ItemStack(this);
        if (player instanceof ServerPlayer diner) CriteriaTriggers.CONSUME_ITEM.trigger(diner,stack);
        server.gameEvent(player,GameEvent.EAT,pos);
        server.playSound(null,pos,SoundEvents.GENERIC_EAT,SoundSource.PLAYERS,.7f,.9f+server.random.nextFloat()*.2f);
        server.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,stack),pos.getX()+.5,
                pos.getY()+shape(state).max(Direction.Axis.Y),pos.getZ()+.5,6,.1,.03,.1,.025);
        if (last) {
            server.gameEvent(player,GameEvent.BLOCK_DESTROY,pos);
            if (!player.hasInfiniteMaterials()) player.getInventory().placeItemBackInInventory(new ItemStack(Items.BOWL));
        }
        return InteractionResult.SUCCESS;
    }
}
