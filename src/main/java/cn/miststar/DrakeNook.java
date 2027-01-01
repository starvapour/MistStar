package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

final class DrakeNook extends Block {
    static final String ID="irrigator_drake_cliff_nook",CACHE="irrigator_drake_berry_cache",BERRY="irrigator_violet_berry";
    static final String ROOF=ID+"_roof";
    static final String[] PARTS={ID+"_foot",ID+"_shelf",ID+"_brow",ID+"_spur"};
    static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    static final BooleanProperty STOCK=BooleanProperty.create("stock");
    static final BooleanProperty BROOD=BooleanProperty.create("brood");
    static void register() {
        for (String name:PARTS) Shore.parts.put(name,Miststar.BLOCKS.register(name,()->new Block(Properties.ofFullCopy(Blocks.STONE).noOcclusion().noLootTable())));
        Shore.parts.put(ROOF,Miststar.BLOCKS.register(ROOF,()->new Block(Properties.ofFullCopy(Blocks.STONE).noOcclusion().noLootTable()) {
            @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return Block.box(0,0,0,16,6,16); }
        }));
        Shore.parts.put(CACHE,Miststar.BLOCKS.register(CACHE,DrakeNook::new));
        Wildlife.item(CACHE,()->new BlockItem(Shore.block(CACHE),new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    DrakeNook() {
        super(Properties.ofFullCopy(Blocks.HAY_BLOCK).noOcclusion().randomTicks());
        registerDefaultState(defaultBlockState().setValue(STOCK,true).setValue(BROOD,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {b.add(STOCK,BROOD);}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return box(.5,0,1,15.5,s.getValue(STOCK)?6:2,15);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos neighbour) {
        return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.mayBuild() || !w.mayInteract(player,p)) return InteractionResult.PASS;
        if (!state.getValue(STOCK)) {
            if (w instanceof ServerLevel && w.getBlockState(p)==state) {
                if (HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.drake_empty")) return InteractionResult.PASS;
                String need=!w.hasChunksAt(p.north(),p.east().above()) || !shelter(w,p) ? "message.miststar.harvest.drake_shelter"
                        : !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) ? "message.miststar.harvest.drake_rule"
                        : "message.miststar.harvest.drake_irrigation";
                HarvestAnimal.notice(player,need);
            }
            return InteractionResult.PASS;
        }
        if (w instanceof ServerLevel server && w.getBlockState(p)==state && w.setBlockAndUpdate(p,state.setValue(STOCK,false))) {
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT.duration(server)/2);
            var berries=new ItemStack(Wildlife.get(BERRY),2);
            if (!player.getInventory().add(berries)) player.drop(berries,false);
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override protected void onRemove(BlockState state,Level w,BlockPos p,BlockState next,boolean moving) {
        if (!next.is(this) && w instanceof ServerLevel world) HarvestTempo.get(world).clear(p);
        super.onRemove(state,w,p,next,moving);
    }
    static boolean shelter(LevelReader w,BlockPos p) {
        return w.getBlockState(p.above()).is(Shore.block(ROOF)) && w.getBlockState(p.east().above()).is(Shore.block(ROOF))
                && w.getBlockState(p.north()).is(Shore.block(PARTS[0]))
                && w.getBlockState(p.north().above()).is(Shore.block(PARTS[2]))
                && w.getBlockState(p.north().east()).is(Shore.block(PARTS[1]))
                && w.getBlockState(p.north().east().above()).is(Shore.block(PARTS[3]));
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (!s.getValue(BROOD) || !s.getValue(STOCK) || !w.hasChunksAt(p.offset(-2,-1,-2),p.offset(2,2,2))
                || !shelter(w,p) || !w.getBiome(p).is(ISLES)
                || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        var spot=p.east();
        if (!w.getBlockState(spot.below()).isFaceSturdy(w,spot.below(),Direction.UP) || !w.isEmptyBlock(spot)) return;
        var chick=IrrigatorDrake.TYPE.get().create(w);
        if (chick==null) return;
        chick.nurse(p);
        chick.moveTo(Vec3.atBottomCenterOf(spot));
        if (w.noCollision(chick) && w.addFreshEntity(chick)) w.setBlockAndUpdate(p,s.setValue(BROOD,false));
    }
    static boolean coast(LevelReader w,BlockPos p) {
        int sea=w.getSeaLevel()-1;
        for(var d:Direction.Plane.HORIZONTAL) for(int r=2;r<=14;r+=3) {
            var water=p.relative(d,r).atY(sea);
            if (w.hasChunkAt(water) && w.getFluidState(water).is(FluidTags.WATER) && w.isEmptyBlock(water.above())) return true;
        }
        return false;
    }
    static boolean place(WorldGenLevel w,BlockPos origin) {
        if (!w.getBiome(origin).is(ISLES)) return false;
        for(int i=0;i<10;i++) {
            var p=origin.offset(w.getRandom().nextInt(9)-4,0,w.getRandom().nextInt(9)-4);
            p=w.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,p);
            if (p.getY()<w.getSeaLevel()+2 || !w.getBiome(p).is(ISLES) || !coast(w,p)) continue;
            boolean clear=true;
            for(var q:BlockPos.betweenClosed(p,p.offset(1,1,1))) {
                if (!w.ensureCanWrite(q) || !w.isEmptyBlock(q)) {clear=false;break;}
                if (q.getY()==p.getY()) {
                    var bed=w.getBlockState(q.below());
                    if (!(bed.is(BlockTags.BASE_STONE_OVERWORLD) || bed.is(BlockTags.DIRT) || bed.is(Blocks.SANDSTONE)
                            || bed.is(Blocks.GRAVEL) || bed.is(Blocks.BASALT)) || !bed.isFaceSturdy(w,q.below(),Direction.UP)) {clear=false;break;}
                }
            }
            if (!clear) continue;
            if (BlockPos.findClosestMatch(p,9,4,q->w.hasChunkAt(q) && w.getBlockState(q).is(Shore.block(CACHE))).isPresent()) continue;
            for(int j=0;j<4;j++) w.setBlock(p.offset(j%2,j/2,0),Shore.block(PARTS[j]).defaultBlockState(),2);
            w.setBlock(p.south().above(),Shore.block(ROOF).defaultBlockState(),2);
            w.setBlock(p.south().east().above(),Shore.block(ROOF).defaultBlockState(),2);
            w.setBlock(p.south(),Shore.block(CACHE).defaultBlockState().setValue(BROOD,true),2);
            return true;
        }
        return false;
    }
}
