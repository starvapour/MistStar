package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

final class DullSedge extends ReactiveFlora implements HarvestTempo.Growth {
    static final String ID="dull_sedge",FRESH="dull_sedge_leaf_contact",LEAF="dull_sedge_leaf",CLEAR="dull_sedge_cleared",SOUP="dull_sedge_soup";
    static final BooleanProperty OPEN=BlockStateProperties.OPEN;
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,DullSedge::new));
        Wildlife.item(FRESH,Fresh::new);
        Wildlife.item(LEAF,Discharged::new);
        Wildlife.item(CLEAR,Cleared::new);
        Wildlife.item(SOUP,()->new Item(new Item.Properties().stacksTo(1).food(new FoodProperties.Builder()
                .nutrition(7).saturationModifier(.6f).usingConvertsTo(Items.BOWL).build())));
    }
    DullSedge() {
        super(Properties.ofFullCopy(Blocks.FERN).randomTicks());
        registerDefaultState(defaultBlockState().setValue(OPEN,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(OPEN); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return s.getValue(OPEN)?box(1,0,0,16,11,16):box(2,0,2,15,14,15);
    }
    @Override protected boolean mayPlaceOn(BlockState soil,BlockGetter w,BlockPos p) {
        return soil.is(BlockTags.DIRT) || soil.is(Blocks.FARMLAND) || soil.is(Shore.block("indigo_mat_soil"));
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return !(w instanceof Level level && level.dimension()==Cocoon.KEY) && super.canSurvive(s,w,p);
    }
    @Override protected boolean isRandomlyTicking(BlockState s) { return !s.getValue(OPEN); }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        // 红石导致的合叶仍可自然舒展，真正摘过鲜叶的植株要先长回。
        if (!s.getValue(OPEN) && s==w.getBlockState(p) && !HarvestTempo.growing(w,p,this)) growBack(w,p,s,2);
    }
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
        super.setPlacedBy(w,p,s,placer,stack);
        if (w instanceof ServerLevel server) HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (w.getMaxLocalRawBrightness(p)<8 || w.hasNeighborSignal(p)) return false;
        if (stage==2) w.setBlockAndUpdate(p,s.setValue(OPEN,true));
        return true;
    }
    private static void spark(ServerLevel w,BlockPos p,boolean pulse) {
        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,p.getX()+.5,p.getY()+.57,p.getZ()+.5,pulse?9:4,.18,.12,.18,.01);
        w.playSound(null,p,pulse?SoundEvents.SCULK_BLOCK_BREAK:SoundEvents.TRIDENT_HIT_GROUND,
                SoundSource.BLOCKS,pulse?.55f:.23f,pulse?.52f:1.9f);
    }
    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if (s.getValue(OPEN) && !w.isClientSide()) w.scheduleTick(p,this,1);
        return super.updateShape(s,side,other,w,p,q);
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (s.getValue(OPEN) && w.hasNeighborSignal(p) && w.setBlockAndUpdate(p,s.setValue(OPEN,false))) spark(w,p,true);
    }
    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s,Level w,BlockPos p) { return s.getValue(OPEN)?15:0; }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || w.getBlockState(p)!=s
                || !player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)) return InteractionResult.PASS;
        if (!s.getValue(OPEN)) {
            HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.sedge");
            return InteractionResult.PASS;
        }
        if (w.hasNeighborSignal(p)) return InteractionResult.PASS;
        if (w instanceof ServerLevel server && w.setBlockAndUpdate(p,s.setValue(OPEN,false))) {
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            spark(server,p,false);
            popResource(server,p,new ItemStack(Wildlife.get(FRESH)));
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    private static boolean station(Player player,BlockPos p) {
        return player!=null && player.mayBuild() && !player.isSpectator() && player.level().dimension()!=Cocoon.KEY
                && player.level().mayInteract(player,p);
    }
    static final class Fresh extends Item {
        Fresh() { super(new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext c) {
            var level=c.getLevel();
            var p=c.getClickedPos();
            var player=c.getPlayer();
            if (!station(player,p) || !player.isShiftKeyDown() || !level.getBlockState(p).is(Blocks.GRINDSTONE)) return InteractionResult.PASS;
            if (level instanceof ServerLevel w) {
                spark(w,p,false);
                player.setItemInHand(c.getHand(),ItemUtils.createFilledResult(c.getItemInHand(),player,new ItemStack(Wildlife.get(LEAF))));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
    static final class Discharged extends Item {
        Discharged() { super(new Item.Properties()); }
        private static boolean powered(Player player,BlockPos p) {
            return station(player,p) && player.level().getBlockState(p).is(Blocks.CAULDRON) && player.level().hasNeighborSignal(p);
        }
        private static BlockPos vessel(Player player) {
            var hit=getPlayerPOVHitResult(player.level(),player,ClipContext.Fluid.NONE);
            return hit.getType()==HitResult.Type.BLOCK && powered(player,hit.getBlockPos())?hit.getBlockPos():null;
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            if (!powered(c.getPlayer(),c.getClickedPos())) return InteractionResult.PASS;
            c.getPlayer().startUsingItem(c.getHand());
            return InteractionResult.CONSUME;
        }
        @Override public int getUseDuration(ItemStack stack,LivingEntity user) { return 40; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BRUSH; }
        @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
            if (!(user instanceof ServerPlayer player)) return;
            var p=vessel(player);
            if (p==null) player.stopUsingItem();
            else if (remaining%10==0) spark(player.serverLevel(),p,true);
        }
        @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity user) {
            if (user instanceof ServerPlayer player && vessel(player)!=null)
                return ItemUtils.createFilledResult(stack,player,new ItemStack(Wildlife.get(CLEAR)));
            return stack;
        }
    }
    static final class Cleared extends Item {
        Cleared() { super(new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext c) {
            var w=c.getLevel();
            var p=c.getClickedPos();
            var player=c.getPlayer();
            var pot=w.getBlockState(p);
            if (c.getHand()!=InteractionHand.MAIN_HAND || !station(player,p) || !pot.is(Blocks.WATER_CAULDRON)
                    || !CampfireBlock.isLitCampfire(w.getBlockState(p.below()))
                    || !player.getOffhandItem().is(Wildlife.get("leaf_soup"))) return InteractionResult.PASS;
            if (w instanceof ServerLevel server) {
                if (!player.getAbilities().instabuild) {
                    LayeredCauldronBlock.lowerFillLevel(pot,w,p);
                    c.getItemInHand().shrink(1);
                    player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Wildlife.get(SOUP)));
                } else player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SOUP)));
                server.playSound(null,p,SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,SoundSource.BLOCKS,.4f,1.3f);
                Wildlife.award(player,"sedge_broth");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
