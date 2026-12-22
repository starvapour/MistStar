package cn.miststar;

import static cn.miststar.weather.WeatherKind.DAWN_FOG;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

final class DawnFog {
    static float time(long dayTime) {
        int elapsed=Math.floorMod(dayTime+3000,24000);
        return Mth.clamp(Math.min(elapsed/2000f,(9000-elapsed)/4800f),0f,1f);
    }

    // Allow the tree's own branches overhead while still sheltering observers below roofs
    static boolean exposed(ServerLevel w,BlockPos p) {
        int top=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ());
        if (top-p.getY()>16) return false;
        if (top<=p.getY()) return true;
        var q=p.mutable();
        var log=Shore.block(DawnMist.LOG);
        for (int y=p.getY();y<top;y++) {
            var s=w.getBlockState(q.setY(y));
            if (!s.is(log) && !s.is(BlockTags.LEAVES) && (s.blocksMotion() || !s.getFluidState().isEmpty())) return false;
        }
        return true;
    }

    // The top of a living trunk sits below its natural crown on the leafless heightmap
    private static float tree(LevelChunk chunk,BlockPos.MutableBlockPos q,int x,int z,int y,Block log,Block leaf) {
        int tip=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        if (tip<y-3 || tip>y+17 || !chunk.getBlockState(q.set(x,tip,z)).is(log)) return 0;
        var crown=chunk.getBlockState(q.setY(tip+1));
        if (!crown.is(leaf) || crown.getValue(LeavesBlock.PERSISTENT)) return 0;
        int base=tip;
        while (base>tip-15) {
            var s=chunk.getBlockState(q.setY(base));
            if (!s.is(log) || s.getValue(RotatedPillarBlock.AXIS)!=Direction.Axis.Y) break;
            base--;
        }
        if (tip-base<8 || !chunk.getBlockState(q.setY(base)).is(BlockTags.DIRT) || y<base-2) return 0;
        int top=tip+1;
        while (top<tip+6 && chunk.getBlockState(q.setY(top+1)).is(leaf)) top++;
        return Mth.clamp((top+1-y)/4f,0f,1f);
    }

    static float strength(ServerLevel w,BlockPos p) {
        float peak=time(w.getDayTime())*DAWN_FOG.strength();
        if (peak==0 || !exposed(w,p)) return 0;
        int r=DAWN_FOG.radius.get(),px=p.getX(),py=p.getY(),pz=p.getZ();
        var log=Shore.block(DawnMist.LOG);
        var leaf=Shore.block(DawnMist.LEAVES);
        var q=new BlockPos.MutableBlockPos();
        float density=0;
        // Skip unloaded chunks and whole sections without trunks, then sample only one tip per column
        for (int cx=(px-r)>>4;cx<=(px+r)>>4;cx++)
            for (int cz=(pz-r)>>4;cz<=(pz+r)>>4;cz++) {
                var chunk=w.getChunkSource().getChunkNow(cx,cz);
                if (chunk==null) continue;
                boolean possible=false;
                for (int sy=(py-3)>>4;sy<=(py+17)>>4;sy++) {
                    if (w.isOutsideBuildHeight(sy<<4)) continue;
                    if (chunk.getSection(w.getSectionIndexFromSectionY(sy)).maybeHas(s->s.is(log))) {
                        possible=true;
                        break;
                    }
                }
                if (!possible) continue;
                for (int x=Math.max(px-r,cx<<4);x<=Math.min(px+r,(cx<<4)+15);x++)
                    for (int z=Math.max(pz-r,cz<<4);z<=Math.min(pz+r,(cz<<4)+15);z++) {
                        int d2=(x-px)*(x-px)+(z-pz)*(z-pz);
                        if (d2>=r*r) continue;
                        float height=tree(chunk,q,x,z,py,log,leaf);
                        density+=.36f*height*Math.min(1f,2f*(1-d2/(float)(r*r)));
                        if (density>=1) return peak;
                    }
            }
        return density*peak;
    }
}
