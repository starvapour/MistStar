package cn.miststar;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// 坐标以洞口所在层为零，模板在未旋转时朝西开口，横向连续的同材质方块合用一条记录
final class UnderdeepPlan {
    static final int MAX_EXIT=24;
    record Span(BlockPos start,int length,BlockState state) {}
    record Cache(BlockPos pos,String pool,int rank,BlockState state) {}
    record Trap(BlockPos floor,String kind,BlockPos source) {}

    private static final Map<String,UnderdeepPlan> PLANS=new ConcurrentHashMap<>();
    final BlockPos entrance;
    final List<Span> spans=new ArrayList<>();
    final List<Cache> chests=new ArrayList<>();
    final List<Underdeep.Spawn> mobs=new ArrayList<>();
    final List<Underdeep.Spawn> regional=new ArrayList<>();
    final List<Trap> traps=new ArrayList<>();
    private final Map<Integer,List<Span>> rows=new HashMap<>();
    private final Map<Integer,List<Span>> strips=new HashMap<>();
    final BoundingBox bounds;

    static UnderdeepPlan of(String site) {
        return PLANS.computeIfAbsent(site,UnderdeepPlan::new);
    }

    private static BlockPos pos(JsonArray row) {
        return new BlockPos(row.get(0).getAsInt(),row.get(1).getAsInt(),row.get(2).getAsInt());
    }

    private static int row(BlockPos pos) { return pos.getY()*256+pos.getZ(); }

    // 仅人在实际廊道内才发现遗址，井外的同高天然洞和两条隧道之间的围岩不算
    boolean contains(BlockPos pos) {
        if (!bounds.isInside(pos)) return false;
        for (var span:rows.getOrDefault(row(pos),List.of())) {
            int offset=pos.getX()-span.start.getX();
            if (offset>=0 && offset<span.length) return true;
        }
        return false;
    }

    private UnderdeepPlan(String site) {
        if (!Underdeep.IDS.contains(site)) throw new IllegalArgumentException(site);
        try (var stream=UnderdeepPlan.class.getResourceAsStream("/data/miststar/underdeep/"+site+".json");
             var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            var data=JsonParser.parseReader(reader).getAsJsonObject();
            entrance=pos(data.getAsJsonArray("entrance"));
            var palette=new ArrayList<BlockState>();
            for (var entry:data.getAsJsonArray("palette"))
                palette.add(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),entry.getAsString(),false).blockState());
            int x0=0,y0=0,z0=0,x1=0,y1=0,z1=0;
            for (var entry:data.getAsJsonArray("runs")) {
                var values=entry.getAsJsonArray();
                var start=pos(values);
                var span=new Span(start,values.get(3).getAsInt(),palette.get(values.get(4).getAsInt()));
                spans.add(span);
                rows.computeIfAbsent(row(start),k->new ArrayList<>()).add(span);
                strips.computeIfAbsent(start.getZ(),k->new ArrayList<>()).add(span);
                x0=Math.min(x0,start.getX());
                x1=Math.max(x1,start.getX()+span.length-1);
                y0=Math.min(y0,start.getY());
                y1=Math.max(y1,start.getY());
                z0=Math.min(z0,start.getZ());
                z1=Math.max(z1,start.getZ());
            }
            bounds=new BoundingBox(x0,y0,z0,x1,y1,z1);
            for (var entry:data.getAsJsonArray("chests")) {
                var values=entry.getAsJsonArray();
                var at=pos(values);
                var state=rows.get(row(at)).stream().filter(s->s.start.equals(at) && s.state.is(Blocks.CHEST))
                        .findFirst().orElseThrow().state;
                chests.add(new Cache(at,values.get(3).getAsString(),values.get(4).getAsInt(),state));
            }
            for (var entry:data.getAsJsonArray("mobs")) {
                var values=entry.getAsJsonArray();
                mobs.add(new Underdeep.Spawn(pos(values),values.get(3).getAsString()));
            }
            for (var entry:data.getAsJsonArray("regional")) {
                var values=entry.getAsJsonArray();
                regional.add(new Underdeep.Spawn(pos(values),values.get(3).getAsString()));
            }
            for (var entry:data.getAsJsonArray("traps")) {
                var values=entry.getAsJsonArray();
                var source=new BlockPos(values.get(4).getAsInt(),values.get(5).getAsInt(),values.get(6).getAsInt());
                traps.add(new Trap(pos(values),values.get(3).getAsString(),source));
            }
        } catch (IOException | CommandSyntaxException ex) {
            throw new IllegalStateException("Underdeep layout "+site,ex);
        }
    }

    int reach() {
        return Math.max(Math.max(-bounds.minZ(),bounds.maxZ()),Math.max(MAX_EXIT-entrance.getX(),bounds.maxX()));
    }

    List<Span> strip(int z) { return strips.getOrDefault(z,List.of()); }

    // 油藏的最大横向半径含弯折不超过二十四格，纵向七格包含倾斜和厚度
    boolean nearOil(BlockPos oil,int exit) {
        int x=oil.getX(),y=oil.getY(),z=oil.getZ();
        if (y>=-7 && y<=12 && Math.abs(z-entrance.getZ())<=26
                && x>=entrance.getX()-exit-24 && x<entrance.getX()+24) return true;
        for (int v=Math.max(bounds.minZ(),z-24);v<=Math.min(bounds.maxZ(),z+24);v++) {
            for (var span:strip(v)) {
                var start=span.start;
                if (Math.abs(start.getY()-y)>7) continue;
                int dx=Math.max(0,Math.max(start.getX()-x,x-start.getX()-span.length+1));
                if (dx*dx+(z-v)*(z-v)<=24*24) return true;
            }
        }
        return false;
    }

    BoundingBox box(BlockPos center,Rotation turn,int exit) {
        var a=new BlockPos(Math.min(bounds.minX(),entrance.getX()-exit),bounds.minY(),bounds.minZ());
        var b=new BlockPos(bounds.maxX(),bounds.maxY(),bounds.maxZ());
        return BoundingBox.fromCorners(center.offset(a.rotate(turn)),center.offset(b.rotate(turn)));
    }
}

