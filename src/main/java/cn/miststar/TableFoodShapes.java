package cn.miststar;

import net.minecraft.world.phys.shapes.VoxelShape;

import static net.minecraft.world.level.block.Block.box;

// 从摆盘模型的旋转后顶点离线提取。相同外框只建一次，方块查询时直接按状态取用。
final class TableFoodShapes {
    private TableFoodShapes() {}

    private static final VoxelShape
            b0=box(2,0,3,14,12,14), b1=box(2,0,2,13,12,14), b2=box(2,0,2,14,12,13),
            b3=box(3,0,2,14,12,14), b4=box(2,0,5,14,5,11), b5=box(5,0,2,11,5,14),
            b6=box(1,0,3,15,5,14), b7=box(2,0,1,13,5,15), b8=box(1,0,2,15,5,13),
            b9=box(3,0,1,14,5,15), b10=box(1,0,3,15,4,14), b11=box(2,0,1,13,4,15),
            b12=box(1,0,2,15,4,13), b13=box(3,0,1,14,4,15), b14=box(2,0,4,14,4,12),
            b15=box(4,0,2,12,4,14), b16=box(1,0,2,15,5,15), b17=box(1,0,1,14,5,15),
            b18=box(1,0,1,15,5,14), b19=box(2,0,1,15,5,15), b20=box(1,0,2,15,4,15),
            b21=box(1,0,1,14,4,15), b22=box(1,0,1,15,4,14), b23=box(2,0,1,15,4,15),
            b24=box(2,0,4,14,5,11), b25=box(5,0,2,12,5,14), b26=box(2,0,5,14,5,12),
            b27=box(4,0,2,11,5,14), b28=box(2,0,4,14,4,13), b29=box(3,0,2,12,4,14),
            b30=box(2,0,3,14,4,12), b31=box(4,0,2,13,4,14), b32=box(2,0,4,13,4,8),
            b33=box(8,0,2,12,4,13), b34=box(3,0,8,14,4,12), b35=box(4,0,3,8,4,14),
            b36=box(2,0,5,15,5,11), b37=box(5,0,2,11,5,15), b38=box(1,0,5,14,5,11),
            b39=box(5,0,1,11,5,14), b40=box(2,0,4,15,4,12), b41=box(4,0,2,12,4,15),
            b42=box(1,0,4,14,4,12), b43=box(4,0,1,12,4,14), b44=box(4,0,4,15,3,8),
            b45=box(8,0,4,12,3,15), b46=box(1,0,8,12,3,12), b47=box(4,0,1,8,3,12),
            b48=box(1,0,5,15,4,12), b49=box(4,0,1,11,4,15), b50=box(1,0,4,15,4,11),
            b51=box(5,0,1,12,4,15), b52=box(2,0,5,15,4,8), b53=box(8,0,2,11,4,15),
            b54=box(1,0,8,14,4,11), b55=box(5,0,1,8,4,14), b56=box(2,0,4,14,3,12),
            b57=box(4,0,2,12,3,14), b58=box(1,0,4,14,5,12), b59=box(4,0,1,12,5,14),
            b60=box(2,0,4,15,5,12), b61=box(4,0,2,12,5,15), b62=box(1,0,4,13,4,9),
            b63=box(7,0,1,12,4,13), b64=box(3,0,7,15,4,12), b65=box(4,0,3,9,4,15),
            b66=box(3,0,3,13,5,13), b67=box(3,0,3,13,5,9), b68=box(7,0,3,13,5,13),
            b69=box(3,0,7,13,5,13), b70=box(3,0,3,9,5,13), b71=box(2,0,5,14,4,11),
            b72=box(5,0,2,11,4,14), b73=box(1.53284,0,3.69762,14.84985,5,11.76118), b74=box(4.23882,0,1.53284,12.30238,5,14.84985),
            b75=box(1.15015,0,4.23882,14.46716,5,12.30238), b76=box(3.69762,0,1.15015,11.76118,5,14.46716), b77=box(1.53284,0,3.69762,14.84985,4,10.67879),
            b78=box(5.32121,0,1.53284,12.30238,4,14.84985), b79=box(1.15015,0,5.32121,14.46716,4,12.30238), b80=box(3.69762,0,1.15015,10.67879,4,14.46716),
            b81=box(2,0,3,14,5,12), b82=box(4,0,2,13,5,14), b83=box(2,0,4,14,5,13),
            b84=box(3,0,2,12,5,14), b85=box(2,0,4,14,5,12), b86=box(4,0,2,12,5,14),
            b87=box(3,0,4,12,4,8), b88=box(8,0,3,12,4,12), b89=box(4,0,8,13,4,12),
            b90=box(4,0,4,8,4,13), b91=box(6,0,4,10,2,14), b92=box(2,0,6,12,2,10),
            b93=box(6,0,2,10,2,12), b94=box(4,0,6,14,2,10), b95=box(3,0,5,13,4,11),
            b96=box(5,0,3,11,4,13), b97=box(5,0,3,11,4,8), b98=box(8,0,5,13,4,11),
            b99=box(5,0,8,11,4,13), b100=box(3,0,5,8,4,11), b101=box(1,0,1,13,3,16),
            b102=box(0,0,1,15,3,13), b103=box(3,0,0,15,3,15), b104=box(1,0,3,16,3,15),
            b105=box(1,0,1,13,3,8), b106=box(8,0,1,15,3,13), b107=box(3,0,8,15,3,15),
            b108=box(1,0,3,8,3,15), b109=box(3,0,1,13,3,16), b110=box(0,0,3,15,3,13),
            b111=box(3,0,0,13,3,15), b112=box(1,0,3,16,3,13), b113=box(4,0,3,12,3,12),
            b114=box(4,0,4,13,3,12), b115=box(4,0,4,12,3,13), b116=box(3,0,4,12,3,12),
            b117=box(2,0,5,14,4,12), b118=box(4,0,2,11,4,14), b119=box(2,0,4,14,4,11),
            b120=box(5,0,2,12,4,14), b121=box(1,0,5,14,4,12), b122=box(4,0,1,11,4,14),
            b123=box(2,0,4,15,4,11), b124=box(5,0,2,12,4,15), b125=box(7,0,5,14,4,11),
            b126=box(5,0,7,11,4,14), b127=box(2,0,5,9,4,11), b128=box(5,0,2,11,4,9),
            b129=box(5,0,4,11,6,12), b130=box(4,0,5,12,6,11), b131=box(3,0,4,14,3,9),
            b132=box(7,0,3,12,3,14), b133=box(2,0,7,13,3,12), b134=box(4,0,2,9,3,13),
            b135=box(1,0,4,15,4,12), b136=box(4,0,1,12,4,15), b137=box(4,0,6,15,4,12),
            b138=box(4,0,4,10,4,15), b139=box(1,0,4,12,4,10), b140=box(6,0,1,12,4,12),
            b141=box(1,0,5,14,5,12), b142=box(4,0,1,11,5,14), b143=box(2,0,4,15,5,11),
            b144=box(5,0,2,12,5,15), b145=box(1,0,5,12,5,12), b146=box(4,0,1,11,5,12),
            b147=box(4,0,4,15,5,11), b148=box(5,0,4,12,5,15), b149=box(2,0,2,14,4,16),
            b150=box(0,0,2,14,4,14), b151=box(2,0,0,14,4,14), b152=box(2,0,2,16,4,14),
            b153=box(2,0,2,14,4,8), b154=box(8,0,2,14,4,14), b155=box(2,0,8,14,4,14),
            b156=box(2,0,2,8,4,14), b157=box(3,0,1,13,3,8), b158=box(8,0,3,15,3,13),
            b159=box(3,0,8,13,3,15), b160=box(1,0,3,8,3,13), b161=box(4,0,3,13,3,14),
            b162=box(2,0,4,13,3,13), b163=box(3,0,2,12,3,13), b164=box(3,0,3,14,3,12),
            b165=box(4,0,3,12,3,8), b166=box(8,0,4,13,3,12), b167=box(4,0,8,12,3,13),
            b168=box(3,0,4,8,3,12), b169=box(5,0,3,11,3,13), b170=box(3,0,5,13,3,11),
            b171=box(5,0,3,11,3,8), b172=box(8,0,5,13,3,11), b173=box(5,0,8,11,3,13),
            b174=box(3,0,5,8,3,11), b175=box(4,0,4,12,3,12), b176=box(4,0,4,11,3,8),
            b177=box(8,0,4,12,3,11), b178=box(5,0,8,12,3,12), b179=box(4,0,5,8,3,12),
            b180=box(4,0,4,12,4,12), b181=box(4,0,4,12,4,8), b182=box(8,0,4,12,4,12),
            b183=box(4,0,8,12,4,12), b184=box(4,0,4,8,4,12), b185=box(3,0,3,13,4,15),
            b186=box(1,0,3,13,4,13), b187=box(3,0,1,13,4,13), b188=box(3,0,3,15,4,13),
            b189=box(2.5,0,2.5,13.5,6,13.5), b190=box(2,0,2,14,5,14), b191=box(2,0,2,14,5,8),
            b192=box(8,0,2,14,5,14), b193=box(2,0,8,14,5,14), b194=box(2,0,2,8,5,14),
            b195=box(8,0,2,14,5,8), b196=box(8,0,8,14,5,14), b197=box(2,0,8,8,5,14),
            b198=box(2,0,2,8,5,8), b199=box(3,0,3,13,3,13), b200=box(8,0,3,13,3,13),
            b201=box(3,0,8,13,3,13), b202=box(3,0,3,8,3,13), b203=box(3,0,3,13,3,8),
            b204=box(2.5,0,2.5,13.5,8,13.5), b205=box(4,0,4,12,7,12), b206=box(3,0,4,13,10,12),
            b207=box(4,0,3,12,10,13), b208=box(5,0,5,11,7,11), b209=box(3,0,4,13,4,12),
            b210=box(4,0,3,12,4,13), b211=box(3,0,3,13,6,13), b212=box(3,0,4,13,6,12),
            b213=box(4,0,3,12,6,13);

