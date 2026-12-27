package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid="miststar")
final class LunarDetails {
    static final int WELL_DEPTH=12;
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;

    static boolean place(WorldGenLevel w,ChunkPos chunk,String moon,RandomSource random) {
        var terrain=w.getLevel().getChunkSource().randomState();
        return switch (moon) {
            case "qingshang" -> wells(w,chunk,nearestVent(terrain,chunk));
            case "shuanglin" -> lens(w,chunk,terrain);
            default -> false;
        };
    }

    // 井位与单元边界之间留有整块余量，跨界区块不可能同时包含两座井
    static BlockPos nearestVent(RandomState terrain,ChunkPos chunk) {
        if (!(terrain.sampler().continentalness() instanceof LunarDensity)) return null;
        int spacing=LunarDensity.VENT_SPACING;
        return LunarDensity.vent(terrain,Math.floorDiv(chunk.getMiddleBlockX(),spacing),Math.floorDiv(chunk.getMiddleBlockZ(),spacing));
    }

    static boolean mouth(BlockPos center,int dx,int dz) {
        if (dx==0 && dz==0) return true;
        if (dx*dx+dz*dz!=4) return false;
        int bit=dx<0?0:dx>0?1:dz<0?2:3;
        return (RandomSupport.mixStafford13(center.asLong())&(1L<<bit))!=0;
    }

    // 建筑预留按整个区块跳过，井沿只要有一角占用预留区就放弃整座井
    private static boolean reserved(WorldGenLevel w,BlockPos center) {
        var hub=LunarSurface.landmark(w.getLevel(),center.getX(),center.getZ());
        for (int x=(center.getX()-4)>>4;x<=(center.getX()+4)>>4;x++) {
            for (int z=(center.getZ()-4)>>4;z<=(center.getZ()+4)>>4;z++) {
                var check=new ChunkPos(x,z);
                var remote=LunarSurface.outpost(w.getLevel(),Math.floorDiv(x,16),Math.floorDiv(z,16));
                if (LunarSurface.intersects(check,hub,36) || LunarSurface.intersects(check,remote,16)) return true;
            }
        }
        return false;
    }

    private static boolean wells(WorldGenLevel w,ChunkPos chunk,BlockPos center) {
        if (!LunarSurface.intersects(chunk,center,4) || reserved(w,center)) return false;
        var rock=MoonRocks.block("qingshang_moon_rock");
        boolean placed=false;
        for (int dx=-4;dx<=4;dx++) for (int dz=-4;dz<=4;dz++) {
            int r2=dx*dx+dz*dz;
            if (r2>16) continue;
            var p=center.offset(dx,0,dz);
            if (!chunk.equals(new ChunkPos(p)) || !w.isEmptyBlock(p.above())) continue;
            boolean pipe=mouth(center,dx,dz);
            // 先确认整根柱均为天然岩石，再放入带防坠副栅的旧井筒
            boolean solid=true;
            for (int i=0;i<=(pipe?WELL_DEPTH:0);i++) {
                var state=w.getBlockState(p.below(i));
                if (!state.is(rock) && !state.is(Blocks.TUFF)) {
                    solid=false;
                    break;
                }
            }
            if (!solid) continue;
            if (pipe) {
                for (int i=0;i<=WELL_DEPTH;i++) {
                    Block block=switch (i) {
                        case 0,3 -> Blocks.WAXED_EXPOSED_COPPER_GRATE;
                        case WELL_DEPTH -> Blocks.PURPLE_STAINED_GLASS;
                        default -> Blocks.CAVE_AIR;
                    };
                    w.setBlock(p.below(i),block.defaultBlockState(),FLAGS);
                }
            } else {
                Block collar=LunarMaterials.block("vent_tuff");
                w.setBlock(p,collar.defaultBlockState(),FLAGS);
            }
            placed=true;
        }
        return placed;
    }

