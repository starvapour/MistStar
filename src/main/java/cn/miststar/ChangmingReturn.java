package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

final class ChangmingReturn extends SavedData {
    private record Slot(BlockPos home,Direction facing,BossRespawn respawn,UUID body) {}
    private final LinkedHashMap<BlockPos,Slot> pending=new LinkedHashMap<>();

    static ChangmingReturn get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(new Factory<>(ChangmingReturn::new,
                (tag,provider)->load(tag),null),"miststar_changming_return");
    }
    static ChangmingReturn load(CompoundTag tag) {
        var queue=new ChangmingReturn();
        for (var entry:tag.getList("Halls",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)entry;
            var home=BlockPos.of(row.getLong("Home"));
            queue.pending.put(home,new Slot(home,Direction.from2DDataValue(row.getInt("Face")),
                    BossRespawn.load(row),row.getUUID("Previous")));
        }
        return queue;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        var halls=new ListTag();
        for (var slot:pending.values()) {
            var row=new CompoundTag();
            row.putLong("Home",slot.home.asLong());
            row.putInt("Face",slot.facing.get2DDataValue());
            slot.respawn.save(row);
            row.putUUID("Previous",slot.body);
            halls.add(row);
        }
        tag.put("Halls",halls);
        return tag;
    }
    void schedule(BlockPos home,Direction front,UUID previous,long now) {
        if (pending.putIfAbsent(home,new Slot(home,front,BossRespawn.after(now),previous))==null) setDirty();
    }
    long deadline(BlockPos home) {
        var slot=pending.get(home);
        return slot==null?0:slot.respawn.deadline();
    }

    static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel w && w.getGameTime()%20==0)
            get(w).advance(w,System.currentTimeMillis());
    }

    // 每秒轮转至多八处空位，未加载与被占用的挂点不延长原截止时间
    void advance(ServerLevel w,long now) {
        int limit=Math.min(8,pending.size());
        for (int i=0;i<limit;i++) {
            var slot=pending.pollFirstEntry().getValue();
            if (slot.respawn.waitForExit()) {
                var home=slot.home;
                if (w.getNearestPlayer(home.getX()+.5,home.getY(),home.getZ()+.5,96,false)==null) {
                    slot=new Slot(home,slot.facing,BossRespawn.READY,slot.body);
                    setDirty();
                }
            } else if (now>=slot.respawn.deadline() && !w.players().isEmpty() && fill(w,slot)) {
                setDirty();
                continue;
            }
            pending.put(slot.home,slot);
        }
    }

    private static boolean fill(ServerLevel w,Slot slot) {
        var home=slot.home;
        if (BossDebug.changming(w,home)!=null) return false;
        if (!w.getWorldBorder().isWithinBounds(home) || !w.hasChunkAt(home) || !w.isPositionEntityTicking(home)
                || !w.hasChunksAt(home.offset(-1,0,-1),home.offset(1,2,1))) return false;
        if (w.getEntity(slot.body) instanceof Changming old && old.isAlive() && home.equals(old.hall())) return true;
        if (!w.getEntitiesOfClass(Changming.class,new AABB(home).inflate(8),a->a.isAlive() && home.equals(a.hall())).isEmpty()) return true;
        if (w.getNearestPlayer(home.getX()+.5,home.getY(),home.getZ()+.5,96,false)==null) return false;
        if (!w.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(home).expandTowards(0,2,0),
                e->e.isAlive() && !e.isSpectator()).isEmpty()) return false;
        return Changming.spawn(w,home,Rotation.values()[slot.facing.get2DDataValue()]);
    }
}
