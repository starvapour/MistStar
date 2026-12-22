package cn.miststar;

/** 树焟贴树面为局部 Z=0，三处肉瓣仅沿树皮法线起伏。 */
public final class NeedleTreeParasiteGeometry {
    private NeedleTreeParasiteGeometry() {}
    static final int ATLAS=32;
    static final float SCALE=.36f/16;
    record Layer(float base,float sin,float cos) {}
    record Point(float x,float y,int layer,float u,float v) {}
    record Face(Point a,Point b,Point c,Point d,int nx,int ny,int nz) {}
    private static final int FRONT=0,SEAT=1,LEFT=2,RIGHT=3,TOP=4,BOTTOM=5;

    private static Point point(int x,int y,int h,float u,float v) {
        return new Point((-7.994f+17.528f*x/9)*SCALE,(-12.3795f+22.044f*y/11)*SCALE,h,u/ATLAS,v/ATLAS);
    }

    private static Face face(int side,int x,int y,int X,int Y,int z,int Z) {
        float pad=.015625f;
        if (side==FRONT || side==SEAT) {
            boolean front=side==FRONT;
            float u=(front?2*x:21+x)+pad,v=(front?2*y:y)+pad;
            float U=(front?2*X:21+X)-pad,V=(front?2*Y:Y)-pad;
            var a=point(x,y,z,u,v);
            var b=point(x,Y,z,u,V);
            var c=point(X,Y,z,U,V);
            var d=point(X,y,z,U,v);
            return front?new Face(a,b,c,d,0,0,-1):new Face(d,c,b,a,0,0,1);
        }
        float u=2*(x==X?y:x)+pad,U=2*(x==X?Y:X)-pad;
        float v=24+z+pad,V=24+Z-pad;
        var a=point(x,y,z,u,v);
        var b=point(X,Y,z,U,v);
        var c=point(X,Y,Z,U,V);
        var d=point(x,y,Z,u,V);
        return switch(side) {
            case LEFT -> new Face(a,b,c,d,-1,0,0);
            case RIGHT -> new Face(d,c,b,a,1,0,0);
            case TOP -> new Face(d,c,b,a,0,-1,0);
            default -> new Face(a,b,c,d,0,1,0);
        };
    }