    // 一片冰腔的各分片共用位置、轴向和埋深，短侧腔偏到主腔的一端
    private static boolean lens(WorldGenLevel w,ChunkPos chunk,RandomState terrain) {
        int cx=Math.floorDiv(chunk.x,6),cz=Math.floorDiv(chunk.z,6);
        long bits=RandomSupport.mixStafford13(w.getSeed()^ChunkPos.asLong(cx,cz)^0x25ba353eL);
        int x=cx*96+36+(int)(bits&255)%25,z=cz*96+36+(int)((bits>>>8)&255)%25;
        if (Math.abs(x-chunk.getMiddleBlockX())>32 || Math.abs(z-chunk.getMiddleBlockZ())>32) return false;
        double angle=(bits>>>16&255)*Math.PI/128;
        double c=Math.cos(angle),s=Math.sin(angle);
        int a=9+(int)(bits>>>24&7),b=5+(int)(bits>>>27&3);
        double depth=2.5+(bits>>>29&7)*.25;
        int axis=LunarDensity.ground(terrain,x,z)-12-(int)(bits>>>32&1);
        boolean placed=false;
        var pos=new BlockPos.MutableBlockPos();
        for (int wx=chunk.getMinBlockX();wx<=chunk.getMaxBlockX();wx++) {
            for (int wz=chunk.getMinBlockZ();wz<=chunk.getMaxBlockZ();wz++) {
                double u=(wx-x)*c+(wz-z)*s,v=(wz-z)*c-(wx-x)*s;
                double main=1-u*u/(a*a)-v*v/(b*b);
                double branch=1-(u-a*.85)*(u-a*.85)/36-(v-b*.58)*(v-b*.58)/12;
                double thickness=Math.max(main,.46*branch);
                if (thickness<=0) continue;
                int half=(int)Math.round(depth*Math.sqrt(thickness));
                if (half==0) continue;
                int ground=LunarDensity.ground(terrain,wx,wz);
                int ceiling=axis+half-1,bed=axis-half;
                if (ground-ceiling<7) continue;
                // 陨坑削低邻柱时保留整面冰壁，不向坑外开口
                boolean sealed=true;
                for (var side:Direction.Plane.HORIZONTAL) {
                    if (LunarDensity.ground(terrain,wx+side.getStepX(),wz+side.getStepZ())<ceiling+2) sealed=false;
                }
                if (!sealed) continue;
                for (int y=ground;y>=bed-2;y--) {
                    var state=w.getBlockState(pos.set(wx,y,wz));
                    if (!ice(state)) {
                        sealed=false;
                        break;
                    }
                }
                if (!sealed) continue;
                for (int y=bed;y<=ceiling;y++) w.setBlock(pos.set(wx,y,wz),Blocks.CAVE_AIR.defaultBlockState(),FLAGS);
                placed=true;
            }
        }
        return placed;
    }

    static boolean ice(BlockState state) {
        return state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE) || state.is(LunarMaterials.block("comet_ice"));
    }

    record Well(BlockPos center,boolean tower) implements CustomPacketPayload {
        static final Type<Well> TYPE=MiststarPayloads.type("lunar_well");
        @Override public Type<Well> type() { return TYPE; }
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Well.TYPE,StreamCodec.composite(BlockPos.STREAM_CODEC,Well::center,
                ByteBufCodecs.BOOL,Well::tower,Well::new),(packet,ctx)->LunarPlumes.receive(packet.center(),packet.tower()));
    }

    // 只向已收到井心区块的观察者传送天然井位，客户端不必扫描地形或获取种子
    @SubscribeEvent public static void sent(ChunkWatchEvent.Sent event) {
        if (event.getLevel().dimension()!=Transit.MOONS.get("to_storm")) return;
        LunarSurface.sendVents(event);
        var center=nearestVent(event.getLevel().getChunkSource().randomState(),event.getPos());
        if (center==null || !event.getPos().equals(new ChunkPos(center))) return;
        if (event.getChunk().getBlockState(center.below(WELL_DEPTH)).is(Blocks.PURPLE_STAINED_GLASS))
            PacketDistributor.sendToPlayer(event.getPlayer(),new Well(center,false));
    }
}