    // 每一份依次为南、西、北、东，索引为 bites * 4 + facing.get2DDataValue()。
    private static final VoxelShape[] SUNBACK_MILK_BUCKET={b0,b1,b2,b3};
    private static final VoxelShape[] FRUIT_MIMIC_BUG_MEAT={b4,b5,b4,b5};
    private static final VoxelShape[] COOKED_FRUIT_MIMIC_BUG={b6,b7,b8,b9,b10,b11,b12,b13};
    private static final VoxelShape[] HONG_TURTLE_MEAT={b14,b15,b14,b15};
    private static final VoxelShape[] COOKED_HONG_TURTLE={b16,b17,b18,b19,b20,b21,b22,b23};
    private static final VoxelShape[] CAVERN_MANTIS_CRAB_MEAT={b24,b25,b26,b27};
    private static final VoxelShape[] COOKED_CAVERN_MANTIS_CRAB={b28,b29,b30,b31,b32,b33,b34,b35};
    private static final VoxelShape[] FURBALL_MEAT={b36,b37,b38,b39};
    private static final VoxelShape[] COOKED_FURBALL={b40,b41,b42,b43,b44,b45,b46,b47};
    private static final VoxelShape[] SUNBACK={b48,b49,b50,b51};
    private static final VoxelShape[] COOKED_SUNBACK={b48,b49,b50,b51,b52,b53,b54,b55};
    private static final VoxelShape[] BELLHART={b56,b57,b56,b57};
    private static final VoxelShape[] COOKED_BELLHART={b10,b11,b12,b13,b10,b11,b12,b13};
    private static final VoxelShape[] SNOWFIELD_FURBALL_MEAT={b42,b43,b40,b41};
    private static final VoxelShape[] COOKED_SNOWFIELD_FURBALL={b58,b59,b60,b61,b62,b63,b64,b65};
    private static final VoxelShape[] SEA_CROW_RAW_MEAT={b66,b66,b66,b66};
    private static final VoxelShape[] COOKED_SEA_CROW={b66,b66,b66,b66,b67,b68,b69,b70};
    private static final VoxelShape[] SNOWDISC_QUADRUPED_RAW_MEAT={b71,b72,b71,b72};
    private static final VoxelShape[] SNOWDISC_QUADRUPED_COOKED_MEAT={b73,b74,b75,b76,b77,b78,b79,b80};
    private static final VoxelShape[] LEAFBACK={b81,b82,b83,b84};
    private static final VoxelShape[] COOKED_LEAFBACK={b16,b17,b18,b19,b16,b17,b18,b19};
    private static final VoxelShape[] STONEHIDE={b85,b86,b85,b86};
    private static final VoxelShape[] COOKED_STONEHIDE={b85,b86,b85,b86,b87,b88,b89,b90};
    private static final VoxelShape[] BAITFISH_RAW={b91,b92,b93,b94};
    private static final VoxelShape[] MARINE_FURBALL_FLESH={b95,b96,b95,b96};
    private static final VoxelShape[] BIPOLAR_EEL_MEAT={b96,b95,b96,b95};
    private static final VoxelShape[] COOKED_BIPOLAR_EEL={b96,b95,b96,b95,b97,b98,b99,b100};
    private static final VoxelShape[] RIDGEBACK_FISH_RAW={b101,b102,b103,b104};
    private static final VoxelShape[] COOKED_RIDGEBACK_FISH={b101,b102,b103,b104,b105,b106,b107,b108};
    private static final VoxelShape[] SEVENSTRIPE_FISH={b109,b110,b111,b112};
    private static final VoxelShape[] SEVENSTRIPE_SLICE={b113,b114,b115,b116};
    private static final VoxelShape[] FLUTE_BEAST_PORTION={b117,b118,b119,b120};
    private static final VoxelShape[] IRRIGATOR_DRAKE_MEAT={b121,b122,b123,b124};
    private static final VoxelShape[] COOKED_IRRIGATOR_DRAKE={b121,b122,b123,b124,b125,b126,b127,b128};
    private static final VoxelShape[] IRRIGATOR_VIOLET_BERRY={b129,b130,b129,b130};
    private static final VoxelShape[] COOKED_POLAR_GULL={b56,b57,b56,b57,b131,b132,b133,b134};
    private static final VoxelShape[] FOREST_MOUSE_MEAT={b135,b136,b135,b136};
    private static final VoxelShape[] COOKED_FOREST_MOUSE={b135,b136,b135,b136,b137,b138,b139,b140};
    private static final VoxelShape[] WHITE_AUK={b141,b142,b143,b144};
    private static final VoxelShape[] COOKED_WHITE_AUK={b141,b142,b143,b144,b145,b146,b147,b148};
    private static final VoxelShape[] FLAMEFISH={b149,b150,b151,b152};
    private static final VoxelShape[] COOKED_FLAMEFISH={b149,b150,b151,b152,b153,b154,b155,b156};
    private static final VoxelShape[] COOKED_LEAPER={b109,b110,b111,b112,b157,b158,b159,b160};
    private static final VoxelShape[] CANOPY_FISH_RAW={b161,b162,b163,b164};
    private static final VoxelShape[] COOKED_CANOPY_FISH={b161,b162,b163,b164,b165,b166,b167,b168};
    private static final VoxelShape[] SILVER_BREAM_MEAT={b169,b170,b169,b170};
    private static final VoxelShape[] COOKED_SILVER_BREAM={b169,b170,b169,b170,b171,b172,b173,b174};
    private static final VoxelShape[] RAW_MUDSTRIPE_FISH_SAMPLE={b175,b175,b175,b175};
    private static final VoxelShape[] COOKED_MUDSTRIPE_FISH={b175,b175,b175,b175,b176,b177,b178,b179};
    private static final VoxelShape[] WHITESTONE_CLAM_MEAT={b180,b180,b180,b180};
    private static final VoxelShape[] COOKED_WHITESTONE_CLAM={b180,b180,b180,b180,b181,b182,b183,b184};
    private static final VoxelShape[] CAVE_SCAVENGER_BEETLE_SPECIMEN={b185,b186,b187,b188};
    private static final VoxelShape[] DULL_SEDGE_SOUP={b189,b189,b189,b189,b189,b189,b189,b189,b189,b189,b189,b189};
    private static final VoxelShape[] SYRUP_PIE={b190,b190,b190,b190,b190,b190,b190,b190,b191,b192,b193,b194,b195,b196,b197,b198};
    private static final VoxelShape[] HONEY_CRISP={b199,b199,b199,b199,b200,b201,b202,b203};
    private static final VoxelShape[] VINEFRUIT_JUICE={b204,b204,b204,b204,b204,b204,b204,b204};
    private static final VoxelShape[] GOLDEN_CONFECTION={b205,b205,b205,b205};
    private static final VoxelShape[] BUBBLE_CAP={b206,b207,b206,b207};
    private static final VoxelShape[] SEA_CHAFF_BUG_EGG={b208,b208,b208,b208};
    private static final VoxelShape[] LEAF_MEAL={b209,b210,b209,b210};
    private static final VoxelShape[] DRIED_JAWREED={b211,b211,b211,b211};
    private static final VoxelShape[] DRIED_RIBBONWEED={b57,b56,b57,b56};
    private static final VoxelShape[] DRIED_ANCHORGRASS={b212,b213,b212,b213};

