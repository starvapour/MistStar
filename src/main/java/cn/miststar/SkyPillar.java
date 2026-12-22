package cn.miststar;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SkyPillar extends Feature<NoneFeatureConfiguration> {
    static final String ID="sky_pillar";
    static final ResourceLocation MOUNTAIN=ResourceLocation.fromNamespaceAndPath("miststar","tianzhu_mountain");
    static final IntegerProperty SECTION=IntegerProperty.create("section",0,4);
    static final DeferredHolder<Block, Block> STONE=Miststar.BLOCKS.register(ID,Monolith::new);
    static void register() { Miststar.FEATURES.register(ID,SkyPillar::new); }
    SkyPillar() { super(NoneFeatureConfiguration.CODEC); }

    private static final class Monolith extends Block {
        Monolith() {
            super(Properties.ofFullCopy(Blocks.OBSIDIAN).strength(-1,3600000).noLootTable().pushReaction(PushReaction.BLOCK));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(SECTION); }
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos p,Player player,BlockHitResult hit) {
            if (player instanceof ServerPlayer sp) {
                Wildlife.award(sp,"world_summit");
                String key=switch (hit.getDirection()) {
                    case NORTH -> "names";
                    case UP -> "stars";
                    default -> "front";
                };
                sp.displayClientMessage(Component.translatable("pillar.miststar."+key),true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    private static final Map<ServerLevel,Cache<Long,Optional<BlockPos>>> PEAKS=new WeakHashMap<>();
    private static synchronized Cache<Long,Optional<BlockPos>> peaks(ServerLevel level) {
        return PEAKS.computeIfAbsent(level,k->CacheBuilder.newBuilder().maximumSize(256).build());
    }

    // 只读生成器噪声，不为寻找峰顶生成或加载远处区块
    private static BlockPos sample(ServerLevel level,int x,int z,BlockPos best) {
        var source=level.getChunkSource();
        var gen=source.getGenerator();
        var state=source.randomState();
        var biomes=gen.getBiomeSource();
        if (!biomes.getNoiseBiome(x>>2,48,z>>2,state.sampler()).is(MOUNTAIN)) return best;
        int y=gen.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,state);
        if (y<110 || y+5>=level.getMaxBuildHeight() || best!=null && y<=best.getY()) return best;
        return biomes.getNoiseBiome(x>>2,y>>2,z>>2,state.sampler()).is(MOUNTAIN) ? new BlockPos(x,y,z) : best;
    }

    // 每片山地从粗网格逐级收敛至最高候选点，区块生成顺序不影响选址
    static Optional<BlockPos> peak(ServerLevel level,int rx,int rz) {
        return peaks(level).asMap().computeIfAbsent(ChunkPos.asLong(rx,rz),key->{
            int x0=rx<<9,z0=rz<<9;
            BlockPos best=null;
            for (int x=16;x<512;x+=32) for (int z=16;z<512;z+=32)
                best=sample(level,x0+x,z0+z,best);
            if (best==null) return Optional.empty();
            for (int step:new int[]{8,2,1}) {
                var center=best;
                for (int i=-3;i<=3;i++) for (int j=-3;j<=3;j++) {
                    int x=center.getX()+i*step,z=center.getZ()+j*step;
                    if (x>>9==rx && z>>9==rz) best=sample(level,x,z,best);
                }
            }
            return Optional.of(best);
        });
    }

    static boolean prominent(ServerLevel level,BlockPos p) {
        int rx=p.getX()>>9,rz=p.getZ()>>9;
        for (int x=rx-1;x<=rx+1;x++) for (int z=rz-1;z<=rz+1;z++) {
            if (x==rx && z==rz) continue;
            var other=peak(level,x,z).orElse(null);
            if (other!=null && p.closerThan(other,384) && other.compareTo(p)>0) return false;
        }
        return true;
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var w=ctx.level();
        var level=w.getLevel();
        var chunk=new ChunkPos(ctx.origin());
        var peak=peak(level,chunk.x>>5,chunk.z>>5).orElse(null);
        if (peak==null || !new ChunkPos(peak).equals(chunk) || !prominent(level,peak)) return false;
        // 复核真实雪线和基岩，避免生成在树梢、洞口或境界之外
        BlockPos base=null;
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            var col=chunk.getBlockAt(x,0,z);
            var pos=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,col);
            if (w.getBlockState(pos.below()).is(Blocks.SNOW)) pos=pos.below();
            if (pos.getY()<peak.getY()-3 || pos.getY()+5>=w.getMaxBuildHeight()
                    || base!=null && pos.getY()<=base.getY() || !w.getBiome(pos).is(MOUNTAIN)) continue;
            var bed=w.getBlockState(pos.below());
            if (!bed.is(Blocks.STONE) && !bed.is(Blocks.PACKED_ICE) && !bed.is(Blocks.SNOW_BLOCK)
                    && !bed.is(Blocks.COARSE_DIRT) && !bed.is(Blocks.GRASS_BLOCK)) continue;
            boolean clear=true;
            for (int i=0;i<5;i++) if (!w.isEmptyBlock(pos.above(i)) && !w.getBlockState(pos.above(i)).is(Blocks.SNOW)) clear=false;
            if (clear) base=pos;
        }
        if (base==null) return false;
        for (int i=0;i<5;i++) w.setBlock(base.above(i),STONE.get().defaultBlockState().setValue(SECTION,i),2);
        return true;
    }
}
