package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

final class LandmarkPlan {
    record Pier(BlockPos top, Block fill) {}
    final Map<BlockPos,BlockState> blocks = new LinkedHashMap<>();
    final Map<BlockPos,Pier> piers = new LinkedHashMap<>();
    private final boolean submerged;

    LandmarkPlan(boolean submerged) { this.submerged = submerged; }

    Block block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(Cocoon.id(name)).orElseThrow(() -> new IllegalArgumentException(name));
    }

    void set(int x,int y,int z,Block b) { set(x,y,z,b.defaultBlockState()); }

    void set(int x,int y,int z,BlockState s) {
        if (submerged) {
            if (s.isAir()) s = Blocks.WATER.defaultBlockState();
            else if (s.hasProperty(BlockStateProperties.WATERLOGGED)) s = s.setValue(BlockStateProperties.WATERLOGGED,true);
        }
        blocks.put(new BlockPos(x,y,z),s);
    }

    void box(int x,int y,int z,int endX,int endY,int endZ,Block b) {
        box(x,y,z,endX,endY,endZ,b.defaultBlockState());
    }

    void box(int x,int y,int z,int endX,int endY,int endZ,BlockState s) {
        for (int i=x;i<=endX;i++) for (int j=y;j<=endY;j++) for (int k=z;k<=endZ;k++) set(i,j,k,s);
    }

    void clear(int x,int y,int z,int endX,int endY,int endZ) {
        box(x,y,z,endX,endY,endZ,Blocks.AIR);
    }

    void floor(int x,int y,int z,Block top,Block fill) {
        piers.put(new BlockPos(x,0,z),new Pier(new BlockPos(x,y,z),fill));
        set(x,y,z,top);
    }

    void door(int x,int y,int z,Block door,Direction facing) {
        var lower=door.defaultBlockState().setValue(DoorBlock.FACING,facing);
        set(x,y,z,lower);
        set(x,y+1,z,lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
    }

    void rewards(LandmarkFeature.Plot plot,Map<BlockPos,BlockState> changes,long seed) {
        var id=plot.site.name().toLowerCase(Locale.ROOT);
        if (CityLoot.limit(id)==0) return;
        var slots=rewardSlots(plot.site,changes,pos->plot.origin.offset(pos.rotate(plot.rot)));
        CityLoot.candidates(plot.w,id,seed,slots);
    }

    static List<BlockPos> rewardSlots(Landmark site,Map<BlockPos,BlockState> changes,
                                      java.util.function.UnaryOperator<BlockPos> transform) {
        var slots=new ArrayList<BlockPos>();
        if (site==Landmark.WALK) {
            // 路肩取已落地的残砖，避免在缺口与主路中间塞箱子
            for (var tile:changes.entrySet()) {
                var block=tile.getValue();
                if (block.is(Blocks.CRACKED_STONE_BRICKS) || block.is(Blocks.TUFF_BRICKS))
                    slots.add(tile.getKey().above());
            }
        } else {
            int[][] locations=switch (site) {
                case LODGE -> new int[][]{{-3,1,-4},{-4,1,2},{3,1,2}};
                case DOME -> new int[][]{{-1,1,7},{1,1,7},{-1,1,8},{1,1,8}};
                case ARCHIVE -> new int[][]{{1,-5,-7},{6,-5,-5},{0,-5,-2}};
                case TIDE -> new int[][]{{-7,-3,-3},{-4,-3,-3},{-7,-3,-1},{-4,-3,-1}};
                case SHELTER -> new int[][]{{-2,0,-3},{1,0,-4},{-1,0,-4}};
                case JADE -> new int[][]{{4,1,-9},{-4,1,-9},{4,1,-5}};
                case HIGHLAND -> new int[][]{{2,1,-3},{-2,1,-3},{2,1,1}};
                case STREAM -> new int[][]{{1,1,-2},{-2,1,-2},{-3,1,1}};
                case VOTIVE -> new int[][]{{-3,1,-2},{3,1,-2},{-3,1,2},{3,1,2}};
                case WALK -> new int[0][];
            };
            for (var row:locations) {
                var pos=transform.apply(new BlockPos(row[0],row[1],row[2]));
                if (changes.containsKey(pos) && changes.containsKey(pos.below())) slots.add(pos);
            }
        }
        return slots;
    }
}
