package cn.miststar;

import java.util.List;

/** Ascending Cloud: original visual proposal. Local coordinates Y up; forward -Z. */
public final class AscendingCloudGeometry {
    private AscendingCloudGeometry() {}
    public static final int WIDTH = 1024, HEIGHT = 256;
    public static final int PERIOD = 168;
    public record Cuboid(String name,int x,int y,int z,int width,int height,int depth,int u,int v,int wave) {}
    public static final List<Cuboid> CUBES = List.of(
        new Cuboid("l_wall",-24,-11,-30,6,21,64,0,0,0),
        new Cuboid("r_wall",18,-11,-30,6,21,64,142,0,0),
        new Cuboid("l_lining",-19,-12,-25,2,23,51,284,0,0),
        new Cuboid("r_lining",17,-12,-25,2,23,51,392,0,0),
        new Cuboid("l_ridge",-19,7,-24,7,7,51,500,0,0),
        new Cuboid("r_ridge",12,7,-24,7,7,51,618,0,0),
        new Cuboid("belly",-20,-18,-24,42,4,52,736,0,0),
        new Cuboid("l_lower",-22,-14,-24,8,5,51,736,58,0),
        new Cuboid("l_inner",-14,6,-24,4,5,51,856,58,0),
        new Cuboid("r_lower",14,-14,-24,8,5,51,500,60,0),
        new Cuboid("r_inner",10,6,-24,4,5,51,620,60,0),
        new Cuboid("floor",-20,-15,-24,40,2,49,284,76,0),
        new Cuboid("r_guard",16,14,-22,4,6,44,0,87,0),
        new Cuboid("r_rim",20,10,-20,4,10,40,98,87,0),
        new Cuboid("r_flank",24,-12,-10,16,26,24,188,87,3),
        new Cuboid("l_guard",-20,14,-22,4,6,44,732,116,0),
        new Cuboid("l_rim",-24,10,-20,4,10,40,830,116,0),
        new Cuboid("l_flank",-40,-12,-10,16,26,24,920,116,3),
        new Cuboid("slit",-4,9,-22,8,1,44,464,118,12),
        new Cuboid("dewlap",-14,-24,-20,32,6,38,570,118,0),
        new Cuboid("r_prow",24,-8,-32,12,20,20,270,129,2),
        new Cuboid("l_prow",-36,-8,-32,12,20,20,336,129,2),
        new Cuboid("r_stern",24,-8,16,14,20,18,0,139,6),
        new Cuboid("l_stern",-38,-8,16,14,20,18,66,139,6),
        new Cuboid("r_flank_frill",40,-6,-8,8,16,20,402,129,4),
        new Cuboid("l_flank_frill",-48,-6,-8,8,16,20,132,139,4),
        new Cuboid("forehead",-20,-8,-42,42,20,12,570,164,0),
        new Cuboid("aft",-19,-11,24,38,21,10,460,165,0),
        new Cuboid("keel",-4,-28,-12,16,4,26,680,168,0),
        new Cuboid("rump",-18,-8,34,38,18,12,766,168,0),
        new Cuboid("stem",-19,-11,-30,38,21,7,868,168,0),
        new Cuboid("r_stern_curl",38,-4,20,6,14,12,190,139,7),
        new Cuboid("l_stern_curl",-44,-4,20,6,14,12,228,139,7),
        new Cuboid("ridge",-16,10,28,34,10,14,190,171,0),
        new Cuboid("r_prow_pad",36,-4,-28,6,12,12,402,167,2),
        new Cuboid("l_prow_pad",-42,-4,-28,6,12,12,960,168,2),
        new Cuboid("fore_lining",-18,-12,-24,36,22,2,288,171,0),
        new Cuboid("aft_lining",-18,-12,23,36,22,2,0,179,0),
        new Cuboid("r_flank_crest",26,14,-6,12,6,16,132,177,3),
        new Cuboid("r_flank_lower",26,-18,-6,10,6,16,78,179,3),
        new Cuboid("r_rear_fold",20,-4,34,10,12,10,366,193,8),
        new Cuboid("l_rim_knot",-24,20,-18,8,6,16,408,193,0),
        new Cuboid("l_flank_crest",-38,14,-6,12,6,16,960,194,3),
        new Cuboid("l_flank_lower",-36,-18,-6,10,6,16,190,197,3),
        new Cuboid("l_rear_fold",-30,-4,34,10,12,10,244,197,8),
        new Cuboid("rump_tuft",-10,-4,46,24,12,8,286,197,1),
        new Cuboid("r_flare",48,-2,-4,4,8,12,458,198,5),
        new Cuboid("r_stern_knot",26,12,20,8,8,12,492,198,6),
        new Cuboid("r_chin_fold",22,-6,-40,8,12,8,534,198,2),
        new Cuboid("l_flare",-54,-2,-4,6,8,12,568,198,5),
        new Cuboid("l_chin_fold",-28,-6,-40,8,12,8,606,198,2),
        new Cuboid("overbite",-16,-4,-48,30,12,6,868,198,0),
        new Cuboid("brow",-16,12,-40,30,8,10,640,200,0),
        new Cuboid("r_prow_cap",24,12,-28,8,6,12,722,200,2),
        new Cuboid("r_stern_lower",26,-14,18,10,6,12,764,200,6),
        new Cuboid("l_stern_lower",-36,-14,18,10,6,12,810,200,6),
        new Cuboid("r_rim_knot",16,20,-12,8,4,12,132,201,0),
        new Cuboid("r_prow_nub",26,-12,-26,8,4,12,78,203,2),
        new Cuboid("r_rear_tuft",22,-2,41,6,8,8,0,205,9),
        new Cuboid("l_prow_cap",-32,12,-28,8,4,12,30,205,2),
        new Cuboid("l_prow_nub",-34,-12,-26,8,4,12,352,217,2),
        new Cuboid("l_stern_knot",-34,12,20,8,4,12,394,217,6),
        new Cuboid("ridge_tip",-2,20,32,16,6,8,856,218,0),
        new Cuboid("l_rear_tuft",-28,-2,44,6,8,4,436,217,9),
        new Cuboid("jet",-10,-6,-49,20,7,5,906,218,0),
        new Cuboid("l_fold0",-15,11,-23,12,4,7,958,218,10),
        new Cuboid("l_fold1",-15,11,-15,12,4,7,120,219,10),
        new Cuboid("l_fold2",-15,11,-7,12,4,7,286,219,10),
        new Cuboid("l_fold3",-15,11,1,12,4,7,458,220,10),
        new Cuboid("l_fold4",-15,11,9,12,4,7,498,220,10),
        new Cuboid("l_fold5",-15,11,17,12,4,7,538,220,10),
        new Cuboid("r_fold0",3,11,-22,12,4,7,578,220,10),
        new Cuboid("r_fold1",3,11,-14,12,4,7,618,220,10),
        new Cuboid("r_fold2",3,11,-6,12,4,7,658,220,10),
        new Cuboid("r_fold3",3,11,2,12,4,7,698,220,10),
        new Cuboid("r_fold4",3,11,10,12,4,7,738,220,10),
        new Cuboid("r_fold5",3,11,18,12,4,7,778,220,10),
        new Cuboid("brow_rise",-14,20,-38,16,4,6,72,221,0),
        new Cuboid("l_mouth0",-24,1,-34,5,4,5,998,218,0),
        new Cuboid("l_mouth1",-24,8,-34,5,4,5,160,219,0),
        new Cuboid("r_mouth0",19,1,-34,5,4,5,326,219,0),
        new Cuboid("r_mouth1",19,8,-34,5,4,5,818,220,0),
        new Cuboid("lip",-10,-8,-46,18,4,4,182,221,0),
        new Cuboid("left_wart",-14,8,-46,10,4,4,228,221,0),
        new Cuboid("l_ledge0",-5,11,-22,3,3,5,258,221,10),
        new Cuboid("l_upper1",-12,14,-14,8,3,5,0,223,10),
        new Cuboid("l_ledge1",-5,11,-14,3,3,5,28,223,10),
        new Cuboid("l_ledge2",-5,11,-6,3,3,5,46,223,10),
        new Cuboid("l_upper3",-12,14,2,8,3,5,160,231,10),
        new Cuboid("l_ledge3",-5,11,2,3,3,5,998,229,10),
        new Cuboid("l_ledge4",-5,11,10,3,3,5,326,230,10),
        new Cuboid("l_upper5",-12,14,18,8,3,5,188,231,10),
        new Cuboid("l_ledge5",-5,11,18,3,3,5,216,231,10),
        new Cuboid("r_ledge0",2,11,-21,3,3,5,234,231,10),
        new Cuboid("r_upper1",4,14,-13,8,3,5,252,231,10),
        new Cuboid("r_ledge1",2,11,-13,3,3,5,436,231,10),
        new Cuboid("r_ledge2",2,11,-5,3,3,5,818,231,10),
        new Cuboid("r_upper3",4,14,3,8,3,5,958,231,10),
        new Cuboid("r_ledge3",2,11,3,3,3,5,836,231,10),
        new Cuboid("r_ledge4",2,11,11,3,3,5,118,232,10),
        new Cuboid("r_upper5",4,14,19,8,3,5,280,232,10),
        new Cuboid("r_ledge5",2,11,19,3,3,5,136,232,10),
        new Cuboid("l_upper0",-12,14,-22,8,2,5,906,232,10),
        new Cuboid("l_inset0",-8,10,-22,5,2,5,934,232,10),
        new Cuboid("l_phosphor0",-18,-4,-21,2,3,4,308,232,0),
        new Cuboid("l_inset1",-8,10,-14,5,2,5,0,233,10),
        new Cuboid("l_phosphor1",-18,-3,-13,2,3,4,22,233,0),
        new Cuboid("l_upper2",-12,14,-6,8,2,5,36,233,10),
        new Cuboid("l_inset2",-8,10,-6,5,2,5,64,233,10),
        new Cuboid("l_phosphor2",-18,-2,-5,2,3,4,86,233,0),
        new Cuboid("l_inset3",-8,10,2,5,2,5,454,233,10),
        new Cuboid("l_phosphor3",-18,-4,3,2,3,4,100,233,0),
        new Cuboid("l_upper4",-12,14,10,8,2,5,476,233,10),
        new Cuboid("l_inset4",-8,10,10,5,2,5,504,233,10),
        new Cuboid("l_phosphor4",-18,-3,11,2,3,4,526,233,0),
        new Cuboid("l_inset5",-8,10,18,5,2,5,540,233,10),
        new Cuboid("l_phosphor5",-18,-2,19,2,3,4,562,233,0),
        new Cuboid("r_upper0",4,14,-21,8,2,5,576,233,10),
        new Cuboid("r_inset0",3,10,-21,5,2,5,604,233,10),
        new Cuboid("r_phosphor0",16,-4,-20,2,3,4,626,233,0),
        new Cuboid("r_inset1",3,10,-13,5,2,5,640,233,10),
        new Cuboid("r_phosphor1",16,-3,-12,2,3,4,662,233,0),
        new Cuboid("r_upper2",4,14,-5,8,2,5,676,233,10),
        new Cuboid("r_inset2",3,10,-5,5,2,5,704,233,10),
        new Cuboid("r_phosphor2",16,-2,-4,2,3,4,726,233,0),
        new Cuboid("r_inset3",3,10,3,5,2,5,740,233,10),
        new Cuboid("r_phosphor3",16,-4,4,2,3,4,762,233,0),
        new Cuboid("r_upper4",4,14,11,8,2,5,776,233,10),
        new Cuboid("r_inset4",3,10,11,5,2,5,854,234,10),
        new Cuboid("r_phosphor4",16,-3,12,2,3,4,804,233,0),
        new Cuboid("r_inset5",3,10,19,5,2,5,876,234,10),
        new Cuboid("r_phosphor5",16,-2,20,2,3,4,344,235,0),
        new Cuboid("jet_lip",-8,-5,-50,16,5,2,358,235,0),
        new Cuboid("l_fringe0",-12,8,-21,2,4,2,986,231,0),
        new Cuboid("l_fringe1",-12,8,-13,2,4,2,396,235,0),
        new Cuboid("l_fringe2",-12,8,-5,2,4,2,406,235,0),
        new Cuboid("l_fringe3",-12,8,3,2,4,2,416,235,0),
        new Cuboid("l_fringe4",-12,8,11,2,4,2,426,235,0),
        new Cuboid("l_fringe5",-12,8,19,2,4,2,986,239,0),
        new Cuboid("r_fringe0",10,8,-20,2,4,2,996,239,0),
        new Cuboid("r_fringe1",10,8,-12,2,4,2,1006,239,0),
        new Cuboid("r_fringe2",10,8,-4,2,4,2,322,240,0),
        new Cuboid("r_fringe3",10,8,4,2,4,2,332,240,0),
        new Cuboid("r_fringe4",10,8,12,2,4,2,154,241,0),
        new Cuboid("r_fringe5",10,8,20,2,4,2,164,241,0),
        new Cuboid("l_tendril0",-11,6,-21,3,3,2,174,241,11),
        new Cuboid("l_curl0",-9,5,-20,2,2,3,186,241,11),
        new Cuboid("l_tendril1",-11,6,-13,3,3,2,198,241,11),
        new Cuboid("l_curl1",-9,5,-12,2,2,3,210,241,11),
        new Cuboid("l_tendril2",-11,6,-5,3,3,2,222,241,11),
        new Cuboid("l_curl2",-9,5,-4,2,2,3,234,241,11),
        new Cuboid("l_tendril3",-11,6,3,3,3,2,246,241,11),
        new Cuboid("l_curl3",-9,5,4,2,2,3,258,241,11),
        new Cuboid("l_tendril4",-11,6,11,3,3,2,308,241,11),
        new Cuboid("l_curl4",-9,5,12,2,2,3,436,241,11),
        new Cuboid("l_tendril5",-11,6,19,3,3,2,818,241,11),
        new Cuboid("l_curl5",-9,5,20,2,2,3,830,241,11),
        new Cuboid("l_nodule0",-23,2,-35,3,2,3,898,241,0),
        new Cuboid("l_nodule1",-23,9,-35,3,2,3,912,241,0),
        new Cuboid("r_tendril0",8,6,-20,3,3,2,842,241,11),
        new Cuboid("r_curl0",7,5,-19,2,2,3,926,241,11),
        new Cuboid("r_tendril1",8,6,-12,3,3,2,938,241,11),
        new Cuboid("r_curl1",7,5,-11,2,2,3,950,241,11),
        new Cuboid("r_tendril2",8,6,-4,3,3,2,962,241,11),
        new Cuboid("r_curl2",7,5,-3,2,2,3,974,241,11),
        new Cuboid("r_tendril3",8,6,4,3,3,2,0,242,11),
        new Cuboid("r_curl3",7,5,5,2,2,3,12,242,11),
        new Cuboid("r_tendril4",8,6,12,3,3,2,24,242,11),
        new Cuboid("r_curl4",7,5,13,2,2,3,36,242,11),
        new Cuboid("r_tendril5",8,6,20,3,3,2,48,242,11),
        new Cuboid("r_curl5",7,5,21,2,2,3,60,242,11),
        new Cuboid("r_nodule0",20,2,-35,3,2,3,72,242,0),
        new Cuboid("r_nodule1",20,9,-35,3,2,3,86,242,0),
        new Cuboid("jet_vane0",-8,-4,-51,3,3,2,100,242,13),
        new Cuboid("jet_vane1",-4,-4,-51,3,3,2,112,242,13),
        new Cuboid("jet_vane2",0,-4,-51,3,3,2,124,242,13),
        new Cuboid("jet_vane3",4,-4,-51,3,3,2,136,242,13)
    );
    /** Relative Y in model pixels; this is skin drift, not travel or game logic. */
    public static float wave(Cuboid b, float tick) {
        double a = tick * 2.0 * Math.PI / PERIOD;
        double mod = b.name().startsWith("l_") ? -0.12 : 0.12;
        return (float) switch (b.wave()) {
            case 0 -> 0.0;
            case 1 -> 0.50 * Math.sin(a * 2.0 - 1.7);
            case 2 -> 0.24 * Math.sin(a * 2.0 + 0.65 + mod);
            case 3 -> 0.48 * Math.sin(a * 2.0 + mod);
            case 4 -> 0.88 * Math.sin(a * 2.0 - 0.31 + mod);
            case 5 -> 1.23 * Math.sin(a * 2.0 - 0.66 + mod);
            case 6 -> 0.66 * Math.sin(a * 2.0 - 0.84 + mod);
            case 7 -> 1.02 * Math.sin(a * 2.0 - 1.21 + mod);
            case 8 -> 0.51 * Math.sin(a * 2.0 - 1.23 + mod);
            case 9 -> 0.89 * Math.sin(a * 2.0 - 1.64 + mod);
            case 10,12 -> 0;
            case 11 -> .4*Math.sin(a*3+mod+b.z()*.24);
            case 13 -> .12*Math.cos(a*5+b.x()*.54);
            default -> throw new IllegalArgumentException("Unknown fold");
        };
    }
    public static float hover(float tick) {
        return (float)(0.82 * Math.sin(tick * 2.0 * Math.PI / PERIOD));
    }
    public static float deltaX(Cuboid b,float open){
        if(b.wave()==10)return (b.name().startsWith("l_")?-1:1)*open*(3.75f+.6f*(float)Math.cos(b.z()*.34));
        return b.wave()==11?1.4f*open*(b.name().startsWith("l_")?1:-1):0;
    }
    public static float deltaY(Cuboid b,float age,float jet){
        return 2*(wave(b,age)+hover(age))+jet*((b.wave()==13?1.25f:0)+.42f*(float)Math.sin(age*1.87));
    }
}