    private static final Layer[] LAYERS={
        new Layer(0f,0f,0f),
        new Layer(1.35f,0.04f,0f),
        new Layer(2.68f,0.1f,0.05f),
        new Layer(3.94f,0.08f,-0.16f),
        new Layer(4.88f,-0.12f,-0.29f),
        new Layer(5.7f,0.12f,-0.3f),
        new Layer(6.508f,0.29f,0.13f)
    };
    static final Face[] FACES={
        face(FRONT,3,0,5,1,1,1),
        face(FRONT,2,1,3,2,1,1),
        face(FRONT,3,1,6,2,2,2),
        face(FRONT,1,2,2,3,2,2),
        face(FRONT,2,2,5,3,3,3),
        face(FRONT,5,2,6,3,2,2),
        face(FRONT,6,2,7,3,1,1),
        face(FRONT,1,3,2,6,3,3),
        face(FRONT,2,3,5,4,5,5),
        face(FRONT,5,3,6,4,3,3),
        face(FRONT,6,3,7,4,2,2),
        face(FRONT,7,3,8,4,1,1),
        face(FRONT,0,4,1,6,1,1),
        face(FRONT,2,4,4,5,5,5),
        face(FRONT,4,4,5,5,3,3),
        face(FRONT,5,4,6,5,2,2),
        face(FRONT,6,4,8,8,6,6),
        face(FRONT,2,5,3,6,3,3),
        face(FRONT,3,5,5,6,2,2),
        face(FRONT,5,5,6,7,6,6),
        face(FRONT,8,5,9,7,1,1),
        face(FRONT,1,6,2,10,2,2),
        face(FRONT,2,6,3,7,1,1),
        face(FRONT,3,6,4,7,2,2),
        face(FRONT,4,6,5,7,3,3),
        face(FRONT,0,7,1,8,1,1),
        face(FRONT,2,7,3,8,2,2),
        face(FRONT,3,7,5,9,4,4),
        face(FRONT,5,7,6,9,3,3),
        face(FRONT,8,7,9,8,2,2),
        face(FRONT,2,8,3,10,4,4),
        face(FRONT,6,8,8,9,2,2),
        face(FRONT,3,9,4,10,4,4),
        face(FRONT,4,9,6,10,2,2),
        face(FRONT,7,9,8,10,1,1),
        face(FRONT,2,10,3,11,1,1),
        face(FRONT,4,10,6,11,1,1),
        face(SEAT,3,0,5,10,0,0),
        face(SEAT,2,1,3,11,0,0),
        face(SEAT,5,1,6,11,0,0),
        face(SEAT,1,2,2,10,0,0),
        face(SEAT,6,2,7,9,0,0),
        face(SEAT,7,3,8,10,0,0),
        face(SEAT,0,4,1,6,0,0),
        face(SEAT,8,5,9,8,0,0),
        face(SEAT,0,7,1,8,0,0),
        face(SEAT,4,10,5,11,0,0),
        face(LEFT,3,0,3,1,0,1),
        face(LEFT,2,1,2,2,0,1),
        face(LEFT,3,1,3,2,1,2),
        face(LEFT,1,2,1,3,0,2),
        face(LEFT,2,2,2,3,2,3),
        face(LEFT,1,3,1,4,0,3),
        face(LEFT,2,3,2,5,3,5),
        face(LEFT,0,4,0,6,0,1),
        face(LEFT,1,4,1,6,1,3),
        face(LEFT,6,4,6,5,2,6),
        face(LEFT,5,5,5,6,2,6),
        face(LEFT,1,6,1,7,0,2),
        face(LEFT,3,6,3,7,1,2),
        face(LEFT,4,6,4,7,2,3),
        face(LEFT,5,6,5,7,3,6),
        face(LEFT,0,7,0,8,0,1),
        face(LEFT,1,7,1,8,1,2),
        face(LEFT,3,7,3,8,2,4),
        face(LEFT,6,7,6,8,3,6),
        face(LEFT,1,8,1,10,0,2),
        face(LEFT,2,8,2,10,2,4),
        face(LEFT,7,9,7,10,0,1),
        face(LEFT,2,10,2,11,0,1),
        face(LEFT,4,10,4,11,0,1),
        face(RIGHT,5,0,5,1,0,1),
        face(RIGHT,6,1,6,2,0,2),
        face(RIGHT,5,2,5,3,2,3),
        face(RIGHT,6,2,6,3,1,2),
        face(RIGHT,7,2,7,3,0,1),
        face(RIGHT,5,3,5,4,3,5),
        face(RIGHT,6,3,6,4,2,3),
        face(RIGHT,7,3,7,4,1,2),
        face(RIGHT,8,3,8,4,0,1),
        face(RIGHT,4,4,4,5,3,5),
        face(RIGHT,5,4,5,5,2,3),
        face(RIGHT,8,4,8,5,0,6),
        face(RIGHT,3,5,3,6,2,3),
        face(RIGHT,8,5,8,7,1,6),
        face(RIGHT,9,5,9,7,0,1),
        face(RIGHT,2,6,2,7,1,2),
        face(RIGHT,5,7,5,9,3,4),
        face(RIGHT,8,7,8,8,2,6),
        face(RIGHT,9,7,9,8,0,2),
        face(RIGHT,6,8,6,9,2,3),
        face(RIGHT,8,8,8,9,0,2),
        face(RIGHT,4,9,4,10,2,4),
        face(RIGHT,6,9,6,10,0,2),
        face(RIGHT,8,9,8,10,0,1),
        face(RIGHT,3,10,3,11,0,1),
        face(RIGHT,6,10,6,11,0,1),
        face(TOP,3,0,5,0,0,1),
        face(TOP,2,1,3,1,0,1),
        face(TOP,3,1,5,1,1,2),
        face(TOP,5,1,6,1,0,2),
        face(TOP,1,2,2,2,0,2),
        face(TOP,2,2,3,2,1,3),
        face(TOP,3,2,5,2,2,3),
        face(TOP,6,2,7,2,0,1),
        face(TOP,1,3,2,3,2,3),
        face(TOP,2,3,5,3,3,5),
        face(TOP,5,3,6,3,2,3),
        face(TOP,6,3,7,3,1,2),
        face(TOP,7,3,8,3,0,1),
        face(TOP,0,4,1,4,0,1),
        face(TOP,6,4,7,4,2,6),
        face(TOP,7,4,8,4,1,6),
        face(TOP,5,5,6,5,2,6),
        face(TOP,8,5,9,5,0,1),
        face(TOP,4,6,5,6,2,3),
        face(TOP,0,7,1,7,0,1),
        face(TOP,2,7,3,7,1,2),
        face(TOP,3,7,4,7,2,4),
        face(TOP,4,7,5,7,3,4),
        face(TOP,8,7,9,7,1,2),
        face(TOP,2,8,3,8,2,4),
        face(BOTTOM,4,4,5,4,3,5),
        face(BOTTOM,5,4,6,4,2,3),
        face(BOTTOM,2,5,3,5,3,5),
        face(BOTTOM,3,5,4,5,2,5),
        face(BOTTOM,4,5,5,5,2,3),
        face(BOTTOM,0,6,1,6,0,1),
        face(BOTTOM,1,6,2,6,2,3),
        face(BOTTOM,2,6,3,6,1,3),
        face(BOTTOM,5,7,6,7,3,6),
        face(BOTTOM,0,8,1,8,0,1),
        face(BOTTOM,6,8,8,8,2,6),
        face(BOTTOM,8,8,9,8,0,2),
        face(BOTTOM,4,9,5,9,2,4),
        face(BOTTOM,5,9,6,9,2,3),
        face(BOTTOM,6,9,7,9,0,2),
        face(BOTTOM,7,9,8,9,1,2),
        face(BOTTOM,1,10,2,10,0,2),
        face(BOTTOM,2,10,3,10,1,4),
        face(BOTTOM,3,10,4,10,0,4),
        face(BOTTOM,4,10,6,10,1,2),
        face(BOTTOM,7,10,8,10,0,1),
        face(BOTTOM,2,11,3,11,0,1),
        face(BOTTOM,4,11,6,11,0,1)
    };

    static float[] depths(float age,float motion) {
        double phase=age%68*(Math.PI*2/68);
        float sin=motion*(float)Math.sin(phase),cos=motion*(float)Math.cos(phase);
        float[] z=new float[LAYERS.length];
        for (int i=1;i<z.length;i++) {
            var layer=LAYERS[i];
            z[i]=-(layer.base+layer.sin*sin+layer.cos*cos)*SCALE;
        }
        return z;
    }
}
