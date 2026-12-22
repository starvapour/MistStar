package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class NativeMeadow {
    private static final String LINE="line_leaf_grass";
    private static final String INDIGO="indigo_mat_grass";

    static final class Grass extends BushBlock {
        Grass() { super(Properties.ofFullCopy(Blocks.SHORT_GRASS)); }
        @Override protected com.mojang.serialization.MapCodec<Grass> codec() {
            return com.mojang.serialization.MapCodec.unit(this);
        }
    }

    static final class Soil extends Block {
        Soil() { super(Properties.ofFullCopy(Blocks.DIRT).randomTicks()); }
        @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
            var p=pos.offset(random.nextInt(7)-3,1,random.nextInt(7)-3);
            if (!level.hasChunkAt(p)) return;
            var plant=level.getBlockState(p);
            if (!PlanetEcology.nativeWorld(level)) {
                if (plant.getBlock() instanceof CropBlock crop && !crop.isMaxAge(plant)) plant.randomTick(level,p,random);
                return;
            }
            if (!plant.isAir()) return;
            var grass=Shore.block(LINE).defaultBlockState();
            if (!grass.canSurvive(level,p)) return;
            for (var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var neighbor=p.relative(side);
                if (level.hasChunkAt(neighbor) && neighbor.closerThan(pos.above(),4)
                        && level.getBlockState(neighbor).is(grass.getBlock())) {
                    level.setBlockAndUpdate(p,grass);
                    return;
                }
            }
        }
    }

    static boolean patch(LevelAccessor world,BlockPos origin,RandomSource rng,boolean blue,boolean wild) {
        var plant=Shore.block(blue?INDIGO:LINE).defaultBlockState();
        boolean placed=false;
        for (int i=0;i<(blue?28:52);i++) {
            int span=blue?4:7;
            var p=i==0?origin:origin.offset(rng.nextInt(span)-rng.nextInt(span),rng.nextInt(3)-1,rng.nextInt(span)-rng.nextInt(span));
            if (!wild && !world.hasChunkAt(p)) continue;
            if (!world.isEmptyBlock(p) || !plant.canSurvive(world,p)) continue;
            placed|=world.setBlock(p,plant,2);
        }
        return placed;
    }

    public static boolean fertilize(ServerLevel world,BlockPos pos,RandomSource rng) {
        if (!PlanetEcology.nativeWorld(world)) return false;
        boolean blue=world.getBiome(pos).is(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("miststar","indigo_glade"));
        patch(world,pos.above(),rng,blue && rng.nextInt(3)==0,false);
        return true;
    }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel w) || !PlanetEcology.nativeWorld(w)
                || !(event.getChunk() instanceof LevelChunk chunk) || event.isNewChunk()) return;
        // 加载回调不能请求邻区块，等本区块就绪再检查含旧草的调色板
        var server=w.getServer();
        server.tell(new TickTask(server.getTickCount()+1,()->{
            if (w.getChunkSource().getChunkNow(chunk.getPos().x,chunk.getPos().z)==chunk) migrate(w,chunk);
        }));
    }

    static void migrate(ServerLevel w,LevelChunk chunk) {
        var base=chunk.getPos().getWorldPosition();
        for (int n=0;n<chunk.getSectionsCount();n++) {
            var section=chunk.getSection(n);
            if (!section.maybeHas(s->s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS))) continue;
            for (int y=0;y<16;y++) for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
                var s=section.getBlockState(x,y,z);
                if (!s.is(Blocks.SHORT_GRASS) && !s.is(Blocks.TALL_GRASS)) continue;
                var p=base.offset(x,chunk.getSectionYFromSectionIndex(n)*16+y,z);
                boolean top=s.is(Blocks.TALL_GRASS) && s.getValue(DoublePlantBlock.HALF)==DoubleBlockHalf.UPPER;
                w.setBlock(p,top?Blocks.AIR.defaultBlockState():Shore.block(LINE).defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }
}
