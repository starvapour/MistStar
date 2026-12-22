package cn.miststar.client.model;

import java.util.ArrayList;
import java.util.List;

/** Walking, resting and terminal brood poses. Y up, -Z forward, ground at 0, units 1/16 block. */
public final class SeaChaffBugGeometry {
    private SeaChaffBugGeometry() {}
    public static final int FRAMES=48, ATLAS=256;
    public record Box(String id, String swatch, float x, float y, float z, float w, float h, float d) {
        public float edge(int axis, boolean upper) {
            return switch(axis) {
                case 0 -> x + (upper?w:0);
                case 1 -> y + (upper?h:0);
                case 2 -> z + (upper?d:0);
                default -> throw new IllegalArgumentException();
            };
        }
    }
    private static final class Shell {
        final ArrayList<Box> parts=new ArrayList<>();
        void box(String id, String color, double x, double y, double z, double w, double h, double d) {
            parts.add(new Box(id,color,(float)x,(float)y,(float)z,(float)w,(float)h,(float)d));
        }
        void pair(int sign, String id, String color, double x, double y, double z, double w, double h, double d) {
            box((sign<0?"left_":"right_")+id,color,sign<0?-x-w:x,y,z,w,h,d);
        }
    }
    // Each side of each box occupies its own 8x8 tile, with one texel of edge extrusion.
    public static int uvX(int index, int face) {return ((6*index+face)%25)*10+1;}
    public static int uvY(int index, int face) {return ((6*index+face)/25)*10+1;}
    private static List<Box> assemble(int frame,int state) {
        Shell b=new Shell();
        double t=2*Math.PI*frame/FRAMES;
        double pulse=.5-.5*Math.cos(2*t);
        boolean brooding=state==2;
        double y=brooding?1.54+.25*pulse:2.15+0.085*Math.cos(2*t);
        double brood=brooding?.38+.39*pulse:0;
        // Belly, tapered cowl and nested chaff plates. Nothing is a separate floating ornament.
        b.box("belly","belly",-3,y,-4,6,2,9);
        b.box("face","face",-2.75,y+.25,-6.75,5.5,2.75,2.75);
        b.box("visor","copper",-2.5,y+3,-6.25,5,.625,2.25);
        b.box("snout","jaw",-1,y+.5,-7.25,2,1,.5);
        b.box("tail","belly",-2,y+.55,5,4,1.45,1.35);
        double[] widths={3.25,4,4,3.5,2.5};
        double[] heights={2,2.6,2.9,2.5,1.6};
        String[] ochres={"bronze","copper","bran","copper","bronze"};
        for(int k=0;k<5;k++){
            double z=-4+2*k, w=widths[k]+brood*Math.max(0,k-1)*.36, h=heights[k]+brood*Math.max(0,k-1)*.38;
            b.box("shield"+k,ochres[k],-w,y+2,z,w*2,h,2);
            b.box("keel"+k,"honey",-.6,y+2+h,z,1.2,.4,1.7);
            for (int s:new int[]{-1,1}){
                b.pair(s,"scale"+k, k==2?"honey":"bran",.6,y+2+h,z+.25,w-1.05,.275,1.25);
                b.pair(s,"fringe"+k,"edge",w,y+2.4,z+.25,.375,.675,1.5);
            }
        }
        for (int s:new int[]{-1,1}){
            b.pair(s,"lens","lens",1.15,y+1,-7,1.425,1.55,.25);
            b.pair(s,"glint","glint",s>0?1.3:1.95,y+1.875,-7.125,.45,.45,.125);
            b.pair(s,"palp","copper",.1,y+.275,-7.625,.8,.65,.375);
            double reach=brooding?-.32+.06*Math.sin(t*s):Math.sin(t*s+.7)*.355;
            b.pair(s,"feelerRoot","edge",2,y+3.625,-6.2,.4,.9,.45);
            b.pair(s,"feelerStem","jaw",2,y+4.125,-7.65,.4,.4,1.45);
            b.pair(s,"feelerBar","jaw",2,y+4.125,-8.1,1.25+reach,.4,.45);
            b.pair(s,"feelerTip","honey",3.25+reach,y+3.925,-8.4,.65,.8,.95);
            for(int i=0;i<3;i++){
                double phase=(state==1?t:0)+((i%2==0)==(s>0)?0:Math.PI);
                double z=-3.25+i*3.25+(state==1?.32*Math.cos(phase):0);
                double lift=state==1?.64*Math.max(0,Math.sin(phase)):0;
                double k=(i==1?4.95:4.35)+(brooding?.38:0);
                b.pair(s,"coxa"+i,"belly",3,y+.35,z-.45,k-3,.9,.9);
                b.pair(s,"joint"+i,"bronze",k,y+.1,z-.5,.85,1.3,1);
                b.pair(s,"shin"+i,"jaw",k+.12,.45+lift,z-.28,.62,y-.35-lift,.56);
                b.pair(s,"foot"+i,"edge",k+.12,lift,z-.7,.95,.45,1.3);
            }
        }
        if (b.parts.size()*6>625) throw new IllegalStateException("atlas capacity");
        return List.copyOf(b.parts);
    }
    private static final List<List<Box>> CYCLE=java.util.stream.IntStream.range(0,3*FRAMES)
            .mapToObj(n->assemble(n%FRAMES,n/FRAMES)).toList();
    public static List<Box> pose(int frame,int state){ return CYCLE.get(FRAMES*state+Math.floorMod(frame,FRAMES)); }
}
