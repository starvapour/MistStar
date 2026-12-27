package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

final class LunarJournal {
    record Region(String biome,List<String> samples) {
        String key() { return "surface_"+biome; }
    }

    static final Map<String,List<Region>> REGIONS=Map.of(
            "shuanglin",List.of(
                    new Region("shuanglin",List.of("shuanglin_moon_rock","shuanglin_deep_moon_rock","comet_ice")),
                    new Region("shuanglin_craters",List.of("shuanglin_dust","shuanglin_breccia")),
                    new Region("shuanglin_ridges",List.of("shuanglin_ice_bearing_rock"))),
            "gangli",List.of(
                    new Region("gangli",List.of("gangli_moon_rock","gangli_deep_moon_rock")),
                    new Region("gangli_strand",List.of("gangli_lava_breccia","gangli_volcanic_glass","flow_crust")),
                    new Region("gangli_ridges",List.of("gangli_dust","gangli_scoria"))),
            "qingshang",List.of(
                    new Region("qingshang",List.of("qingshang_moon_rock","qingshang_deep_moon_rock")),
                    new Region("qingshang_vents",List.of("qingshang_dust","qingshang_scree","vent_tuff")),
                    new Region("qingshang_scarps",List.of("qingshang_fault_breccia","qingshang_lightning_fused_rock"))));

    static final Set<String> ROCKS=REGIONS.values().stream().flatMap(List::stream)
            .flatMap(r->r.samples().stream()).collect(Collectors.toUnmodifiableSet());

    static boolean site(String key) {
        return LunarSurface.MAIN.containsValue(key) || LunarSurface.REMOTE.containsValue(key);
    }

    static void visit(ServerPlayer player) {
        var world=player.serverLevel();
        var pos=player.blockPosition();
        if (!world.hasChunkAt(pos)) return;
        var moon=world.dimension().location().getPath();
        var known=Survey.known(player);
        for (var region:REGIONS.get(moon)) {
            if (!known.contains(region.key()) && world.getBiome(pos).is(Cocoon.id(region.biome())))
                Survey.unlock(player,region.key());
        }
        var landmark=LunarSurface.MAIN.get(moon);
        if (!known.contains(landmark)) locate(player,pos,landmark,LunarSurface.landmark(world,pos.getX(),pos.getZ()));
        var outpost=LunarSurface.REMOTE.get(moon);
        if (!known.contains(outpost)) locate(player,pos,outpost,LunarSurface.outpost(world,pos.getX()>>8,pos.getZ()>>8));
    }

    // 借遗址补给箱辨认原址，不因途经上空或扫描玩家自建的普通箱子而记为抵达。
    private static void locate(ServerPlayer player,BlockPos pos,String site,BlockPos base) {
        if (base==null || Math.abs(pos.getX()-base.getX())>28 || Math.abs(pos.getZ()-base.getZ())>28) return;
        var box=switch (site) {
            case "mirror_dome" -> base.offset(2,5,-2);
            case "ice_lookout" -> base.offset(-4,1,-3);
            case "lava_station" -> base.offset(-3,1,7);
            case "crust_overlook" -> base.offset(-3,1,-2);
            case "lightning_archive" -> base.offset(5,-47,0);
            case "assembly_pit" -> base.offset(9,-6,0);
            default -> throw new IllegalArgumentException(site);
        };
        if (box.closerThan(pos,12) && matches(player.serverLevel(),box,site)) Survey.unlock(player,site);
    }

    private static boolean matches(ServerLevel level,BlockPos pos,String site) {
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest
                && Component.translatable("atlas.miststar."+site).equals(chest.getCustomName());
    }

    static String scan(ServerLevel level,BlockPos pos) {
        String moon=level.dimension().location().getPath();
        for (var site:List.of(LunarSurface.MAIN.get(moon),LunarSurface.REMOTE.get(moon)))
            if (matches(level,pos,site)) return site;
        return "";
    }

    private LunarJournal() {}
}
