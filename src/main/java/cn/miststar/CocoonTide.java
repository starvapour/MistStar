package cn.miststar;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// 用服务器时刻驱动整座岛的光幕，多人相继上钩时依次播放
final class CocoonTide extends SavedData {
    static final int LENGTH=140;
    static final String[] SCENES={"tianshuo","cloud_valley","station","web","gate_450","gate_000",
            "scope","attractor","black_mountain","refuge","starlock","pulsar_roots","stellar_countdown","quiet_flyby","canopy_passage","spore_palette","fast_lane","spindle_bloom","fourth_dream","photon_rings","subsea_prism","silent_positions","terminal_cosmos","watermoon_orbit"};
    static String name(int scene) { return "sky.miststar."+SCENES[scene]; }

    static int visible(int day) { return ((day+200)/6000)%SCENES.length; }

    record Wave(long start,int from,int target,int count) implements CustomPacketPayload {
        static final Type<Wave> TYPE = MiststarPayloads.type("cocoon_tide");
        @Override public Type<Wave> type() { return TYPE; }

        boolean active(long now) { return count>0 && now<start+(long)LENGTH*count; }
        int day(long now,long sun) {
            int period=SCENES.length*6000;
            if (from<0) return Math.floorMod(sun,period);
            long elapsed=Math.max(0,now-start);
            if (active(now)) {
                // 保留自然交叠的两幅画面及混合比例，直到光幕完全覆盖天空
                if (elapsed<LENGTH/2) return from;
                long step=(elapsed-LENGTH/2)/LENGTH;
                return Math.floorMod(target+step,SCENES.length)*6000;
            }
            return Math.floorMod((target+(long)count-1)*6000+elapsed-(long)LENGTH*count,period);
        }
        Wave catchNext(long now,long sun) {
            if (active(now)) return new Wave(start,from,target,count+1);
            int day=day(now,sun);
            return new Wave(now,day,(visible(day)+1)%SCENES.length,1);
        }
        static Wave load(CompoundTag tag) {
            long start=tag.getLong("Start");
            int count=tag.getInt("Count");
            if (tag.contains("From")) return new Wave(start,tag.getInt("From"),tag.getInt("Target"),count);
            int sky=tag.getInt("Sky");
            return new Wave(start,sky*6000,sky+1,count);
        }
        float progress(long now,float partial) {
            return active(now)?(Math.max(0,now-start)%LENGTH+partial)/LENGTH:0;
        }
    }
    private static final Wave EMPTY=new Wave(0,-1,0,0);
    static Wave view=EMPTY;
    private Wave wave=EMPTY;
    private static final Factory<CocoonTide> FACTORY=new Factory<>(CocoonTide::new,(tag,lookup)->{
        var state=new CocoonTide();
        state.wave=Wave.load(tag);
        return state;
    },null);
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        tag.putLong("Start",wave.start);
        tag.putInt("From",wave.from);
        tag.putInt("Target",wave.target);
        tag.putInt("Count",wave.count);
        return tag;
    }
    static CocoonTide get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(FACTORY,"miststar_cocoon_tide");
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Wave.TYPE,StreamCodec.ofMember(
                (s,b)->{ b.writeLong(s.start); b.writeVarInt(s.from); b.writeVarInt(s.target); b.writeVarInt(s.count); },
                b->new Wave(b.readLong(),b.readVarInt(),b.readVarInt(),b.readVarInt())),
                (s,ctx)->view=s);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e)->sync(e));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->sync(e));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e)->sync(e));
    }
    private static void sync(PlayerEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && p.level().dimension()==Cocoon.KEY)
            PacketDistributor.sendToPlayer(p, get(p.serverLevel()).wave);
    }
    String current(ServerLevel level) {
        int day=wave.day(level.getGameTime(),level.getDayTime());
        // 自然渐变过半时切换扫描名称
        return name(visible(day));
    }
    static int select(ServerPlayer player,int scene) {
        var level=player.serverLevel();
        if (level.dimension()!=Cocoon.KEY) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar.sky_unavailable"),true);
            return 0;
        }
        var state=get(level);
        long now=level.getGameTime();
        int day=state.wave.day(now,level.getDayTime());
        state.show(level,new Wave(now,day,scene,1));
        return 1;
    }
    static void surge(ServerLevel level) {
        var state=get(level);
        state.show(level,state.wave.catchNext(level.getGameTime(),level.getDayTime()));
    }
    Wave wave() { return wave; }
    void show(ServerLevel level,Wave next) {
        wave=next;
        setDirty();
        PacketDistributor.sendToPlayersInDimension(level,wave);
    }
}
