package cn.miststar;

import org.joml.Matrix4f;

/** Local cuboids and matching skin nets for the articulated marine models. */
final class PelagicArt {
    private PelagicArt() {}

    static void whale(PelagicBoxes out,Matrix4f[] joints) {
        out.box(joints[0],-23,-17,-42,46,34,62,0,4);
        out.box(joints[0],-21,-14,-90,42,18,48,216,4);
        out.box(joints[0],-20,4,-89,40,11,47,0,100);
        out.box(joints[1],-17,-13,16,34,26,32,174,100);
        out.box(joints[2],-10,-9,45,20,18,29,306,100);
        out.box(joints[0],-18,-18,-78,36,5,36,0,158);
        out.box(joints[4],-47,4,-36,26,6,25,144,158);
        out.box(joints[5],21,4,-36,26,6,25,246,158);
        out.box(joints[3],-7,-5,72,14,10,16,348,158);
        out.box(joints[6],-32,-3,73,29,6,20,408,158);
        out.box(joints[7],3,-3,73,29,6,20,0,199);
        out.box(joints[0],-3,-26,5,6,10,15,98,199);
        out.box(joints[4],-64,5,-31,17,4,16,140,199);
        out.box(joints[5],47,5,-31,17,4,16,206,199);
        out.box(joints[6],-47,-2,78,15,4,14,272,199);
        out.box(joints[7],32,-2,78,15,4,14,330,199);
        out.box(joints[0],-2,-30,11,4,5,10,388,199);
    }

    static void calf(PelagicBoxes out,Matrix4f[] joints) {
        out.box(joints[0],-21,-16,-27,42,32,39,0,4);
        out.box(joints[0],-19,-15,-59,38,19,32,162,4);
        out.box(joints[1],-15,-12,9,30,24,20,302,4);
        out.box(joints[0],-18,4,-58,36,11,31,0,75);
        out.box(joints[2],-10,-8,27,20,16,18,134,75);
        out.box(joints[0],-16,-19,-52,32,5,25,210,75);
        out.box(joints[4],-39,4,-24,20,6,19,324,75);
        out.box(joints[5],19,4,-24,20,6,19,402,75);
        out.box(joints[3],-6,-5,43,12,10,11,0,117);
        out.box(joints[0],-3,-23,1,6,8,12,46,117);
        out.box(joints[6],-23,-3,44,20,6,14,82,117);
        out.box(joints[7],3,-3,44,20,6,14,150,117);
        out.box(joints[4],-51,5,-20,12,4,13,218,117);
        out.box(joints[5],39,5,-20,12,4,13,268,117);
        out.box(joints[6],-34,-2,47,11,4,10,318,117);
        out.box(joints[7],23,-2,47,11,4,10,360,117);
    }

    static void maw(PelagicBoxes out,Matrix4f[] joints) {
        out.box(joints[0],-12,-11,-12,24,22,15,0,4);
        out.box(joints[2],-2,-9,11,4,18,10,78,4);
        out.box(joints[1],-8,-7,1,16,14,12,106,4);
        out.box(joints[3],-11,-9,-19,1,18,7,162,4);
        out.box(joints[3],10,-9,-19,1,18,7,178,4);
        out.box(joints[3],-10,-9,-17,20,18,5,194,4);
        out.box(joints[8],-12,-5,-20,9,10,4,0,41);
        out.box(joints[9],3,-5,-20,9,10,4,26,41);
        out.box(joints[0],-2,-15,-3,4,5,7,52,41);
        out.box(joints[4],-12,-13,-20,24,4,8,74,41);
        out.box(joints[5],-12,9,-20,24,4,8,138,41);
        out.box(joints[6],-19,2,-5,8,2,9,202,41);
        out.box(joints[7],11,2,-5,8,2,9,0,55);
    }

    static void wind(PelagicBoxes out,Matrix4f[] joints) {
        out.box(joints[0],-5,-2,-10,10,5,17,0,4);
        out.box(joints[0],-4,-2,-19,8,4,9,54,4);
        out.box(joints[7],-3,-1,6,6,3,8,88,4);
        out.box(joints[7],-5,0,13,4,1,7,0,26);
        out.box(joints[7],1,0,13,4,1,7,22,26);
        out.box(joints[1],-21,0,-10,17,1,5,44,26);
        out.box(joints[2],4,0,-10,17,1,5,0,34);
        out.box(joints[3],-19,0,-3,15,1,5,44,34);
        out.box(joints[4],4,0,-3,15,1,5,84,34);
        out.box(joints[5],-16,0,4,12,1,4,0,40);
        out.box(joints[6],4,0,4,12,1,4,32,40);
        out.box(joints[1],-17,0,-5,13,1,1,64,40);
        out.box(joints[2],4,0,-5,13,1,1,92,40);
        out.box(joints[3],-15,0,2,11,1,1,0,45);
        out.box(joints[4],4,0,2,11,1,1,24,45);
        out.box(joints[5],-12,0,8,8,1,1,48,45);
        out.box(joints[6],4,0,8,8,1,1,66,45);
    }
}
