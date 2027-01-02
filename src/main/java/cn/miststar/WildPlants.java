package cn.miststar;

import java.util.Map;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.registries.DeferredHolder;

final class WildPlants extends Feature<NoneFeatureConfiguration> {
    private static final Map<String, DeferredHolder<Block, Block>> PLANTS = new LinkedHashMap<>();
    private static final Map<String, DeferredHolder<Block, Block>> STEMS = new LinkedHashMap<>();
    private final String name;

    WildPlants(String name) { super(NoneFeatureConfiguration.CODEC); this.name = name; }

    static void register() {
        JawreedArch.BLOCK=Miststar.BLOCKS.register(JawreedArch.ID,JawreedArch::new);
        Wildlife.item("arcbamboo_flower",()->new Item(new Item.Properties()));
        for (String id : new String[]{"jawreed","arcbamboo","ribbonweed","anchorgrass"}) {
            if (id.equals("jawreed") || id.equals("arcbamboo")) {
                PLANTS.put(id,Miststar.BLOCKS.register(id, () -> id.equals("jawreed") ? new Jawreed() : new Cane(true)));
            } else if (id.equals("anchorgrass")) {
                PLANTS.put(id,Miststar.BLOCKS.register(id,()->new Anchorgrass(()->STEMS.get(id).get())));
                STEMS.put(id,Miststar.BLOCKS.register(id+"_stem",()->new KelpPlantBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(Blocks.KELP_PLANT)) {
                    @Override protected GrowingPlantHeadBlock getHeadBlock() { return (GrowingPlantHeadBlock)PLANTS.get(id).get(); }
                }));
            } else {
                PLANTS.put(id,Miststar.BLOCKS.register(id, () -> new KelpBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(Blocks.KELP)) {
                    @Override protected Block getBodyBlock() { return STEMS.get(id).get(); }
                }));
                STEMS.put(id,Miststar.BLOCKS.register(id+"_stem", () -> new KelpPlantBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(Blocks.KELP_PLANT)) {
                    @Override protected GrowingPlantHeadBlock getHeadBlock() {
                        return (GrowingPlantHeadBlock)PLANTS.get(id).get();
                    }
                }));
            }
            Wildlife.item(id, () -> new BlockItem(PLANTS.get(id).get(), new Item.Properties()) {
                @Override public int getBurnTime(ItemStack stack,net.minecraft.world.item.crafting.RecipeType<?> type) {
                    if (!id.equals("arcbamboo")) return super.getBurnTime(stack,type);
                    return Items.BAMBOO.getDefaultInstance().getBurnTime(type);
                }
            });
            Miststar.FEATURES.register(id, () -> new WildPlants(id));
        }
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (name.equals("jawreed") && JawreedArch.natural(context.level(),context.origin())) return true;
        return plant(context.level(),context.origin(),name,null);
    }

    static boolean summon(ServerPlayer player, BlockPos pos, String id) {
        var level=player.serverLevel();
        if (id.equals("jawreed")) {
            if (!player.mayBuild() || player.isSpectator() || level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)
                    || !level.mayInteract(player,pos.below())) return false;
            // 藤拱有独立的双岸支撑，失败后才检查直株的甘蔗式存活条件
            if (JawreedArch.grow(level,pos,player,false)) return true;
        }
        return PLANTS.containsKey(id) && plant(level,pos,id,player);
    }

    private static boolean plant(LevelAccessor level, BlockPos base, String id, ServerPlayer player) {
        var head = PLANTS.get(id).get().defaultBlockState();
        boolean wet = STEMS.containsKey(id);
        if (!level.getBlockState(base.below()).isFaceSturdy(level,base.below(),Direction.UP)
                || !head.canSurvive(level,base)) return false;
        if (player==null && wet && AbyssBed.poor(level,base)) return false;
        int limit = switch (id) {
            case "anchorgrass" -> 18;
            case "ribbonweed" -> 3+level.getRandom().nextInt(4);
            case "arcbamboo" -> 4+level.getRandom().nextInt(2);
            default -> 2;
        };
        int height = 0;
        while (height < limit) {
            var p = base.above(height);
            if (level.isOutsideBuildHeight(p) || (wet ? !level.getBlockState(p).is(Blocks.WATER)
                    || !level.getFluidState(p).isSource() : !level.isEmptyBlock(p))) break;
            if (player != null && !player.serverLevel().mayInteract(player,p)) return false;
            height++;
        }
        if (height < 2) return false;
        if (head.getBlock() instanceof Jawreed reed) head=reed.orient(level,base);
        if (id.equals("arcbamboo") && height>=4) head=head.setValue(Cane.RIPE,true);
        var stem = wet ? STEMS.get(id).get().defaultBlockState() : head.setValue(Cane.TIP,false);
        for (int i=0; i<height; i++) level.setBlock(base.above(i),i==height-1 ? head : stem,3);
        return true;
    }

    static void visit(Wildlife.Leaper fish, ServerLevel level) {
        var center = fish.blockPosition();
        for (var p : BlockPos.betweenClosed(center.offset(-3,0,-3),center.offset(3,4,3))) {
            var flower = level.getBlockState(p);
            if (!JawreedArch.bloom(flower) && !(flower.is(PLANTS.get("jawreed").get()) && flower.getValue(Cane.TIP))) continue;
            if (flower.getValue(Cane.RIPE)) continue;
            fish.leap(center,p);
            fish.playSound(WildSound.LEAP.sound(),.65F,1);
            if (!level.setBlockAndUpdate(p,flower.setValue(Cane.RIPE,true))) continue;
            var point=flower.getBlock() instanceof Cane cane?cane.root(level,p):p;
            HarvestTempo.get(level).clear(point);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,p.getX()+.5,p.getY()+.65,p.getZ()+.5,8,.3,.22,.3,0);
            for (var player : level.players()) if (player.distanceToSqr(fish) <= 64) Wildlife.award(player,"bloom");
            return;
        }
    }

    static final class Jawreed extends Cane {
        static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING=
                net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

        Jawreed() {
            super(false);
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FACING);
        }

        BlockState orient(BlockGetter world,BlockPos base) {
            var soil=base.below();
            var below=world.getBlockState(soil);
            if (below.is(this)) return defaultBlockState().setValue(FACING,below.getValue(FACING));
            // 与甘蔗的存活条件一致，多处临水时按固定次序择一，优先开水面。
            Direction fallback=Direction.NORTH;
            for (var side:Direction.Plane.HORIZONTAL) {
                var bank=soil.relative(side);
                if (world.getFluidState(bank).is(net.minecraft.tags.FluidTags.WATER))
                    return defaultBlockState().setValue(FACING,side);
                if (world.getBlockState(bank).is(Blocks.FROSTED_ICE)) fallback=side;
            }
            return defaultBlockState().setValue(FACING,fallback);
        }

        @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
            return orient(context.getLevel(),context.getClickedPos());
        }

        @Override protected BlockState rotate(BlockState state,Rotation rotation) {
            return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
        }

        @Override protected BlockState mirror(BlockState state,Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
    }

    static class Cane extends SugarCaneBlock implements BonemealableBlock, HarvestTempo.Growth {
        static final BooleanProperty TIP = BooleanProperty.create("tip");
        static final BooleanProperty RIPE = BooleanProperty.create("ripe");
        private static final VoxelShape STEM=box(3,0,5,7,16,11);
        private static final VoxelShape BEND=Shapes.or(box(3,0,5,7,12,11),box(5,10,5,13,16,10));
        private static final VoxelShape FLOWER=Shapes.or(BEND,box(7,3,2,16,11,10),box(11,10,5,13,15,8));
        private final boolean bamboo;
        Cane(boolean bamboo) {
            super(net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(Blocks.SUGAR_CANE));
            this.bamboo = bamboo;
            registerDefaultState(defaultBlockState().setValue(TIP,true).setValue(RIPE,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(TIP,RIPE);
        }
        @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
            if (!bamboo) return super.getShape(state,level,pos,context);
            return !state.getValue(TIP)?STEM:state.getValue(RIPE)?FLOWER:BEND;
        }
        @Override protected boolean canSurvive(BlockState state, LevelReader world, BlockPos pos) {
            if (!bamboo) return super.canSurvive(state,world,pos);
            var below = world.getBlockState(pos.below());
            return below.is(this) || below.is(BlockTags.DIRT) || below.is(BlockTags.SAND);
        }
        @Override protected BlockState updateShape(BlockState state, Direction face, BlockState neighbor,
                LevelAccessor world, BlockPos pos, BlockPos other) {
            if (face == Direction.UP) state = state.setValue(TIP,!neighbor.is(this)).setValue(RIPE,
                    state.getValue(RIPE) && !neighbor.is(this));
            return super.updateShape(state,face,neighbor,world,pos,other);
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                Player player,InteractionHand hand,BlockHitResult hit) {
            if (!bamboo && stack.is(Items.BONE_MEAL) && state.getValue(TIP) && level.getBlockState(pos.below()).is(this)
                    && !level.getBlockState(pos.below(2)).is(this)) {
                if (level.isClientSide) return ItemInteractionResult.SUCCESS;
                if (!(player instanceof ServerPlayer server) || !player.mayBuild() || !JawreedArch.grow(level,pos.below(),server,true))
                    return ItemInteractionResult.FAIL;
                stack.consume(1,player);
                level.levelEvent(1505,pos,0);
                return ItemInteractionResult.CONSUME;
            }
            if (!bamboo || !state.getValue(TIP) || !stack.is(Items.SHEARS))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!state.getValue(RIPE)) {
                if (level instanceof ServerLevel world)
                    HarvestTempo.waiting(world,root(world,pos),this,player,"message.miststar.harvest.plant.bamboo");
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!player.mayBuild() || !level.mayInteract(player,pos) || player.isSpectator()) return ItemInteractionResult.FAIL;
            if (level instanceof ServerLevel world && world.getBlockState(pos)==state && world.setBlockAndUpdate(pos,state.setValue(RIPE,false))) {
                HarvestTempo.start(world,root(world,pos),HarvestTempo.Cycle.SOFT);
                stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?
                        EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                popResource(world,pos,new ItemStack(Wildlife.get("arcbamboo_flower")));
                world.playSound(null,pos,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.7f,1.2f);
                Wildlife.award(player,"hanging_bloom");
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random) {
            if (!bamboo || !state.getValue(TIP) || !state.getValue(RIPE) || random.nextInt(4)!=0) return;
            double breeze=Math.sin(level.getGameTime()*.026+pos.getZ()*.11);
            if (Math.abs(breeze)<.35 || !level.isEmptyBlock(breeze>0?pos.east():pos.west())) return;
            var pollen=new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1,.78f,.28f),.45f);
            for (int i=0;i<3;i++) level.addParticle(pollen,pos.getX()+.75,pos.getY()+.2,pos.getZ()+.4,
                    breeze*(WeatherView.pollenDrift()+random.nextDouble()*.08),-.13,random.nextGaussian()*.05);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                Player player, BlockHitResult hit) {
            if (bamboo || !state.getValue(TIP) || level.getBlockState(pos)!=state)
                return InteractionResult.PASS;
            if (!state.getValue(RIPE)) {
                if (player.getMainHandItem().isEmpty() && level instanceof ServerLevel world)
                    HarvestTempo.waiting(world,root(world,pos),this,player,"message.miststar.harvest.plant.sugar");
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel world) {
                if (!world.setBlockAndUpdate(pos,state.setValue(RIPE,false))) return InteractionResult.FAIL;
                HarvestTempo.start(world,root(world,pos),HarvestTempo.Cycle.SOFT);
                popResource(level,pos,new ItemStack(Items.SUGAR));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
            super.onPlace(state,level,pos,old,moving);
            if (level instanceof ServerLevel world && !old.is(this)) begin(world,pos,state);
        }

        BlockPos root(LevelReader level,BlockPos p) {
            while (level.getBlockState(p.below()).is(this)) p=p.below();
            return p;
        }

        // 成熟进度挂在根部，长高、剪短和旧节的支撑检查都不能催熟新顶节。
        private void begin(ServerLevel w,BlockPos p,BlockState state) {
            if (!state.getValue(TIP) || state.getValue(RIPE) || bamboo && !tall(w,p)) return;
            var base=root(w,p);
            if (!HarvestTempo.growing(w,base,this)) HarvestTempo.start(w,base,HarvestTempo.Cycle.SOFT);
        }

        @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
            while (w.getBlockState(p.above()).is(this)) p=p.above();
            var tip=w.getBlockState(p);
            if (!tip.getValue(TIP) || bamboo && !tall(w,p) || !tip.canSurvive(w,p)) return false;
            if (stage==2 && !tip.getValue(RIPE)) w.setBlockAndUpdate(p,tip.setValue(RIPE,true));
            return true;
        }

        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state!=level.getBlockState(pos) || !state.getValue(TIP)) return;
            begin(level,pos,state);
            if (bamboo) {
                if (random.nextInt(3)==0 && isValidBonemealTarget(level,pos,state))
                    level.setBlockAndUpdate(pos.above(),defaultBlockState().setValue(RIPE,state.getValue(RIPE)));
            } else {
                boolean ripe=state.getValue(RIPE);
                boolean free=level.isEmptyBlock(pos.above());
                super.randomTick(state,level,pos,random);
                // 原版甘蔗长高后会用旧状态重置年龄，须再次校正旧节
                var tip=level.getBlockState(pos.above());
                var stem=level.getBlockState(pos);
                if (free && tip.is(this) && stem.is(this)) {
                    level.setBlockAndUpdate(pos,stem.setValue(TIP,false).setValue(RIPE,false));
                    level.setBlockAndUpdate(pos.above(),tip.setValue(RIPE,ripe)
                            .setValue(Jawreed.FACING,state.getValue(Jawreed.FACING)));
                }
            }
        }
        @Override public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
            if (!bamboo || !state.getValue(TIP) || !level.isEmptyBlock(pos.above())) return false;
            for (int n=1; n<5; n++) if (!level.getBlockState(pos.below(n)).is(this)) return true;
            return false;
        }
        @Override public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) { return true; }
        @Override public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
            boolean ripe=tall(level,pos.above());
            if (level.setBlockAndUpdate(pos.above(),defaultBlockState().setValue(RIPE,ripe)) && ripe)
                HarvestTempo.get(level).clear(root(level,pos));
        }
        private boolean tall(LevelReader level,BlockPos tip) {
            for (int n=1;n<=3;n++) if (!level.getBlockState(tip.below(n)).is(this)) return false;
            return true;
        }
    }
}
