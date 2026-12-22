package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** 只看损耗前的状态。剪刀、精准采集等是否实际返还原物由掉落端复核。 */
final class FigurinePlants {
    private FigurinePlants() {}

    static String key(BlockState state) {
        if (state==null || state.isAir()) return null;
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("miststar") || state.getOptionalValue(LeavesBlock.PERSISTENT).orElse(false))
            return null;
        var path=id.getPath();
        if (PlantMaterials.SPECIES.contains(path)) return path;
        return switch (path) {
            case "anchorgrass_stem","ribbonweed_stem" -> path.substring(0,path.length()-5);
            // 单格活体。原样必返的作物、接穗、树苗和能立即还原的培养材料均不列入。
            case "beach_edge_shrub","dish_bloom","cloud_bloom_flower","volcanic_sulfur_grass",
                    "white_tower_coral","starplate_plant","cinder_red_mycelial_felt","meadow_seagrass",
                    "magnet_grass","dune_pattern_grass","line_leaf_grass","mountain_bristle",
                    "glass_thread_vine","curtain_anemone","bubblecap_mushroom_patch","dull_sedge" -> path;
            case Geocarp.ID -> state.getValue(Geocarp.FORM)!=Geocarp.LOOSE ? path:null;
            case ReactiveFlora.FRUIT -> state.getValue(ReactiveFlora.HIDDEN) ? null:path;
            case Vinefruit.ID -> state.getValue(Vinefruit.AGE)==2 ? path:null;
            case SeafloorVelvet.ID -> state.getValue(SeafloorVelvet.FORM)!=3 ? path:null;
            // 苔芽能直接贴回圆石，只有完成四次记形的苔心有不可原样返还的活体结构。
            case FissureMoss.ROOT -> state.getValue(FissureMoss.Heart.FIXED) ? FissureMoss.WILD:null;

            // 同株联动移除时只认一个部位。索藤的另一端是 8，跨中可能有多个相同分段。
            case TallGrass.ID -> state.getValue(TallGrass.HALF)==DoubleBlockHalf.LOWER ? path:null;
            case HollowVine.ID -> state.getValue(HollowVine.PART)==0 ? path:null;
            case TramVine.ID -> state.getValue(TramVine.PART)==0 ? path:null;
            case Stormlink.ID -> state.getValue(Stormlink.PART)==1 && state.getValue(Stormlink.ATTACHED) ? path:null;
            case JawreedArch.ID -> JawreedArch.bloom(state) ? "jawreed":null;
            case PrimordialVine.ID -> switch (state.getValue(PrimordialVine.PART)) {
                case 1,12 -> path; // 单株或长列中央根、分叉河床中心
                default -> null;
            };
            case Highforest.ROOT -> state.getValue(Highforest.HEART) ? Highforest.ID:null;
            case NeuralTree.PIECE -> state.getValue(NeuralTree.TISSUE)==2 ? NeuralTree.ID:null;
            // 自然地标的 0..4 号模块均重复，调用方还必须校验保存的原点。
            case SpireSkein.ID -> state.getValue(SpireSkein.PART)==SpireSkein.cells(3)[0][3] ? path:null;

            // 附生藤只取第一节。裸宿主木不能反向还原藤段。
            case Grove.MOON+"_log" -> state.getValue(Heartbind.BAND)==1 ? Heartbind.ID:null;
            case Ironbark.ID+"_trunk" -> state.getValue(Forgewire.WRAP)==1 ? Forgewire.ID:null;
            // 成株的独立锚点。双干铁树共用一个顶冠，寄生木只认客株的嫁接原点。
            case "rain_canopy_root" -> state.getValue(Grove.MATURE) ? "rain_canopy_tree":null;
            case "sea_salt_root_1" -> state.getValue(Grove.MATURE) ? "sea_salt_tree":null;
            case Frontier.SAND+"_foot" -> state.getValue(Grove.MATURE) ? Frontier.SAND:null;
            case Frontier.GLOW+"_shaft_0" -> state.getValue(Grove.MATURE) ? Frontier.GLOW:null;
            case Ironbark.ID+"_link_crown" -> Ironbark.ID;
            case ThawTree.ID -> ThawTree.root(state) ? path:null;
            case "hostwood_tree_cell_0_0_0" -> Hostwood.ID;
            case StasisTree.FRAME -> state.getValue(StasisTree.PART)==5 && state.getValue(StasisTree.CURE)==2
                    ? StasisTree.ID:null;
            // 每条独立管道有两个朝向相反的弯头。巨株的两半也反向，只取正向一端。
            case InvertedRoot.ELBOW,InvertedRoot.GALLERY+"_00" ->
                    state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxisDirection()==Direction.AxisDirection.POSITIVE
                            ? InvertedRoot.ID:null;

            // 普通原木必返自身，只计自然叶的实际损耗。海树取破裂的银囊。
            case "silver_sac" -> "grove";
            case "stripe_leaves" -> "stripe";
            case "dream_pollen_tree_gold_leaves","dream_pollen_tree_white_leaves" -> DreamPollen.ID;
            case "vapor_cloud_fruit_tree_leaves" -> VaporTree.FRUIT;
            case "cracklefruit_bearing_tree_leaves" -> ReactiveFlora.FRUIT;
            case "common_moonprayer_tree_leaves","longlight_tree_living_leaves","moonprayer_ancestor_leaves",
                    "clearspace_tree_leaves","dawn_mist_tree_leaves","chimepipe_tree_leaves","spire_tree_leaves",
                    "ghostface_tree_living_leaves","firegod_tree_leaves","thunderwood_tree_living_leaves",
                    "needlewood_tree_leaves","starphantom_tree_leaves","stasis_tree_leaves" ->
                    path.substring(0,path.length()-"_leaves".length());
            default -> null;
        };
    }
}
