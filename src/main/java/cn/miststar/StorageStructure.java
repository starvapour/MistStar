package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

// 索引只在已加载的世界内存在，不保存整机库存或固定主机坐标。
final class StorageStructure {
    private static final Map<ServerLevel,Index> worlds=new IdentityHashMap<>();
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;

    private static final class Index {
        final Map<BlockPos,StorageCore> owners=new HashMap<>();
        final Map<Long,Set<StorageStructure>> regions=new HashMap<>();
        final Set<StorageStructure> unload=new HashSet<>();
        final Set<Long> updated=new HashSet<>(),restored=new HashSet<>();
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(StorageStructure::load);
        NeoForge.EVENT_BUS.addListener(StorageStructure::unload);
        NeoForge.EVENT_BUS.addListener(StorageStructure::close);
        NeoForge.EVENT_BUS.addListener(StorageStructure::tick);
    }

    private final ServerLevel level;
    final BlockPos min;
    final int x,y,z;
    final List<StorageCore> units=new ArrayList<>();
    final List<StoragePort> ports=new ArrayList<>();
    private final List<BlockPos> blocks=new ArrayList<>();
    private final List<ChunkPos> chunks=new ArrayList<>(4);

    private StorageStructure(ServerLevel world,BlockPos min,int x,int y,int z) {
        this.level=world;
        this.min=min;
        this.x=x;
        this.y=y;
        this.z=z;
        for (int i=min.getX()>>4;i<=(min.getX()+x-1)>>4;i++)
            for (int k=min.getZ()>>4;k<=(min.getZ()+z-1)>>4;k++) chunks.add(new ChunkPos(i,k));
    }

    boolean loaded() {
        var source=level.getChunkSource();
        for (int i=0;i<chunks.size();i++) {
            var part=chunks.get(i);
            if (source.getChunkNow(part.x,part.z)==null) return false;
        }
        return true;
    }

    boolean contains(BlockPos pos) {
        int i=pos.getX()-min.getX(),j=pos.getY()-min.getY(),k=pos.getZ()-min.getZ();
        return i>=0 && i<x && j>=0 && j<y && k>=0 && k<z;
    }

    boolean matches(StorageStructure other) {
        return other!=null && min.equals(other.min) && x==other.x && y==other.y && z==other.z
                && units.equals(other.units) && ports.equals(other.ports);
    }

    static StorageCore find(Level world,BlockPos pos) {
        var index=worlds.get(world);
        var owner=index==null?null:index.owners.get(pos);
        return owner!=null && !owner.isRemoved() && owner.formed?owner:null;
    }

    static void inside(Level world,BlockPos pos,BlockPos from) {
        if (world.isClientSide) return;
        var owner=find(world,pos);
        if (owner!=null && owner.includes(from) && find(world,from)!=owner) owner.dirty=true;
    }

    static void changed(Level world,BlockPos pos) {
        if (!(world instanceof ServerLevel server)) return;
        var index=worlds.computeIfAbsent(server,s->new Index());
        var owner=index.owners.get(pos);
        if (owner!=null) owner.dirty=true;
        long key=ChunkPos.asLong(pos);
        var layouts=index.regions.get(key);
        if (layouts!=null && owner==null) for (var layout:layouts)
            if (layout.contains(pos)) layout.units.getFirst().dirty=true;
        index.updated.add(key);
    }

    private static int wall(ServerLevel world,StorageCore start,Direction direction) {
        int limit=direction.getAxis().isVertical()?14:9;
        for (int i=1;i<=limit;i++) {
            var pos=start.getBlockPos().relative(direction,i);
            if (world.isOutsideBuildHeight(pos) || !VaporCloud.loaded(world,pos)) return 0;
            var state=world.getBlockState(pos);
            if (state.isAir() || state.is(start.getBlockState().getBlock())) continue;
            return state.getBlock() instanceof Storage.Unit part && part.tier==start.tier
                    && (part.part==Storage.Part.SHELL || part.part==Storage.Part.PORT)?i:0;
        }
        return 0;
    }

