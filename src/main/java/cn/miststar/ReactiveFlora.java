package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

abstract class ReactiveFlora extends BushBlock {
    static final String FRUIT="cracklefruit", SPICE=FRUIT+"_spice";
    static final String GRASS="magnet_grass", SILK=GRASS+"_observation";
    static final IntegerProperty POPS=IntegerProperty.create("pops",0,100);
    static final BooleanProperty HANGING=BooleanProperty.create("hanging");
    static final BooleanProperty HIDDEN=BooleanProperty.create("hidden_bug");
    static final BooleanProperty CHARGED=BooleanProperty.create("charged");
    static final BooleanProperty CONTACT=BooleanProperty.create("contact");

    static void register() {
        // 独立陈列格只用于展示，不参与采收和世界生成
        String study=FRUIT+"_branch_study_";
        Miststar.BLOCKS.register(study+"log",()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG).noLootTable()));
        Miststar.BLOCKS.register(study+"leaf",()->new Block(Properties.ofFullCopy(Blocks.OAK_LEAVES).noOcclusion().noLootTable()));
        Miststar.BLOCKS.register(study+"display",()->new Block(Properties.of().noCollission().noOcclusion().noLootTable()));
        CrackleCrown.register();
        Shore.parts.put(FRUIT,Miststar.BLOCKS.register(FRUIT,Fruit::new));
        Shore.parts.put(GRASS,Miststar.BLOCKS.register(GRASS,Grass::new));
        for (var id:java.util.List.of(SPICE,SILK)) Wildlife.item(id,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(FRUIT,()->new Shore(FRUIT));
    }

    ReactiveFlora(Properties properties) { super(properties.offsetType(OffsetType.NONE)); }
    @Override protected com.mojang.serialization.MapCodec<ReactiveFlora> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }
    @Override protected boolean mayPlaceOn(BlockState s,BlockGetter w,BlockPos p) {
        return s.isFaceSturdy(w,p,Direction.UP);
    }
    static boolean wild(LevelAccessor w,BlockPos p,String id) {
        if (!FRUIT.equals(id)) return false;
        var state=Shore.block(id).defaultBlockState();
        if (!w.isEmptyBlock(p) || !state.canSurvive(w,p)) return false;
        if(w.getRandom().nextInt(5)==0 && w.getBiome(p).is(net.minecraft.resources.ResourceLocation.parse("miststar:gulong_rainforest"))
                && CrackleCrown.grow(w,p,w.getRandom().nextInt(3),w.getRandom().nextInt(4),null))return true;
        state=state.setValue(POPS,100).setValue(HIDDEN,w.getRandom().nextInt(12)==0);
        return w.setBlock(p,state,2);
    }

    private static final class Fruit extends ReactiveFlora implements HarvestTempo.Growth {
        Fruit() {
            super(Properties.ofFullCopy(Blocks.FERN).randomTicks());
            registerDefaultState(defaultBlockState().setValue(HIDDEN,false).setValue(HANGING,false).setValue(POPS,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(POPS,HIDDEN,HANGING); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            if(s.getValue(HANGING))return box(2,0,3,14,16,13);
            return box(2,0,3,14,12,13);
        }
        @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p){
            return s.getValue(HANGING)?w.getBlockState(p.above()).is(Shore.block(CrackleCrown.LOG)):super.canSurvive(s,w,p);
        }
        @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c){
            var above=c.getClickedPos().above();
            if(c.getClickedFace()==Direction.DOWN && c.getLevel().getBlockState(above).is(Shore.block(CrackleCrown.LOG)))
                return defaultBlockState().setValue(HANGING,true);
            return super.getStateForPlacement(c);
        }
        @Override protected BlockState updateShape(BlockState s,Direction d,BlockState neighbor,LevelAccessor w,BlockPos p,BlockPos q){
            if(s.getValue(HANGING) && d==Direction.UP && !neighbor.is(Shore.block(CrackleCrown.LOG)))return Blocks.AIR.defaultBlockState();
            return super.updateShape(s,d,neighbor,w,p,q);
        }
        @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
            if (s.getValue(HIDDEN) && next.isAir() && w instanceof ServerLevel server)
                FruitMimicBug.emerge(server,p,s.getValue(POPS)<100);
            super.onRemove(s,w,p,next,moving);
        }
        @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
            super.setPlacedBy(w,p,s,placer,stack);
            if (w instanceof ServerLevel server) ripen(server,p);
        }
        private void ripen(ServerLevel server,BlockPos p) {
            // 最后 99 声仍间隔 2–6 刻，连响也算在整轮 18–30 分钟内。
            var cycle=HarvestTempo.Cycle.SOFT;
            HarvestTempo.start(server,p,cycle.min+server.random.nextInt(cycle.max-cycle.min-99*6+1));
        }
        @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
            if (w.getRawBrightness(p,0)<8 || !s.canSurvive(w,p)) return false;
            if (stage==2 && s.getValue(POPS)==0) pop(s,w,p,w.random);
            return true;
        }
        @Override protected boolean isRandomlyTicking(BlockState s) { return s.getValue(POPS)==0; }
        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
            if (w.getRawBrightness(p,0)>=8) tick(s,w,p,random);
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
            if (s!=w.getBlockState(p) || (s.getValue(POPS)==0 && HarvestTempo.growing(w,p,this))) return;
            pop(s,w,p,random);
        }
        private void pop(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
            int n=s.getValue(POPS);
            if (n==100) return;
            w.setBlock(p,s.setValue(POPS,n+1),2);
            w.playSound(null,p,SoundEvents.BAMBOO_WOOD_BUTTON_CLICK_ON,SoundSource.BLOCKS,
                    n==99 ? .85f : .22f,.65f+random.nextFloat()*.75f);
            if (n<99) w.scheduleTick(p,this,2+random.nextInt(5));
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
            if (w.getBlockState(p)!=s) return InteractionResult.PASS;
            if (s.getValue(POPS)!=100) {
                if (player.getMainHandItem().isEmpty() && !player.isSpectator() && player.mayBuild() && w.mayInteract(player,p)) {
                    if (s.getValue(POPS)>0) HarvestAnimal.notice(player,"message.miststar.harvest.plant.popping");
                    else HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.crackle");
                }
                return InteractionResult.PASS;
            }
            if (w instanceof ServerLevel server) {
                if (s.getValue(HIDDEN)) {
                    server.removeBlock(p,false);
                    Wildlife.award(player,"false_fruit");
                    return InteractionResult.CONSUME;
                }
                if (!server.setBlock(p,s.setValue(POPS,0),2)) return InteractionResult.FAIL;
                ripen(server,p);
                popResource(server,p,new ItemStack(Wildlife.get(SPICE)));
                if (player instanceof ServerPlayer sp) Wildlife.award(sp,"hundred_pops");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }

    private static final class Grass extends ReactiveFlora {
        Grass() {
            super(Properties.ofFullCopy(Blocks.FERN));
            registerDefaultState(defaultBlockState().setValue(CHARGED,false).setValue(CONTACT,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(CHARGED,CONTACT); }
        @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
            return !(w instanceof Level level && level.dimension()==Cocoon.KEY) && super.canSurvive(s,w,p);
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
            if (s.getValue(CONTACT)) w.setBlock(p,s.setValue(CONTACT,false),2);
        }
        @Override protected boolean isSignalSource(BlockState s) { return true; }
        @Override protected int getSignal(BlockState s,BlockGetter w,BlockPos p,Direction side) {
            return s.getValue(CHARGED) ? 15 : 0;
        }
        @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
            if (w instanceof ServerLevel server && e instanceof ItemEntity item && item.isAlive()
                    && item.getItem().is(Items.REDSTONE) && !s.getValue(CHARGED)
                    && server.getBlockState(p)==s && server.setBlockAndUpdate(p,s.setValue(CHARGED,true).setValue(CONTACT,true))) {
                server.scheduleTick(p,this,36);
                var stack=item.getItem().copy();
                stack.shrink(1);
                if (stack.isEmpty()) item.discard();
                else item.setItem(stack);
            }
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
            if (!s.getValue(CHARGED)) return InteractionResult.PASS;
            if (!w.isClientSide && w.setBlockAndUpdate(p,s.setValue(CHARGED,false).setValue(CONTACT,false)))
                Wildlife.award(player,"static_cling");
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
