package cn.miststar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Figurines {
    static final List<String> KEYS=load();
    static final Set<String> CHARACTERS=Set.of("changming","xinglan");
    private static final List<DeferredHolder<Block, Plinth>> blocks=new ArrayList<>();
    private static final List<DeferredHolder<Item, Item>> items=new ArrayList<>();
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Display>> TYPE=Miststar.ANCHORS.register("figurine",()->
            BlockEntityType.Builder.of(Display::new,blocks.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    private static List<String> load() {
        try (var in=new BufferedReader(new InputStreamReader(Figurines.class.getResourceAsStream(
                "/assets/miststar/figurines/index.txt"),StandardCharsets.UTF_8))) {
            return in.lines().toList();
        } catch(IOException e) { throw new UncheckedIOException(e); }
    }

    static void register() {
        // 方块标识决定物种，方块实体只提供渲染入口，不存储动画状态
        for(int i=0;i<KEYS.size();i++) {
            int index=i;
            String id="figurine_"+KEYS.get(i);
            var block=Miststar.BLOCKS.register(id,()->new Plinth(index));
            blocks.add(block);
            items.add(Miststar.ITEMS.register(id,()->new ModelItem(block.get(),index)));
        }
    }

    static Item item(int i) { return items.get(i).get(); }
    static Item changming() { return item(KEYS.indexOf("changming")); }
    static Item xinglan() { return item(KEYS.indexOf("xinglan")); }
    static boolean randomDrop(String key) { return !key.startsWith("race_") && !CHARACTERS.contains(key); }
    static int index(Item item) { return item instanceof ModelItem m?m.index:-1; }

    static final class Display extends BlockEntity {
        Display(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state); }
    }

    static final class Plinth extends Block implements EntityBlock {
        private static final VoxelShape OUTLINE=Shapes.or(box(0,0,0,16,2.7,16),box(2,2.7,2,14,13,14));
        final int index;
        Plinth(int index) {
            super(Properties.of().strength(.25f).sound(SoundType.DEEPSLATE_TILES).noOcclusion()
                    .lightLevel(state->state.getValue(BlockStateProperties.LEVEL)));
            this.index=index;
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH)
                    .setValue(BlockStateProperties.LEVEL,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING,BlockStateProperties.LEVEL);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,context.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState s,Rotation r) {
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING,r.rotate(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override protected BlockState mirror(BlockState s,Mirror m) {
            return rotate(s,m.getRotation(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override protected InteractionResult useWithoutItem(BlockState state,Level w,BlockPos pos,Player player,BlockHitResult hit) {
            var held=player.getMainHandItem();
            if (player.isSecondaryUseActive() || held.getItem() instanceof BlockItem
                    || held.is(Miststar.PDA.get()) || held.getItem() instanceof AdminFeather) return InteractionResult.PASS;
            if (!player.mayBuild() || player.isSpectator()) return InteractionResult.PASS;
            if (w.isClientSide) return InteractionResult.SUCCESS;
            return FigurineLightMenu.open(player,pos)?InteractionResult.CONSUME:InteractionResult.PASS;
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return OUTLINE; }
        @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.ENTITYBLOCK_ANIMATED; }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new Display(p,s); }
        @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random) {
            if (!KEYS.get(index).equals("changming")) return;
            for (int i=0,n=1+(random.nextInt(3)==0?1:0);i<n;i++) {
                double ang=random.nextDouble()*Math.PI*2;
                double r=.18+random.nextDouble()*.16;
                double y=.24+random.nextDouble()*.54;
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        pos.getX()+.5+Math.cos(ang)*r,pos.getY()+y,pos.getZ()+.5+Math.sin(ang)*r,
                        (random.nextDouble()-.5)*.008,.012+random.nextDouble()*.016,(random.nextDouble()-.5)*.008);
            }
        }
    }

    static final class ModelItem extends BlockItem {
        final int index;
        @Override public void inventoryTick(ItemStack stack,Level level,net.minecraft.world.entity.Entity owner,int slot,boolean selected) {
            if (owner instanceof net.minecraft.server.level.ServerPlayer player && !player.isSpectator()
                    && !Survey.known(player).contains("figurine_guide")) Survey.obtainedModel(player);
        }
        ModelItem(Block block,int index) {
            super(block,new Item.Properties());
            this.index=index;
        }
    }
}