    static StorageStructure scan(StorageCore start) {
        if (!(start.getLevel() instanceof ServerLevel world)) return null;
        var index=worlds.get(world);
        var previous=index==null?null:index.owners.get(start.getBlockPos());
        if (previous!=null && previous!=start && previous.isRemoved()) previous.release();
        if (index!=null && start.layout==null) {
            var layouts=index.regions.get(ChunkPos.asLong(start.getBlockPos()));
            if (layouts!=null) for (var layout:List.copyOf(layouts)) {
                var owner=layout.units.getFirst();
                if (layout.contains(start.getBlockPos()) && owner!=start && owner.dirty) owner.release();
            }
        }
        int left=wall(world,start,Direction.WEST),right=wall(world,start,Direction.EAST);
        if (left==0 || right==0 || left+right>10) return null;
        int front=wall(world,start,Direction.NORTH),back=wall(world,start,Direction.SOUTH);
        if (front==0 || back==0 || front+back>10) return null;
        int down=wall(world,start,Direction.DOWN),up=wall(world,start,Direction.UP);
        if (down==0 || up==0 || down+up>15) return null;
        var min=start.getBlockPos().offset(-left,-down,-front);
        int x=left+right+1,y=down+up+1,z=front+back+1;
        // 周期复检仍逐格查世界。成员与端口顺序未变时沿用原有坐标和列表
        var current=start.layout;
        if (current!=null && current.min.equals(min) && current.x==x && current.y==y && current.z==z) {
            if (!current.loaded()) return null;
            if (current.validate(start)) return current;
        }
        var structure=new StorageStructure(world,min,x,y,z);
        return structure.loaded() && structure.validate(start)?structure:null;
    }

    private boolean validate(StorageCore start) {
        var index=worlds.computeIfAbsent(level,s->new Index());
        var medium=FluidStack.EMPTY;
        var cursor=new BlockPos.MutableBlockPos();
        boolean checking=this==start.layout;
        int cells=0,sockets=0;
        LevelChunk chunk=null;
        for (int j=0;j<y;j++) for (int k=0;k<z;k++) for (int i=0;i<x;i++) {
            cursor.setWithOffset(min,i,j,k);
            int borders=(i==0 || i==x-1?1:0)+(j==0 || j==y-1?1:0)+(k==0 || k==z-1?1:0);
            int cx=cursor.getX()>>4,cz=cursor.getZ()>>4;
            if (chunk==null || chunk.getPos().x!=cx || chunk.getPos().z!=cz) {
                chunk=level.getChunkSource().getChunkNow(cx,cz);
                if (chunk==null) return false;
            }
            var state=chunk.getBlockState(cursor);
            if (borders==0 && state.isAir()) continue;
            if (!(state.getBlock() instanceof Storage.Unit part) || part.tier!=start.tier) return false;
            var owner=index.owners.get(cursor);
            if (owner!=null && owner!=start && owner!=start.leader) return false;
            if (borders==0) {
                if (!(chunk.getBlockEntity(cursor,LevelChunk.EntityCreationType.IMMEDIATE) instanceof StorageCore cell) || cell.isRemoved()
                        || cell.kind!=start.kind || cell.tier!=start.tier) return false;
                var sample=cell.local.fluid();
                if (!sample.isEmpty()) {
                    if (!medium.isEmpty() && !FluidStack.isSameFluidSameComponents(medium,sample)) return false;
                    medium=sample;
                }
                if (checking) {
                    if (cells>=units.size() || units.get(cells++)!=cell) return false;
                } else units.add(cell);
            } else if (borders==1 && part.part==Storage.Part.PORT) {
                if (!(chunk.getBlockEntity(cursor,LevelChunk.EntityCreationType.IMMEDIATE) instanceof StoragePort port)
                        || port.isRemoved()) return false;
                if (checking) {
                    if (sockets>=ports.size() || ports.get(sockets++)!=port) return false;
                } else ports.add(port);
            } else if (part.part!=Storage.Part.SHELL) return false;
            if (!checking) blocks.add(cursor.immutable());
        }
        return (!checking || cells==units.size() && sockets==ports.size()) && units.contains(start);
    }

    private Direction normal(BlockPos pos) {
        if (pos.getY()==min.getY()) return Direction.DOWN;
        if (pos.getY()==min.getY()+y-1) return Direction.UP;
        if (pos.getX()==min.getX()) return Direction.WEST;
        if (pos.getX()==min.getX()+x-1) return Direction.EAST;
        return pos.getZ()==min.getZ()?Direction.NORTH:Direction.SOUTH;
    }

