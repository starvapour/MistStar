package cn.miststar;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

final class SpireTree extends RotatedPillarBlock {
    static final String ID="spire_tree", LOG=ID+"_log", LEAVES=ID+"_leaves", BOARD=ID+"_planks", SEED=ID+"_sapling";
    static final String FALL=ID+"_stormfall", DOWN=FALL+"_log", CHAR=FALL+"_char", SPLIT=FALL+"_split", CINDER=FALL+"_cinder";
    static final String CHIP=ID+"_wood_fragment", FLAKE=FALL+"_char_flake";
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:gulong_rainforest");
    static final DirectionProperty FACE=BlockStateProperties.FACING;
    private static final TreeForms FORMS=new TreeForms(ID,"terraced","mantle","spire");

    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,SpireTree::new));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,()->new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES))));
        Shore.parts.put(BOARD,Miststar.BLOCKS.register(BOARD,()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        for (var key:new String[]{DOWN,CHAR})
            Shore.parts.put(key,Miststar.BLOCKS.register(key,()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG))));
        for (var key:new String[]{SPLIT,CINDER}) Shore.parts.put(key,Miststar.BLOCKS.register(key,BreakEnd::new));
        Wildlife.item(CHIP,()->new Item(new Item.Properties()));
        Wildlife.item(FLAKE,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    static final BooleanProperty SHARP=BooleanProperty.create("sharp");
    SpireTree() {
        super(Properties.ofFullCopy(Blocks.OAK_LOG).strength(3.5f,5));
        registerDefaultState(defaultBlockState().setValue(SHARP,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(SHARP);
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        if (!s.getValue(SHARP)) return Shapes.block();
        return s.getValue(AXIS)==Direction.Axis.X?box(.5,0,0,15.5,16,16):box(0,0,.5,16,16,15.5);
    }
    @Override protected VoxelShape getBlockSupportShape(BlockState s,BlockGetter w,BlockPos p) { return Shapes.block(); }
    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
        if (w.isClientSide || !s.getValue(SHARP) || !(e instanceof LivingEntity) || e.isShiftKeyDown() || e.invulnerableTime>0) return;
        if (e.isSprinting() || e.getBbWidth()>1.5f) e.hurt(w.damageSources().generic(),2);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level w,BlockPos p,Player player,
                                                       InteractionHand hand,BlockHitResult hit) {
        if (!held.is(Items.SHEARS) || !s.getValue(SHARP)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player.isSpectator() || !player.mayBuild() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (!w.isClientSide && w.setBlock(p,s.setValue(SHARP,false),UPDATE_CLIENTS)) {
            held.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(CHIP)));
            if (player instanceof ServerPlayer server) Wildlife.award(server,"spire_clipping");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }

    static final class BreakEnd extends Block {
        BreakEnd() {
            super(Properties.ofFullCopy(Blocks.OAK_PLANKS));
            registerDefaultState(defaultBlockState().setValue(FACE,Direction.UP));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) { return defaultBlockState().setValue(FACE,ctx.getClickedFace()); }
        @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
        @Override protected BlockState mirror(BlockState s,Mirror m) { return s.setValue(FACE,m.mirror(s.getValue(FACE))); }
    }

    static void structure(BlockPos base,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        if (form<3) FORMS.place(base,form,turns,(p,s)->{
            if (s.getBlock() instanceof SpireTree && s.getValue(AXIS).isHorizontal()) s=s.setValue(SHARP,true);
            put.accept(p,s);
        });
        else {
            var rotation=Rotation.values()[turns];
            for (var cell:form==3?SpireStormfall.WIND:SpireStormfall.CHARRED) {
                BlockState state=Shore.block(cell.key()).defaultBlockState();
                if (cell.axis()!=null) state=state.setValue(AXIS,cell.axis());
                else state=state.setValue(FACE,cell.face());
                put.accept(base.offset(cell.at().rotate(rotation)),state.rotate(rotation));
            }
        }
    }

    static void preview(int form,BiConsumer<BlockPos,BlockState> put) {
        var origin=switch (form) {
            case 0 -> new BlockPos(0,-5,0);
            case 1 -> new BlockPos(0,-7,0);
            case 2 -> new BlockPos(0,-8,0);
            default -> new BlockPos(-1,-2,-2);
        };
        structure(origin,form,0,put);
    }

    static boolean place(WorldGenLevel w,BlockPos base,int form,int turns,ServerPlayer player) {
        var cells=new LinkedHashMap<BlockPos,BlockState>();
        structure(base,form,turns,cells::put);
        for (var entry:cells.entrySet()) {
            var p=entry.getKey();
            if (w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || !w.ensureCanWrite(p)) return false;
            var old=w.getBlockState(p);
            if (!old.isAir() && (player!=null || !old.is(BlockTags.REPLACEABLE_BY_TREES) || old.is(BlockTags.LEAVES))) return false;
            if (player!=null && (!player.mayBuild() || !player.level().mayInteract(player,p)
                    || !player.level().getWorldBorder().isWithinBounds(p)
                    || !player.level().isUnobstructed(entry.getValue(),p,CollisionContext.empty()))) return false;
            if (p.getY()!=base.getY()) continue;
            var soil=w.getBlockState(p.below());
            if (!soil.isFaceSturdy(w,p.below(),Direction.UP)) return false;
            if (player==null && (!soil.is(BlockTags.DIRT) || !w.getBiome(p).is(HOME))) return false;
        }
        cells.forEach((p,s)->w.setBlock(p,s,UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE));
        return true;
    }

    static boolean wild(WorldGenLevel w,BlockPos p) {
        if (!w.getBiome(p).is(HOME) || !w.getBlockState(p.below()).is(BlockTags.DIRT)) return false;
        var r=w.getRandom();
        int turns=r.nextInt(4);
        if (r.nextInt(4)==0 && place(w,p,3+r.nextInt(2),turns,null)) return true;
        return place(w,p,r.nextInt(3),turns,null);
    }

    static boolean admin(ServerPlayer player,BlockPos p) {
        int turns=Math.floorMod(player.getDirection().get2DDataValue()-Direction.SOUTH.get2DDataValue(),4);
        int form=player.isShiftKeyDown()?(player.getOffhandItem().isEmpty()?3:4):player.getRandom().nextInt(3);
        return place(player.serverLevel(),p,form,turns,player);
    }
}
