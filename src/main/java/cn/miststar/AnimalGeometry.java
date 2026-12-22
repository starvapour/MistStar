package cn.miststar;

import java.util.List;

// Pixel-space geometry. The left and right wings share one mirrored profile.
// Each region starts at a 32 x 32 tile. Large deer parts span two tiles.
final class AnimalGeometry {
    static final float AUK_SCALE = .75F;
    record Box(int tile, float x, float y, float z, int w, int h, int d) {}
    record Part(String name, float x, float y, float z, Box... boxes) {}

    static final List<Part> AUK = List.of(
        new Part("body",0,19,0,
            new Box(0,-4,-3,-3.5F,8,6,7),
            new Box(1,-3,-2,-4.2F,6,5,2),
            new Box(15,-2.5F,-.8F,-4.46F,5,3,1),
            new Box(2,-3,2.5F,-3,6,1,6),
            new Box(2,-3,-2,3,6,4,2)),
        new Part("head",0,15.7F,-2,
            new Box(3,-3.5F,-3,-3,7,6,6),
            new Box(4,-2.5F,-3.6F,-2.5F,5,1,5),
            new Box(1,-3,-.45F,-3.22F,6,3,2),
            new Box(5,-1,.12F,-4.15F,2,1,1),
            new Box(14,-.5F,.37F,-4.45F,1,1,1)),
        new Part("eye",0,15.7F,-2,
            new Box(6,2.54F,-1.06F,-3.32F,1,1,1)),
        new Part("tail",0,18.3F,4,
            new Box(7,-2,-.5F,0,4,1,2),
            new Box(4,-1,-.4F,1.8F,2,1,1)),
        new Part("foot",1.65F,22,0,
            new Box(8,-.5F,0,-.4F,1,2,1),
            new Box(8,-1,1,-1.4F,2,1,1)),
        new Part("fold",3.6F,16.8F,0,
            new Box(9,0,0,-2.5F,1,4,6),
            new Box(10,.12F,.8F,2.5F,1,2,2),
            new Box(7,.18F,1.2F,4,1,1,1)),
        new Part("wing",3.4F,17,0,
            new Box(11,0,-.6F,-2.5F,7,1,5),
            new Box(4,7,-.5F,-1.5F,2,1,3),
            new Box(7,1,-.45F,2.5F,4,1,1),
            new Box(10,7,-.45F,1.5F,1,1,1)),
        new Part("vent",3.4F,17,0,
            new Box(12,4.7F,-.58F,-2.62F,2,1,1),
            new Box(13,5.1F,-.55F,2,1,1,1))
    );

    static final List<Part> DEER = List.of(
        new Part("body",0,2,0,
            new Box(0,-4,0,-7,8,8,14),
            new Box(2,-3,-1,-8.5F,6,4,6)),
        new Part("neck",0,2,0,
            new Box(2,-3,-4,-8.5F,6,4,6),
            new Box(2,-2,-7,-10,4,6,5)),
        new Part("head",0,-5,-8,
            new Box(2,-2.5F,-2.5F,-5,5,5,6),
            new Box(3,-2,-.2F,-8,4,3,4),
            new Box(7,-1.5F,.5F,-8.4F,3,2,1)),
        new Part("antler",0,-5,-8,
            new Box(7,1.65F,-1.25F,-5.2F,1,1,1),
            new Box(2,2,-2,-1.5F,3,1,2),
            new Box(3,4,-2.8F,-1.6F,2,1,2),
            new Box(4,1.1F,-5,-2.7F,2,3,2),
            new Box(4,2.2F,-6,-2.4F,4,2,2),
            new Box(4,5,-8,-2.2F,2,3,2),
            new Box(4,6,-9,-2,4,2,2),
            new Box(5,9,-12,-1.7F,1,4,1),
            new Box(5,10,-13,-1.7F,1,2,1),
            new Box(5,6.2F,-13,-1.5F,1,5,1),
            new Box(5,3.5F,-10,-2,1,5,1),
            new Box(5,2.5F,-11,-2,1,2,1),
            new Box(4,4.1F,-7,-4.3F,1,2,3),
            new Box(5,4.1F,-9,-4.5F,1,3,1)),
        new Part("ruff",0,2,0,
            new Box(8,-5,-1,-7.6F,10,7,15)),
        new Part("ruffNeck",0,2,0,
            new Box(8,-4,-4.4F,-9.1F,8,5,7),
            new Box(8,-3,-6.4F,-10.2F,6,4,6)),
        new Part("ruffChest",0,2,0,
            new Box(10,-3.5F,-1,-9.8F,7,6,3),
            new Box(10,-2.5F,4,-9.2F,5,3,2),
            new Box(10,-1.5F,6,-8.8F,3,2,2)),
        new Part("plume",0,2,0,
            new Box(10,4.22F,2,-7.9F,1,5,5),
            new Box(10,4.13F,3,-3,1,4,4),
            new Box(10,4.05F,3.6F,1,1,3,4),
            new Box(10,4.1F,2.4F,5,1,4,2)),
        new Part("plumeNeck",0,2,0,
            new Box(10,3.3F,-2.8F,-9.3F,1,6,4),
            new Box(10,2.28F,-.5F,-10.3F,1,5,2)),
        new Part("fore",2.7F,8,-5,
            new Box(6,-1.5F,-1,-1.5F,3,6,3)),
        new Part("shin",2.7F,8,-5,
            new Box(6,-1,5,-1,2,9,2)),
        new Part("rear",2.7F,8,5,
            new Box(6,-1.5F,-1,-2,3,6,4),
            new Box(6,-1,5,-.5F,2,4,2),
            new Box(6,-1,9,-1,2,5,2)),
        new Part("hoofF",2.7F,8,-5,new Box(11,-1,14,-2,2,2,3)),
        new Part("hoofR",2.7F,8,5,new Box(11,-1,14,-2,2,2,3)),
        new Part("tail",0,3,6.7F,new Box(3,-1,-.5F,0,2,2,3))
    );

    // Lean around the rear hips, then fold the neck at the shoulder.
    record Graze(float lean,float neck,float shoulderY,float shoulderZ,float headY,float headZ,float step,float lower) {}
    static Graze grazing(float amount) {
        float lean=.54F*amount, neck=2.50F*amount;
        float c=(float)Math.cos(lean),s=(float)Math.sin(lean);
        float y=8-6*c+12*s,z=5-6*s-12*c;
        float step=1.27F*amount;
        float lower=(float)Math.acos(Math.min(1,(16-10*s-5*Math.cos(step))/11));
        return new Graze(lean,neck,y,z,y-7*(float)Math.cos(neck)+(float)Math.sin(neck),
                z-7*(float)Math.sin(neck)-(float)Math.cos(neck),step,lower);
    }

    static boolean paired(String name) {
        return !name.equals("body") && !name.equals("head") && !name.equals("tail") && !name.startsWith("ruff") && !name.equals("neck");
    }
}
