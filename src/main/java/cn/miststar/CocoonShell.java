package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// 只缓存实际与空气接触的晶面，区块边界待两侧数据齐备再判定
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class CocoonShell {
    private static final Map<ChunkPos,List<Face>> faces=new HashMap<>();
    private static final Set<ChunkPos> dirty=new HashSet<>();
    private static final Direction[] directions=Direction.values();

    private record Face(int x,int y,int z,Direction normal) {
        void emit(BufferBuilder b,Vec3 eye) {
            float u=(float)(x-eye.x),v=(float)(y-eye.y),w=(float)(z-eye.z);
            switch (normal.getAxis()) {
                case X -> {
                    u+=normal==Direction.EAST?1:0;
                    b.addVertex(u,v,w);
                    b.addVertex(u,v+1,w);
                    b.addVertex(u,v+1,w+1);
                    b.addVertex(u,v,w+1);
                }
                case Y -> {
                    v+=normal==Direction.UP?1:0;
                    b.addVertex(u,v,w);
                    b.addVertex(u+1,v,w);
                    b.addVertex(u+1,v,w+1);
                    b.addVertex(u,v,w+1);
                }
                case Z -> {
                    w+=normal==Direction.SOUTH?1:0;
                    b.addVertex(u,v,w);
                    b.addVertex(u+1,v,w);
                    b.addVertex(u+1,v+1,w);
                    b.addVertex(u,v+1,w);
                }
            }
        }
    }

    public static void changed(ClientLevel level,BlockPos p) {
        if (level.dimension()!=Cocoon.KEY) return;
        var c=new ChunkPos(p);
        dirty.add(c);
        int x=p.getX()&15,z=p.getZ()&15;
        if (x==0 || x==15) dirty.add(new ChunkPos(c.x+(x==0?-1:1),c.z));
        if (z==0 || z==15) dirty.add(new ChunkPos(c.x,c.z+(z==0?-1:1)));
    }
    private static void border(ChunkEvent event) {
        if (!(event.getLevel() instanceof ClientLevel level) || level.dimension()!=Cocoon.KEY) return;
        var c=event.getChunk().getPos();
        dirty.add(c);
        for (var d:Direction.Plane.HORIZONTAL) dirty.add(new ChunkPos(c.x+d.getStepX(),c.z+d.getStepZ()));
    }
    @SubscribeEvent public static void load(ChunkEvent.Load e) { border(e); }
    @SubscribeEvent public static void unload(ChunkEvent.Unload e) { border(e); }
    @SubscribeEvent public static void clear(LevelEvent.Unload e) {
        if (e.getLevel() instanceof ClientLevel) {
            faces.clear();
            dirty.clear();
        }
    }

    private static void rebuild(ClientLevel level,ChunkPos c) {
        faces.remove(c);
        LevelChunk chunk=level.getChunkSource().getChunkNow(c.x,c.z);
        if (chunk==null) return;
        var rock=Cocoon.ROCK.get();
        var p=new BlockPos.MutableBlockPos();
        var list=new ArrayList<Face>();
        for (int i=0;i<chunk.getSectionsCount();i++) {
            var section=chunk.getSection(i);
            if (!section.maybeHas(state->state.is(rock))) continue;
            int bottom=chunk.getSectionYFromSectionIndex(i)*16;
            for (int y=0;y<16;y++) for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                if (!section.getBlockState(x,y,z).is(rock)) continue;
                int wx=c.getMinBlockX()+x,wy=bottom+y,wz=c.getMinBlockZ()+z;
                for (var d:directions) {
                    int nx=x+d.getStepX(),ny=y+d.getStepY(),nz=z+d.getStepZ();
                    if ((nx|ny|nz)>>>4==0) {
                        if (!section.getBlockState(nx,ny,nz).isAir()) continue;
                    } else {
                        p.set(c.getMinBlockX()+nx,bottom+ny,c.getMinBlockZ()+nz);
                        if (level.isOutsideBuildHeight(p) || !level.hasChunkAt(p) || !level.isEmptyBlock(p)) continue;
                    }
                    list.add(new Face(wx,wy,wz,d));
                }
            }
        }
        if (!list.isEmpty()) faces.put(c,list);
    }

    static void draw(ClientLevel level,Vec3 eye) {
        for (var c:dirty) rebuild(level,c);
        dirty.clear();
        if (faces.isEmpty()) return;
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        for (var group:faces.values()) for (var f:group) f.emit(b,eye);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
