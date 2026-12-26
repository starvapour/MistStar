package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

final class Vinefruit extends Block implements HarvestTempo.Growth {
    static final String ID="green_vine_fruit", WHOLE="vinefruit_whole", JUICE="vinefruit_juice";
    static final IntegerProperty AGE=BlockStateProperties.AGE_2;
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,Vinefruit::new));
        Shore.parts.put(WHOLE,Miststar.BLOCKS.register(WHOLE,()->new Table(false)));
        Shore.parts.put(JUICE,Miststar.BLOCKS.register(JUICE,()->new Table(true)));
        Wildlife.item(WHOLE,Fruit::new);
        Wildlife.item(JUICE,Cup::new);
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    Vinefruit() { super(Properties.of().strength(.25f).sound(SoundType.VINE).noOcclusion().noCollission().randomTicks()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(AGE,FACE); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return rotate(s,m.getRotation(s.getValue(FACE))); }
    @Override public ItemStack getCloneItemStack(LevelReader w,BlockPos p,BlockState s) { return new ItemStack(Wildlife.get(WHOLE)); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        double z=s.getValue(AGE)==0?8:s.getValue(AGE)==1?11:12.5;
        double y=s.getValue(AGE)==0?12.5:15.5;
        return switch(s.getValue(FACE)) {
            case SOUTH -> box(1,2,0,15,y,z);
            case WEST -> box(16-z,2,1,16,y,15);
            case NORTH -> box(1,2,16-z,15,y,16);
            default -> box(0,2,1,z,y,15);
        };
    }
    private static boolean rock(LevelReader w,BlockPos wall,Direction face) {
        var b=w.getBlockState(wall);
        return (b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(BlockTags.TERRACOTTA) || b.is(Blocks.SANDSTONE)
                || b.is(Blocks.RED_SANDSTONE)) && b.isFaceSturdy(w,wall,face);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var d=s.getValue(FACE);
        return rock(w,p.relative(d.getOpposite()),d);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        return d==s.getValue(FACE).getOpposite() && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    static BlockState plant(Direction face,int age) {
        return Shore.block(ID).defaultBlockState().setValue(FACE,face).setValue(AGE,age);
    }
    static boolean put(Level w,BlockPos wall,Direction face,int age,Player player,ItemStack held) {
        var p=wall.relative(face);
        if (!face.getAxis().isHorizontal() || w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || !w.getWorldBorder().isWithinBounds(p)
                || !w.mayInteract(player,p) || !player.mayUseItemAt(p,face,held)
                || !w.isEmptyBlock(p) || !rock(w,wall,face)) return false;
        if (w.isClientSide) return true;
        if (!w.setBlockAndUpdate(p,plant(face,age))) return false;
        if (age==0 && w instanceof ServerLevel server) HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
        return true;
    }
    // 装饰阶段尚未结算天空光，依地表高度留出青蔓蛇贴壁所需的两格露天岩龛
    static boolean recess(LevelReader w,BlockPos q,Direction face) {
        var wall=q.relative(face.getOpposite());
        return rock(w,wall,face) && rock(w,wall.above(),face)
                && w.getHeight(Heightmap.Types.WORLD_SURFACE,q.getX(),q.getZ())==q.getY()
                && w.getBlockState(q.below()).isFaceSturdy(w,q.below(),Direction.UP);
    }
    // 果株与蛇穴的上下两块岩壁均在相邻一格内
    static boolean nearby(LevelReader w,BlockPos p) {
        var fruit=Shore.block(ID);
        for (var near:BlockPos.betweenClosed(p.offset(-1,-1,-1),p.offset(1,1,1)))
            if (w.getBlockState(near).is(fruit)) return true;
        return false;
    }
    private static boolean attach(WorldGenLevel w,BlockPos p,Direction face) {
        if (!w.ensureCanWrite(p) || !w.isEmptyBlock(p) || !rock(w,p.relative(face.getOpposite()),face)
                || !w.getBiome(p).is(HookedVine.HOME) || nearby(w,p)) return false;
        return w.setBlock(p,plant(face,2),UPDATE_CLIENTS);
    }
    static boolean wild(WorldGenLevel w,BlockPos surface) {
        // 先找岩龛，再沿同一面或绕过石角挂果，每次候选至多一株
        for (var column:BlockPos.withinManhattan(surface,2,0,2)) {
            var q=w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,column);
            if (w.isOutsideBuildHeight(q.above())) continue;
            for (var face:Direction.Plane.HORIZONTAL) {
                if (!recess(w,q,face) || !w.getBiome(q).is(HookedVine.HOME)) continue;
                for (var side:new Direction[]{face.getClockWise(),face.getCounterClockWise()}) {
                    var p=q.relative(side);
                    if (attach(w,p,face) || attach(w,p.above(),face) || attach(w,p.relative(face.getOpposite()),side)) return true;
                }
            }
        }
        return false;
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (!s.canSurvive(w,p) || w.getRawBrightness(p,0)<8) return false;
        if (stage>s.getValue(AGE)) w.setBlock(p,s.setValue(AGE,stage),UPDATE_CLIENTS);
        return true;
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (s.getValue(AGE)<2 && w.getRawBrightness(p,0)>=8 && r.nextInt(5)==0 && s.canSurvive(w,p)
                && !HarvestTempo.growing(w,p,this))
            w.setBlock(p,s.cycle(AGE),UPDATE_CLIENTS);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (s.getValue(AGE)!=2 || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)) return InteractionResult.FAIL;
        if (w instanceof ServerLevel server && w.getBlockState(p)==s && w.setBlock(p,s.setValue(AGE,0),UPDATE_CLIENTS)) {
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(WHOLE)));
            w.playSound(null,p,SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,SoundSource.BLOCKS,.7f,1.1f);
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }

    static final class Fruit extends BlockItem {
        Fruit() { super(Shore.block(WHOLE),new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext c) {
            var player=c.getPlayer();
            if (player==null || !c.getClickedFace().getAxis().isHorizontal()) return super.useOn(c);
            if (!put(c.getLevel(),c.getClickedPos(),c.getClickedFace(),0,player,c.getItemInHand())) return InteractionResult.FAIL;
            if (!c.getLevel().isClientSide) c.getItemInHand().consume(1,player);
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
    }
    static final class Cup extends BlockItem {
        Cup() {
            super(Shore.block(JUICE),new Item.Properties().stacksTo(1).food(new FoodProperties.Builder()
                    .nutrition(2).saturationModifier(.15f).alwaysEdible().usingConvertsTo(Items.BOWL).build()));
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            return c.isSecondaryUseActive()?super.useOn(c):InteractionResult.PASS;
        }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }
        @Override public ItemStack finishUsingItem(ItemStack stack,Level w,LivingEntity user) {
            var result=super.finishUsingItem(stack,w,user);
            if (user instanceof ServerPlayer player) {
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,60,0,false,false,true));
                Wildlife.award(player,"bitter_quiet");
            }
            return result;
        }
    }
    static final class Table extends Block {
        private final boolean cup;
        Table(boolean cup) {
            super(Properties.of().instabreak().sound(cup?SoundType.STONE:SoundType.WOOD).noOcclusion().noCollission());
            this.cup=cup;
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return cup?box(2.5,0,2.5,13.5,8,13.5):box(5.5,0,5.5,11,7.5,10.5);
        }
        @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
            return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return c.getLevel().getFluidState(c.getClickedPos()).isEmpty()?defaultBlockState():null;
        }
        @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
            return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
        }
        @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r) {
            if (cup) w.addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP,
                    p.getX()+.38+.24*r.nextDouble(),p.getY()+.51,p.getZ()+.38+.24*r.nextDouble(),0,.01,0);
        }
    }
}
