package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

// 保存上次亮相的外观和下一世的时间。自然化身随空间架卸载，不在区块中再存一个副本。
final class XinglanHome extends SavedData {
    private static final BlockPos[] PLACES={new BlockPos(0,67,3),new BlockPos(3,67,0),new BlockPos(3,67,3),
            new BlockPos(-3,67,0),new BlockPos(0,67,-3),new BlockPos(4,67,5)};
    private BossRespawn respawn=BossRespawn.READY;
    private int skin=-1;
    private Xinglan current;
    private boolean vacant=true;
    static XinglanHome get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(new Factory<>(XinglanHome::new,
                (tag,provider)->load(tag),null),"miststar_xinglan");
    }
    static XinglanHome load(CompoundTag tag) {
        var home=new XinglanHome();
        home.respawn=BossRespawn.load(tag);
        int appearance=tag.getInt("Skin");
        if (tag.contains("Skin") && appearance>=0 && appearance<Xinglan.SKINS) home.skin=appearance;
        return home;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        respawn.save(tag);
        tag.putInt("Skin",skin);
        return tag;
    }
    long deadline() { return respawn.deadline(); }
    Xinglan current() { return current; }
    void defeated(Xinglan actor) {
        if (actor!=current) return;
        respawn=BossRespawn.after(System.currentTimeMillis());
        skin=-1;
        current=null;
        setDirty();
    }
    static void tick(ServerLevel w) {
        var home=get(w);
        if (home.vacant || home.respawn.waitForExit() || w.players().isEmpty() || w.getGameTime()%10==0)
            home.advance(w,System.currentTimeMillis());
    }
    static BlockPos place(ServerLevel w) {
        for (var p:PLACES) {
            if (!w.hasChunkAt(p) || !w.isPositionEntityTicking(p) || !w.getWorldBorder().isWithinBounds(p)
                    || !w.getBlockState(p.below()).is(Cocoon.ROCK.get()) || !w.isEmptyBlock(p) || !w.isEmptyBlock(p.above())) continue;
            if (w.getEntitiesOfClass(LivingEntity.class,new AABB(p).expandTowards(0,1,0),
                    e->e.isAlive() && !e.isSpectator()).isEmpty()) return p;
        }
        return null;
    }
    private static boolean nearby(net.minecraft.server.level.ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.distanceToSqr(.5,67,.5)<64*64;
    }

    void advance(ServerLevel w,long now) {
        if (w.dimension()!=Cocoon.KEY) return;
        if (w.players().isEmpty()) vacant=true;
        if (respawn.waitForExit()) {
            if (w.players().stream().noneMatch(XinglanHome::nearby)) {
                respawn=BossRespawn.READY;
                setDirty();
            }
            return;
        }
        if (w.players().isEmpty()) return;
        // 新一拨访客只换一次装。不要重建尚未卸载的化身、重放出场或改变复生时刻。
        if (vacant) {
            vacant=false;
            if (skin>=0 && deadline()==0) {
                skin=1-skin;
                if (current!=null && current.isAlive()) current.outfit(skin);
                setDirty();
            }
        }
        if (now<deadline() || BossDebug.xinglan(w)!=null || current!=null && !current.isRemoved()) return;
        if (w.players().stream().noneMatch(XinglanHome::nearby)) return;
        var feet=place(w);
        if (feet==null) return;
        var actor=Xinglan.TYPE.get().create(w);
        if (actor==null) return;
        int look=skin<0?w.random.nextInt(Xinglan.SKINS):skin;
        actor.appear(feet,look);
        if (!w.addFreshEntity(actor)) return;
        current=actor;
        skin=look;
        respawn=BossRespawn.READY;
        setDirty();
    }
}
