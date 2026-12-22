package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** A speculative museum miniature. Coordinates in pixels: y up, nose -z, sole y=0. */
public final class FluteBeastGeometry {
    private FluteBeastGeometry() {}
    public static final int SIZE=256;
    public record Box(String id, String paint, double x,double y,double z,int w,int h,int d,double rise) {}
    public record Face(Box box,int side,int u,int v,int width,int height,
                       double x,double y,double z,int ax,int ay,int az,int bx,int by,int bz,
                       int nx,int ny,int nz) {}
    private static final class Rig {
        final List<Box> parts=new ArrayList<>();
        void b(String id,String paint,double x,double y,double z,int w,int h,int d) {
            parts.add(new Box(id,paint,x,y,z,w,h,d,0));
        }
    }
    /** phase in turns, strength [0,1], time in ticks. Alternating tripod contacts. */
    public static List<Box> pose(double phase,double strength,double time) {
        var r=new Rig(); double g=Math.clamp(strength,0,1), a=phase*2*Math.PI;
        double lift=.24*Math.sin(time*Math.PI/18)+.15*g*Math.sin(2*a), bob=.19*Math.sin(time*Math.PI/18+.48);
        r.b("coat","wine",-6,5,-7,12,9,16);
        r.b("mane","berry",-5,14,-6,10,2,13);
        r.b("cape","rose",-4,16,-5,8,1,10);
        r.b("haunch","wine",-5,6,9,10,7,2);
        r.b("bobtail","honey",-2+Math.sin(time*Math.PI/18)*.8,9+bob,11,4,4,3);
        r.b("bobcap","cream",-1+Math.sin(time*Math.PI/18)*.8,13+bob,11,2,1,2);
        r.b("face","wine",-5,8+lift,-13,10,7,6);
        r.b("muzzle","honey",-3,8+lift,-15,6,3,2);
        r.b("chin","cream",-2,7+lift,-14,4,1,2);
        r.b("nose","ink",-2,10+lift,-16,4,1,1);
        r.b("bonnet","honey",-4,15+lift,-12,8,1,5);
        r.b("blaze","cream",-1,12+lift,-14,2,4,1);
        r.b("curl","cream",-2,16+lift,-13,4,1,3);
        for(int s:new int[]{-1,1}) {
            String k=s<0?"a_":"b_";
            r.b(k+"eye","eye",s<0?-5:3,11+lift,-14,2,2,1);
            r.b(k+"brow","mint",s<0?-5:2,13+lift,-14,3,1,1);
            r.b(k+"ruff","rose",s<0?-6:5,8+lift,-13,1,5,5);
            r.b(k+"tassel","honey",s<0?-6:4,6+lift,-12,2,2,3);
            double flick=.55*Math.sin(time*Math.PI/18+s*.7)+.22*g*Math.sin(a+s*.45);
            r.b(k+"earRoot","wine",s<0?-8:5,13+lift,-11,3,3,4);
            r.b(k+"earCup","honey",s<0?-11:8,14+lift+flick*.42,-11,3,4,6);
            r.b(k+"earFan","cream",s<0?-13:11,16+lift+flick,-9,2,4,6);
            r.b(k+"earTip","mint",s<0?-14:13,18+lift+flick,-7,1,3,5);
            r.b(k+"shawl","berry",s<0?-7:6,8,-6,1,6,14);
            for(int j=0;j<5;j++){
                int l=(new int[]{3,2,4,2,3})[j];
                r.b(k+"fringe"+j,j%2==0?"wine":"berry",s<0?-7:6,8-l,-6+3*j,1,l,2);
            }
            for(int i=0;i<3;i++){
                double p=a+(((s<0?1:0)+i)%2)*Math.PI, y=g*.67*Math.max(0,Math.sin(p));
                double z=-5+6*i+g*.73*Math.cos(p);
                r.b(k+"hip"+i,"plum",s<0?-5:2,3,-7+6*i,3,2,5);
                r.b(k+"cuff"+i,"honey",s<0?-5:2,2,-6+6*i,3,1,3);
                r.parts.add(new Box(k+"heel"+i,"plum",s<0?-5:2,1,z-1,3,1,3,y));
                // 足垫轮流抬起时足跟缩短以保持与踝部相接
                r.b(k+"pad"+i,"ink",s<0?-5:2,y,z-2,3,1,4);
            }
        }
        return List.copyOf(r.parts);
    }
    public static List<Face> faces(List<Box> boxes) {
        var out=new ArrayList<Face>(boxes.size()*6); int u=1,v=1,row=0;
        for(var b:boxes){
            double x=b.x,y=b.y+b.rise,z=b.z,X=x+b.w,Y=b.y+b.h,Z=z+b.d;
            double[][] sides={
                {X,Y,Z,0,0,-1,0,-1,0,1,0,0,b.d,b.h}, {x,Y,z,0,0,1,0,-1,0,-1,0,0,b.d,b.h},
                {x,Y,z,1,0,0,0,0,1,0,1,0,b.w,b.d}, {x,y,Z,1,0,0,0,0,-1,0,-1,0,b.w,b.d},
                {x,Y,Z,1,0,0,0,-1,0,0,0,1,b.w,b.h}, {X,Y,z,-1,0,0,0,-1,0,0,0,-1,b.w,b.h}};
            int i=0;
            for(double[] f:sides){
                int w=(int)f[12],h=(int)f[13];
                if(u+w>=SIZE){u=1;v+=row+2;row=0;}
                if(v+h>=SIZE) throw new IllegalStateException("Atlas overflow");
                out.add(new Face(b,i++,u,v,w,h,f[0],f[1],f[2],(int)f[3],(int)f[4],(int)f[5],
                    (int)f[6],(int)f[7],(int)f[8],(int)f[9],(int)f[10],(int)f[11]));
                u+=w+2;row=Math.max(row,h);
            }
        }
        return out;
    }
}
