package cn.miststar;

import java.util.ArrayList;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

final class AiSearch {
    private AiSearch() {}

    // 适用于选择原有枚举顺序中第一个有效对象的行为，不改变按距离或群体合计的查询
    static <T extends Entity> T first(ServerLevel world,Class<T> kind,AABB area,Predicate<T> filter) {
        var found=new ArrayList<T>();
        world.getEntities(EntityTypeTest.forClass(kind),area,filter,found,1);
        return found.isEmpty()?null:found.getFirst();
    }

    // 三轴各取区段坐标最低两位。相隔四段时共用一位也只会多查，不会漏查
    private static long bit(int x,int y,int z) {
        return 1L<<((x&3)<<4 | (y&3)<<2 | (z&3));
    }

    static boolean contains(long sections,BlockPos p) {
        return (sections&bit(p.getX()>>4,p.getY()>>4,p.getZ()>>4))!=0;
    }

    // 只排除本次搜索中调色板里没有目标的区段。调试世界、未就绪及自定义区块仍逐格检查
    static long sections(ServerLevel level,BlockPos center,int radius,int height,Predicate<BlockState> match) {
        if (level.getClass()!=ServerLevel.class || level.isDebug()) return -1L;
        int low=Math.max(0,level.getSectionIndex(center.getY()-height));
        int high=Math.min(level.getSectionsCount()-1,level.getSectionIndex(center.getY()+height));
        var source=level.getChunkSource();
        long found=0;
        for (int x=(center.getX()-radius)>>4;x<=(center.getX()+radius)>>4;x++) {
            for (int z=(center.getZ()-radius)>>4;z<=(center.getZ()+radius)>>4;z++) {
                var chunk=source.getChunkNow(x,z);
                if (chunk==null || chunk.getClass()!=LevelChunk.class) return -1L;
                for (int i=low;i<=high;i++) {
                    var section=chunk.getSection(i);
                    if (section.getClass()!=LevelChunkSection.class) return -1L;
                    if (!section.hasOnlyAir() && section.maybeHas(match))
                        found|=bit(x,level.getSectionYFromSectionIndex(i),z);
                }
            }
        }
        return found;
    }

    static BlockPos nearest(ServerLevel level,BlockPos center,int radius,int height,Block target) {
        long sections=sections(level,center,radius,height,s->s.is(target));
        if (sections==0) return null;
        // 保留原版同距离目标的先后次序
        for (var p:BlockPos.withinManhattan(center,radius,height,radius))
            if (contains(sections,p) && level.hasChunkAt(p) && level.getBlockState(p).is(target)) return p.immutable();
        return null;
    }
}
