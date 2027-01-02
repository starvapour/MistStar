package cn.miststar;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;

final class BotanicalCatch {
    private BotanicalCatch() {}

    static ItemStack pick(ServerPlayer player,FishingHook hook,String bait) {
        var level=player.serverLevel();
        var pos=hook.blockPosition();
        if (!level.isWaterAt(pos)) pos=pos.below();
        if (!level.isWaterAt(pos)) return ItemStack.EMPTY;
        var zone=level.getBiome(pos).unwrapKey().orElseThrow().location();
        if (!zone.getNamespace().equals("miststar")) return ItemStack.EMPTY;
        int depth=1;
        while (depth<12 && level.isWaterAt(pos.below(depth))) depth++;
        boolean cave=zone.getPath().equals("deep_caverns");
        if (cave && (pos.getY()>=level.getSeaLevel() || level.canSeeSkyFromBelowWater(pos))) return ItemStack.EMPTY;
        return sample(zone.getPath(),depth,depth<=4 && bank(level,pos),bait,player.getRandom());
    }

    // 只探查落钩水面附近已加载的岸线
    private static boolean bank(ServerLevel level,BlockPos pos) {
        for (var p:BlockPos.betweenClosed(pos.offset(-3,0,-3),pos.offset(3,0,3))) {
            if (level.hasChunkAt(p) && level.getFluidState(p).isEmpty() && level.getBlockState(p).isSolidRender(level,p))
                return true;
        }
        return false;
    }

    static ItemStack sample(String zone,int depth,boolean bank,String bait,RandomSource random) {
        var choices=new ArrayList<String>();
        switch (zone) {
            case "rainbow_shelf", "abyss", "polar_sea" -> {
                choices.add("ribbonweed_strands");
                if (!zone.equals("polar_sea")) {
                    choices.add(AlgaRaft.DROP);
                    if (depth>=6 && random.nextInt(bait.equals("reef_bait")?4:8)==0) choices.add(RoamingReef.FRAGMENT);
                }
                if (zone.equals("rainbow_shelf")) {
                    choices.add("meadow_seagrass_dry_leaf");
                    if (random.nextInt(4)==0) choices.add("resin_grass_leaf");
                } else if (depth>=8) {
                    if (random.nextInt(bait.equals("glow_bait")?4:8)==0) choices.add("luminous_colony_granules");
                    if (zone.equals("abyss")) {
                        choices.add("anchorgrass_stalk");
                        if (depth>=12) choices.add("sea_branch");
                    }
                }
            }
            case "indigo_glade", "river", "star_isles" -> {
                if (zone.equals("river")) choices.add(BoatLotus.DROP);
                if (bank) {
                    choices.add("jawreed");
                    if (zone.equals("star_isles")) choices.add("beach_edge_shrub_cutting");
                    else if (random.nextInt(bait.equals("sandworm_bait")?2:4)==0) choices.add("whitestone_clam_meat");
                }
            }
            case "dragon_volcano", "prairie", "qiumo_desert", "xundi_rift" -> {
                if (bank) choices.add("beach_edge_shrub_cutting");
            }
            case "gulong_rainforest" -> {
                if (bank) choices.add("arcbamboo_culm");
            }
            case "deep_caverns" -> {
                if (bank && random.nextInt(4)==0) choices.add("stone_fissure_moss_sprig");
                if (depth>=2 && random.nextInt(bait.equals("glow_bait")?2:4)==0) choices.add("luminous_colony_granules");
            }
        }
        if (choices.isEmpty()) return ItemStack.EMPTY;
        var id=choices.get(random.nextInt(choices.size()));
        var result=new ItemStack(BuiltInRegistries.ITEM.get(Cocoon.id(id)));
        // 水中捞起的脱落舟莲叶与自然枯叶一致，不能放生
        return id.equals(BoatLotus.DROP)?PlantRemains.wither(result,id):result;
    }
}
