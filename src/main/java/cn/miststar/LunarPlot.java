package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;

// 建筑以地板为零点，当前区块只落笔自己负责的列
final class LunarPlot {
    private final WorldGenLevel world;
    private final BlockPos center;
    private final int west,north;
    private final String site;
    private final LunarSurveyGuard.Layout archive;
    private boolean passage;

    LunarPlot(WorldGenLevel world,ChunkPos chunk,BlockPos center,String site) {
        this.world=world;
        this.center=center;
        this.site=site;
        archive=site.equals("lightning_archive")?new LunarSurveyGuard.Layout(world.getChunk(chunk.x,chunk.z),center):null;
        west=chunk.getMinBlockX()-center.getX();
        north=chunk.getMinBlockZ()-center.getZ();
    }

    private boolean owns(int x,int z) {
        return x>=west && x<west+16 && z>=north && z<north+16;
    }

    void put(int x,int y,int z,Block block) {
        put(x,y,z,block.defaultBlockState());
    }

    void put(int x,int y,int z,BlockState state) {
        if (!owns(x,z)) return;
        var pos=center.offset(x,y,z);
        world.setBlock(pos,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        if (archive!=null) archive.record(pos,state,passage);
    }

    void passage() { passage=true; }

    void shieldIce(int x,int z) {
        if (!owns(x,z)) return;
        var top=world.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG,center.offset(x,0,z)).below();
        if (world.getBlockState(top).is(Blocks.PACKED_ICE))
            put(x,top.getY()-center.getY(),z,LunarMaterials.block("comet_ice"));
    }

    void fill(int x1,int y1,int z1,int x2,int y2,int z2,Block block) {
        fill(x1,y1,z1,x2,y2,z2,block.defaultBlockState());
    }

    void fill(int x1,int y1,int z1,int x2,int y2,int z2,BlockState state) {
        int endX=Math.min(west+15,x2),endZ=Math.min(north+15,z2);
        for (int x=Math.max(west,x1);x<=endX;x++) for (int z=Math.max(north,z1);z<=endZ;z++)
            for (int y=y1;y<=y2;y++) put(x,y,z,state);
    }

    void clear(int x1,int y1,int z1,int x2,int y2,int z2) {
        fill(x1,y1,z1,x2,y2,z2,Blocks.AIR);
    }

    void support(int x,int z,Block block) {
        if (!owns(x,z)) return;
        for (int y=-1;center.getY()+y>world.getMinBuildHeight();y--) {
            var pos=center.offset(x,y,z);
            if (world.getBlockState(pos).isFaceSturdy(world,pos,Direction.UP)) break;
            put(x,y,z,block);
        }
    }

    void cache(int x,int y,int z,Direction facing) {
        cache(x,y,z,facing,true);
    }

    void cache(int x,int y,int z,Direction facing,boolean surveyMarker) {
        if (!owns(x,z)) return;
        var pos=center.offset(x,y,z);
        put(x,y,z,Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,facing));
        if (world.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            if (surveyMarker) chest.applyComponents(DataComponentMap.EMPTY,DataComponentPatch.builder()
                    .set(DataComponents.CUSTOM_NAME,Component.translatable("atlas.miststar."+site)).build());
            chest.setLootTable(ResourceKey.create(Registries.LOOT_TABLE,Cocoon.id("chests/"+site)),
                    RandomSupport.mixStafford13(world.getSeed()^pos.asLong()^site.hashCode()));
            chest.setChanged();
        }
    }
}
