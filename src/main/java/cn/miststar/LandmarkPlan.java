package cn.miststar;

import java.util.*;
import java.util.function.UnaryOperator;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.RandomSupport;

import static net.minecraft.core.Direction.*;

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

    record ChestSpot(BlockPos pos,BlockPos front) {
        ChestSpot(int x,int y,int z,Direction face) {
            this(new BlockPos(x,y,z),new BlockPos(x+face.getStepX(),y,z+face.getStepZ()));
        }

        Direction facing() {
            return Direction.fromDelta(front.getX()-pos.getX(),0,front.getZ()-pos.getZ());
        }
    }

    // 坐标与取物侧一起随建筑旋转。不给床、扶梯、机关、住户和门口的必经路线留箱位。
    private static List<ChestSpot> rooms(Landmark site) {
        return switch (site) {
            // 木料阁楼、火塘旁、工作台边
            case LODGE -> List.of(new ChestSpot(-1,5,-4,EAST),new ChestSpot(-4,1,2,EAST),
                    new ChestSpot(3,1,2,WEST),new ChestSpot(-3,1,-4,SOUTH));
            // 门外两侧交错摆放，室内保留空厅、石盖与丝足的倒挂点
            case DOME -> List.of(new ChestSpot(-1,1,7,SOUTH),new ChestSpot(1,1,7,SOUTH),
                    new ChestSpot(-2,1,8,EAST),new ChestSpot(2,1,8,WEST));
            // 池室两侧、书架北端、南侧两条尽头，中央过道和书架上的封扣保持畅通
            case ARCHIVE -> List.of(new ChestSpot(-5,-5,0,NORTH),new ChestSpot(-2,-5,-3,SOUTH),
                    new ChestSpot(1,-5,-7,SOUTH),new ChestSpot(6,-5,-5,WEST),
                    new ChestSpot(0,-5,2,NORTH),new ChestSpot(6,-5,2,NORTH));
            // 海床仓库沿两排货架摆放，另在网塘外侧放一只渔具箱
            case TIDE -> List.of(new ChestSpot(-7,-3,-3,EAST),new ChestSpot(-4,-3,-3,WEST),
                    new ChestSpot(-7,-3,-1,EAST),new ChestSpot(-4,-3,-1,WEST),new ChestSpot(6,1,2,SOUTH));
            case SHELTER -> List.of(new ChestSpot(-2,0,-3,EAST),new ChestSpot(1,0,-4,WEST));
            // 洞室外圈，不挤占泉池、石桌与曲折的进洞路线
            case JADE -> List.of(new ChestSpot(4,1,-9,WEST),new ChestSpot(-4,1,-9,EAST),
                    new ChestSpot(5,1,-5,WEST),new ChestSpot(-3,1,-3,EAST));
            case HIGHLAND -> List.of(new ChestSpot(2,1,-3,WEST),new ChestSpot(-2,1,1,EAST),
                    new ChestSpot(-3,6,1,EAST));
            case STREAM -> List.of(new ChestSpot(1,1,-2,SOUTH),new ChestSpot(-3,1,1,EAST),
                    new ChestSpot(-2,1,-2,SOUTH));
            case VOTIVE -> List.of(new ChestSpot(-3,1,-2,EAST),new ChestSpot(3,1,-2,WEST),
                    new ChestSpot(-3,1,2,EAST),new ChestSpot(3,1,2,WEST));
            case WALK -> List.of();
        };
    }

    private static boolean clear(BlockState state) {
        return state!=null && (state.isAir() || state.is(Blocks.WATER));
    }

    private static boolean free(Map<BlockPos,BlockState> changes,BlockPos p) {
        return clear(changes.get(p)) && clear(changes.get(p.above())) && changes.containsKey(p.below());
    }

    static List<ChestSpot> chestSpots(Landmark site,Map<BlockPos,BlockState> changes,UnaryOperator<BlockPos> transform) {
        var spots=new ArrayList<ChestSpot>();
        if (site!=Landmark.WALK) {
            for (var room:rooms(site)) {
                var pos=transform.apply(room.pos);
                var front=transform.apply(room.front);
                if (free(changes,pos) && free(changes,front)) spots.add(new ChestSpot(pos,front));
            }
            return spots;
        }
        // 曲道逐格贴地，不能套用原图高度。只取同一横排已铺好的路肩和中线，拒绝断口和朝墙位置。
        var dx=transform.apply(BlockPos.ZERO.east()).subtract(transform.apply(BlockPos.ZERO));
        var offsets=List.of(dx,dx.multiply(-1));
        for (var tile:changes.entrySet()) {
            var block=tile.getValue();
            if (!block.is(Blocks.CRACKED_STONE_BRICKS) && !block.is(Blocks.TUFF_BRICKS)) continue;
            var base=tile.getKey();
            for (var offset:offsets) {
                var lane=base.offset(offset);
                if (!middle(changes.get(lane))) lane=lane.below();
                if (!middle(changes.get(lane))) continue;
                spots.add(new ChestSpot(base.above(),lane.above()));
                break;
            }
        }
        return spots;
    }

    private static boolean middle(BlockState state) {
        return state!=null && (state.is(Blocks.STONE_BRICKS) || state.is(Blocks.POLISHED_TUFF));
    }

    void rewards(LandmarkFeature.Plot plot,Map<BlockPos,BlockState> changes,long seed) {
        rewards(plot.w,plot.site,changes,pos->plot.origin.offset(pos.rotate(plot.rot)),seed);
    }

    static void rewards(WorldGenLevel w,Landmark site,Map<BlockPos,BlockState> changes,
                        UnaryOperator<BlockPos> transform,long seed) {
        var id=site.name().toLowerCase(Locale.ROOT);
        int limit=CityLoot.limit(id);
        if (limit==0) return;
        var spots=chestSpots(site,changes,transform);
        Collections.shuffle(spots,new Random(RandomSupport.mixStafford13(seed)));
        var chosen=new ArrayList<BlockPos>();
        for (var spot:spots) {
            // 祭台两翼与石路上的箱子分开放，不能靠箱子排成一堵墙。
            if ((site==Landmark.WALK || site==Landmark.VOTIVE)
                    && chosen.stream().anyMatch(p->p.distManhattan(spot.pos)<5)) continue;
            // 先从蓝图扣除一次机会。概率落空、箱子已在、现场被挡都不换点重抽。
            chosen.add(spot.pos);
            var front=spot.front;
            if (clear(w.getBlockState(front)) && clear(w.getBlockState(front.above()))
                    && w.getBlockState(front.below()).isFaceSturdy(w,front.below(),UP))
                CityLoot.place(w,spot.pos,id,1,false,seed,spot.facing());
            if (chosen.size()>=limit) break;
        }
    }

    static List<BlockPos> rewardSlots(Landmark site,Map<BlockPos,BlockState> changes,
                                      UnaryOperator<BlockPos> transform) {
        return chestSpots(site,changes,transform).stream().map(ChestSpot::pos).toList();
    }
}