    void form() {
        var index=worlds.get(level);
        var owner=units.getFirst();
        for (var chunk:chunks) index.regions.computeIfAbsent(chunk.toLong(),p->new HashSet<>()).add(this);
        for (var cell:units) cell.leader=owner;
        for (var port:ports) {
            port.owner=owner;
            if (port.active && (port.mode()==0 || port.tier<3 && !(port.mode()==2 && owner.kind==Storage.Kind.POWER))) {
                port.active=false;
                port.setChanged();
            }
        }
        owner.attach(this);
        for (var pos:blocks) {
            index.owners.put(pos,owner);
            var old=level.getBlockState(pos);
            var next=old.setValue(Storage.FORMED,true);
            if (old.hasProperty(Storage.NORMAL)) next=next.setValue(Storage.NORMAL,normal(pos));
            if (next!=old) level.setBlock(pos,next,FLAGS);
        }
        owner.send();
        for (var port:ports) port.refresh();
    }

    void detach() {
        var index=worlds.get(level);
        for (var chunk:chunks) {
            var linked=index.regions.get(chunk.toLong());
            if (linked!=null && linked.remove(this) && linked.isEmpty()) index.regions.remove(chunk.toLong());
        }
        for (var cell:units) cell.leader=null;
        for (var port:ports) port.owner=null;
        for (var pos:blocks) {
            index.owners.remove(pos,units.getFirst());
            if (VaporCloud.loaded(level,pos)) reset(level,pos);
        }
        for (var port:ports) if (!port.isRemoved() && VaporCloud.loaded(level,port.getBlockPos())
                && level.getBlockEntity(port.getBlockPos())==port) port.refresh();
    }

    private static void reset(ServerLevel level,BlockPos pos) {
        var old=level.getBlockState(pos);
        if (old.getBlock() instanceof Storage.Unit && old.getValue(Storage.FORMED))
            level.setBlock(pos,old.setValue(Storage.FORMED,false),FLAGS);
    }

    // 区块事件只入队，完整性检查和外观重置推迟到区块可访问时。
    private static void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel world) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        for (var section:chunk.getSections()) if (section.maybeHas(s->s.getBlock() instanceof Storage.Unit)) {
            worlds.computeIfAbsent(world,s->new Index()).restored.add(chunk.getPos().toLong());
            return;
        }
    }

    private static void unload(ChunkEvent.Unload event) {
        var index=worlds.get(event.getLevel());
        if (index==null) return;
        var parts=index.regions.get(event.getChunk().getPos().toLong());
        if (parts!=null) for (var part:parts) {
            part.units.getFirst().dirty=true;
            index.unload.add(part);
        }
    }

    private static void close(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) worlds.remove(level);
    }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var index=worlds.get(level);
        if (index==null) return;
        if (!index.unload.isEmpty()) {
            var detached=List.copyOf(index.unload);
            index.unload.clear();
            for (var part:detached) if (part.units.getFirst().layout==part) part.units.getFirst().release();
        }
        if (!index.restored.isEmpty()) {
            for (long key:index.restored) {
                var chunk=level.getChunkSource().getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key));
                if (chunk==null) continue;
                index.updated.add(key);
                for (int i=0;i<chunk.getSectionsCount();i++) {
                    var section=chunk.getSection(i);
                    if (!section.maybeHas(s->s.getBlock() instanceof Storage.Unit && s.getValue(Storage.FORMED))) continue;
                    var base=chunk.getPos().getBlockAt(0,chunk.getSectionYFromSectionIndex(i)<<4,0);
                    for (int j=0;j<16;j++) for (int k=0;k<16;k++) for (int a=0;a<16;a++) {
                        var state=section.getBlockState(a,j,k);
                        if (state.getBlock() instanceof Storage.Unit && state.getValue(Storage.FORMED)) {
                            var pos=base.offset(a,j,k);
                            if (!index.owners.containsKey(pos)) reset(level,pos);
                        }
                    }
                }
            }
            index.restored.clear();
        }
        if (index.updated.isEmpty()) return;
        var nearby=new HashSet<Long>();
        for (long key:index.updated) for (int i=-1;i<=1;i++) for (int k=-1;k<=1;k++)
            nearby.add(ChunkPos.asLong(ChunkPos.getX(key)+i,ChunkPos.getZ(key)+k));
        index.updated.clear();
        var candidates=new ArrayList<StorageCore>();
        for (long key:nearby) {
            var chunk=level.getChunkSource().getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key));
            if (chunk!=null) for (var entry:chunk.getBlockEntities().values())
                if (entry instanceof StorageCore cell && (cell.leader==null || cell.leader==cell && cell.dirty))
                    candidates.add(cell);
        }
        for (var cell:candidates) if (cell.leader==null || cell.leader==cell && cell.dirty) cell.rebuild();
    }
}