    static VoxelShape[] shapes(String id) {
        return switch (id) {
            case "sunback_milk_bucket","bellhart_milk_bucket","hollow_gourd_sap" -> SUNBACK_MILK_BUCKET;
            case "fruit_mimic_bug_meat" -> FRUIT_MIMIC_BUG_MEAT;
            case "cooked_fruit_mimic_bug" -> COOKED_FRUIT_MIMIC_BUG;
            case "hong_turtle_meat","radiant_sea_scorpion_shell_fragment" -> HONG_TURTLE_MEAT;
            case "cooked_hong_turtle" -> COOKED_HONG_TURTLE;
            case "cavern_mantis_crab_meat" -> CAVERN_MANTIS_CRAB_MEAT;
            case "cooked_cavern_mantis_crab" -> COOKED_CAVERN_MANTIS_CRAB;
            case "furball_meat" -> FURBALL_MEAT;
            case "cooked_furball" -> COOKED_FURBALL;
            case "sunback" -> SUNBACK;
            case "cooked_sunback" -> COOKED_SUNBACK;
            case "bellhart","polar_gull_meat" -> BELLHART;
            case "cooked_bellhart" -> COOKED_BELLHART;
            case "snowfield_furball_meat" -> SNOWFIELD_FURBALL_MEAT;
            case "cooked_snowfield_furball" -> COOKED_SNOWFIELD_FURBALL;
            case "sea_crow_raw_meat" -> SEA_CROW_RAW_MEAT;
            case "cooked_sea_crow" -> COOKED_SEA_CROW;
            case "snowdisc_quadruped_raw_meat","island_lizard_cut" -> SNOWDISC_QUADRUPED_RAW_MEAT;
            case "snowdisc_quadruped_cooked_meat" -> SNOWDISC_QUADRUPED_COOKED_MEAT;
            case "leafback" -> LEAFBACK;
            case "cooked_leafback" -> COOKED_LEAFBACK;
            case "stonehide" -> STONEHIDE;
            case "cooked_stonehide" -> COOKED_STONEHIDE;
            case "baitfish_raw" -> BAITFISH_RAW;
            case "marine_furball_flesh" -> MARINE_FURBALL_FLESH;
            case "bipolar_eel_meat" -> BIPOLAR_EEL_MEAT;
            case "cooked_bipolar_eel" -> COOKED_BIPOLAR_EEL;
            case "ridgeback_fish_raw" -> RIDGEBACK_FISH_RAW;
            case "cooked_ridgeback_fish" -> COOKED_RIDGEBACK_FISH;
            case "sevenstripe_fish","leaper" -> SEVENSTRIPE_FISH;
            case "sevenstripe_slice" -> SEVENSTRIPE_SLICE;
            case "flute_beast_portion" -> FLUTE_BEAST_PORTION;
            case "irrigator_drake_meat" -> IRRIGATOR_DRAKE_MEAT;
            case "cooked_irrigator_drake" -> COOKED_IRRIGATOR_DRAKE;
            case "irrigator_violet_berry" -> IRRIGATOR_VIOLET_BERRY;
            case "cooked_polar_gull" -> COOKED_POLAR_GULL;
            case "forest_mouse_meat" -> FOREST_MOUSE_MEAT;
            case "cooked_forest_mouse" -> COOKED_FOREST_MOUSE;
            case "white_auk" -> WHITE_AUK;
            case "cooked_white_auk" -> COOKED_WHITE_AUK;
            case "flamefish" -> FLAMEFISH;
            case "cooked_flamefish" -> COOKED_FLAMEFISH;
            case "cooked_leaper" -> COOKED_LEAPER;
            case "canopy_fish_raw" -> CANOPY_FISH_RAW;
            case "cooked_canopy_fish" -> COOKED_CANOPY_FISH;
            case "silver_bream_meat" -> SILVER_BREAM_MEAT;
            case "cooked_silver_bream" -> COOKED_SILVER_BREAM;
            case "raw_mudstripe_fish_sample" -> RAW_MUDSTRIPE_FISH_SAMPLE;
            case "cooked_mudstripe_fish" -> COOKED_MUDSTRIPE_FISH;
            case "whitestone_clam_meat" -> WHITESTONE_CLAM_MEAT;
            case "cooked_whitestone_clam" -> COOKED_WHITESTONE_CLAM;
            case "cave_scavenger_beetle_specimen" -> CAVE_SCAVENGER_BEETLE_SPECIMEN;
            case "dull_sedge_soup","leaf_soup","leaper_chowder" -> DULL_SEDGE_SOUP;
            case "syrup_pie" -> SYRUP_PIE;
            case "honey_crisp" -> HONEY_CRISP;
            case "vinefruit_juice" -> VINEFRUIT_JUICE;
            case "golden_confection","enchanted_confection" -> GOLDEN_CONFECTION;
            case "bubble_cap" -> BUBBLE_CAP;
            case "sea_chaff_bug_egg" -> SEA_CHAFF_BUG_EGG;
            case "leaf_meal" -> LEAF_MEAL;
            case "dried_jawreed" -> DRIED_JAWREED;
            case "dried_ribbonweed" -> DRIED_RIBBONWEED;
            case "dried_anchorgrass" -> DRIED_ANCHORGRASS;
            default -> throw new IllegalArgumentException(id);
        };
    }
}
