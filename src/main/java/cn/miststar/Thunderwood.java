package cn.miststar;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.*;

final class Thunderwood extends BushBlock implements BonemealableBlock {
    static final String ID="thunderwood_tree_living",LOG=ID+"_log",LEAVES=ID+"_leaves",SEED=ID+"_split_needle";
    private static final ResourceLocation MOUNTAIN=ResourceLocation.parse("miststar:xiankong_mountain");
    private static final TreeForms FORMS=new TreeForms(ID,"lyre","candelabra","terrace");

    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG))));
        Shore.parts.put(ID+"_planks",Miststar.BLOCKS.register(ID+"_planks",()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,Crown::new));
        Shore.parts.put(SEED,Miststar.BLOCKS.register(SEED,Thunderwood::new));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    private Thunderwood() { super(Properties.ofFullCopy(Blocks.OAK_SAPLING)); }

    @Override protected com.mojang.serialization.MapCodec<? extends BushBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }

    static final BooleanProperty FORKED=BooleanProperty.create("forked");

    private static boolean upright(BlockState s) {
        return s!=null && s.is(Shore.block(LOG)) && s.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.Y;
    }

    // 仅树形生成时标记自然梢头，按树形和朝向缓存位置，叶距刷新与雷暴都不补枝
    private static final class Tips {
        static final java.util.List<java.util.Set<BlockPos>> ALL=positions();
        private static java.util.List<java.util.Set<BlockPos>> positions() {
            var all=new java.util.ArrayList<java.util.Set<BlockPos>>();
            for (int form=0;form<3;form++) {
                var shape=new HashMap<BlockPos,BlockState>();
                FORMS.place(BlockPos.ZERO,form,0,shape::put);
                for (var rot:Rotation.values()) {
                    var tips=new java.util.HashSet<BlockPos>();
                    shape.forEach((q,s)->{
                        if (s.is(Shore.block(LEAVES)) && !shape.containsKey(q.above())
                                && upright(shape.get(q.below())) && upright(shape.get(q.below(2)))) tips.add(q.rotate(rot));
                    });
                    all.add(java.util.Set.copyOf(tips));
                }
            }
            return java.util.List.copyOf(all);
        }
    }

    static void structure(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        var tips=Tips.ALL.get(form*4+turns);
        FORMS.place(p,form,turns,(q,s)->put.accept(q,
                s.is(Shore.block(LEAVES)) && tips.contains(q.subtract(p)) ? s.setValue(FORKED,true) : s));
    }

    private static boolean substrate(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.CALCITE);
    }

    @Override protected boolean mayPlaceOn(BlockState s,BlockGetter w,BlockPos p) { return substrate(s); }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
        return box(2,0,2,14,13,14);
    }

    static boolean site(LevelReader w,BlockPos p) {
        return w.getBiome(p).is(MOUNTAIN) && substrate(w.getBlockState(p.below()))
                && w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())<=p.getY()+1;
    }

    static boolean grow(WorldGenLevel w,BlockPos p,int form) {
        return grow(w,p,form,null);
    }

    static boolean grow(WorldGenLevel w,BlockPos p,int form,net.minecraft.world.entity.player.Player player) {
        if (form==0 ? !site(w,p) : !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        int first=w.getRandom().nextInt(3);
        for (int i=0;i<3;i++) if (place(w,p,(first+i)%3,player)) return true;
        return false;
    }

    private static boolean place(WorldGenLevel w,BlockPos p,int form,net.minecraft.world.entity.player.Player player) {
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(p,form,Math.floorMod(p.hashCode(),4),plan::put);
        return fit(w,p,plan,player);
    }

    static boolean fit(WorldGenLevel w,BlockPos p,LinkedHashMap<BlockPos,BlockState> plan,net.minecraft.world.entity.player.Player player) {
        boolean dead=plan.get(p).is(Shore.block(DeadThunderwood.LOG));
        // 树干和树冠须完整容纳，坡面横根只保留贴地且与主干连通的部分
        var roots=new HashMap<BlockPos,BlockState>();
        var cells=plan.entrySet().iterator();
        while (cells.hasNext()) {
            var cell=cells.next();
            var at=cell.getKey();
            if (w.isOutsideBuildHeight(at) || !w.ensureCanWrite(at) || !w.hasChunkAt(at)) return false;
            var old=w.getBlockState(at);
            if (at.equals(p) && old.is(Shore.block(SEED))) {
                if (dead) return false;
                continue;
            }
            boolean clear=old.isAir() || old.is(BlockTags.REPLACEABLE_BY_TREES) && (!dead || player==null && !old.is(BlockTags.LEAVES) && old.canBeReplaced() && old.getFluidState().isEmpty());
            if (at.getY()==p.getY() && !at.equals(p)) {
                if (clear && w.getBlockState(at.below()).isFaceSturdy(w,at.below(),Direction.UP)) roots.put(at,cell.getValue());
                cells.remove();
            } else if (!clear) return false;
        }
        var frontier=new ArrayDeque<BlockPos>();
        frontier.add(p);
        while (!frontier.isEmpty()) {
            var at=frontier.remove();
            for (var side:Direction.Plane.HORIZONTAL) {
                var next=at.relative(side);
                var root=roots.remove(next);
                if (root==null) continue;
                plan.put(next,root);
                frontier.add(next);
            }
        }
        // 自然活树与枯树只检查最终落位的枝、根和树冠，幼苗培育与调试放置沿用原规则
        if (player==null && !w.getBlockState(p).is(Shore.block(SEED))) {
            var vine=Shore.block(TramVine.ID);
            for (var at:plan.keySet())
                if (w.getBlockState(at.below()).is(vine) || w.getBlockState(at.below(2)).is(vine)) return false;
        }
        if (dead && player!=null) for (var cell:plan.entrySet())
            if (!player.level().isUnobstructed(cell.getValue(),cell.getKey(),CollisionContext.empty())) return false;
        if (player!=null && plan.keySet().stream().anyMatch(at->!player.level().mayInteract(player,at))) return false;
        plan.forEach((at,state)->w.setBlock(at,state,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        return true;
    }

    @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return site(w,p); }
    @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return r.nextFloat()<.45f; }
    @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
        if (grow(w,p,0)) NativeMeadow.treeGrown(w,p,r);
    }

    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (r.nextInt(14)==0 && w.getMaxLocalRawBrightness(p.above())>=9) performBonemeal(w,r,p,s);
    }

    private static final class Crown extends LeavesBlock {
        Crown() {
            super(Properties.ofFullCopy(Blocks.OAK_LEAVES));
            registerDefaultState(defaultBlockState().setValue(FORKED,false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(FORKED);
        }

        @Override protected BlockState updateShape(BlockState s,Direction side,BlockState adjacent,LevelAccessor w,BlockPos p,BlockPos other) {
            var state=super.updateShape(s,side,adjacent,w,p,other);
            if (side==Direction.DOWN && s.getValue(FORKED) && !upright(adjacent) && state.is(this))
                return state.setValue(FORKED,false);
            return state;
        }

        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos pos,Player p,BlockHitResult hit) {
            if (!p.getMainHandItem().isEmpty() || !s.getValue(FORKED) || s.getValue(PERSISTENT)
                    || s.getValue(DISTANCE)!=1 || !upright(w.getBlockState(pos.below()))) return InteractionResult.PASS;
            if (!p.isAlive() || p.isSpectator() || !p.mayBuild() || !w.mayInteract(p,pos)) return InteractionResult.FAIL;
            if (w instanceof ServerLevel server) {
                // 先核实当前叶格再摘去分叉，两名玩家同时操作也只出一枝
                if (w.getBlockState(pos)!=s || !w.setBlock(pos,s.setValue(FORKED,false),Block.UPDATE_ALL))
                    return InteractionResult.FAIL;
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(ThunderRation.BRANCH)));
                if (!w.dimension().equals(Transit.MOONS.get("to_ice"))) {
                    server.gameEvent(p,GameEvent.BLOCK_CHANGE,pos);
                    server.playSound(null,pos,SoundEvents.WOOD_BREAK,SoundSource.BLOCKS,.5f,1.35f);
                }
                if (!p.hasInfiniteMaterials()) Wildlife.award(p,"plucked_voltage");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }

        @Override public boolean isRandomlyTicking(BlockState s) {
            return super.isRandomlyTicking(s) || !s.getValue(PERSISTENT) && s.getValue(DISTANCE)==1;
        }

        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (super.isRandomlyTicking(s)) super.randomTick(s,w,p,r);
            else if (w.getBiome(p).is(MOUNTAIN)) {
                if (w.canSeeSky(p.above())) {
                    var weather=LocalWeather.at(w,p.above());
                    if (weather.thunder()) {
                        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,p.getX()+.5,p.getY()+1,p.getZ()+.5,5,.36,.16,.36,.04);
                        for (var dir:Direction.values()) LacquerBorer.pulse(w,p.relative(dir),weather);
                        return;
                    }
                }
                if (r.nextInt(12)==0) LacquerBorer.emerge(w,p);
            }
        }
    }
}
