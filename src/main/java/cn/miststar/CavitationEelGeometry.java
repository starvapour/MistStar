package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Client-independent art. +Y up, nose toward -Z; one unit is 1/16 block.
 * The movement parameters describe a pose only, not game AI or a spawn event. */
public final class CavitationEelGeometry {
    private CavitationEelGeometry() {}
    public static final int ATLAS=256;
    public static final double UNIT=1.0/16;
    public record V(double x, double y, double z) {
        public V plus(V a){return new V(x+a.x,y+a.y,z+a.z);}
        public V minus(V a){return new V(x-a.x,y-a.y,z-a.z);}
        public V times(double d){return new V(x*d,y*d,z*d);}
        public V cross(V a){return new V(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
        public double dot(V a){return x*a.x+y*a.y+z*a.z;}
        public double norm(){return Math.sqrt(dot(this));}
        V yaw(double a){return new V(x*Math.cos(a)+z*Math.sin(a),y,z*Math.cos(a)-x*Math.sin(a));}
        V pitch(double p){return new V(x,y*Math.cos(p)-z*Math.sin(p),y*Math.sin(p)+z*Math.cos(p));}
    }
    private static final V X=new V(1,0,0), Y=new V(0,1,0), Z=new V(0,0,1);
    public record Box(String name,V center,V x,V y,V z,double w,double h,double d) {
        V axis(int f){return switch(f){case 0,1->x;case 2,3->y;case 4,5->z;default->throw new IllegalArgumentException();};}
        public V normal(int f){return (f&1)==0?axis(f):axis(f).times(-1);}
        // Winding: UV top-left, bottom-left, bottom-right, top-right.
        public V corner(int f,int k){
            var xyz=new double[12];
            corners(f,xyz);
            return new V(xyz[3*k],xyz[3*k+1],xyz[3*k+2]);
        }
        void corners(int f,double[] xyz){
            switch(f){
                case 0,1->plane(xyz,x,f==0?w*.5:-w*.5,z,f==0?d*.5:-d*.5,y,h*.5);
                case 2,3->plane(xyz,y,f==2?h*.5:-h*.5,x,-w*.5,z,f==2?-d*.5:d*.5);
                case 4,5->plane(xyz,z,f==4?d*.5:-d*.5,x,f==4?-w*.5:w*.5,y,h*.5);
                default->throw new IllegalArgumentException();
            }
        }
        // 先定面心再分左右两边，每个方向保持原有的轴相加次序
        private void plane(double[] out,V p,double a,V q,double b,V r,double c){
            component(out,0,center.x+p.x*a,q.x*b,r.x*c);
            component(out,1,center.y+p.y*a,q.y*b,r.y*c);
            component(out,2,center.z+p.z*a,q.z*b,r.z*c);
        }
        private static void component(double[] out,int i,double origin,double u,double v){
            double left=origin+u,right=origin-u;
            out[i]=left+v;out[i+3]=left-v;out[i+6]=right-v;out[i+9]=right+v;
        }
        public int uSize(int f){return Math.max(2,(int)Math.ceil((f<2?d:w)*1.5));}
        public int vSize(int f){return Math.max(2,(int)Math.ceil((f==2||f==3?d:h)*1.5));}
        Box move(V offset,double pitch){return new Box(name,center.plus(offset).pitch(pitch),
            x.pitch(pitch),y.pitch(pitch),z.pitch(pitch),w,h,d);}
    }
    private static final class Body {
        final List<Box> boxes=new ArrayList<>(48);
        final double tiltCos,tiltSin;
        V base=new V(0,0,0),right,up,forward;
        double yawCos,yawSin,pitchCos,pitchSin;

        Body(double tilt){
            tiltCos=Math.cos(tilt);tiltSin=Math.sin(tilt);
            orient(0,0);
        }
        // 脊柱同一节的躯干和冠脊共享三轴，独立转动的鳍片才另算侧向和前向
        void orient(double yaw,double pitch){
            yawCos=Math.cos(yaw);yawSin=Math.sin(yaw);
            pitchCos=Math.cos(pitch);pitchSin=Math.sin(pitch);
            right=tilt(rot(X));
            up=tilt(rot(Y));
            forward=tilt(rot(Z));
        }
        V rot(V a){
            double y=a.y*pitchCos-a.z*pitchSin,z=a.y*pitchSin+a.z*pitchCos;
            return new V(a.x*yawCos+z*yawSin,y,z*yawCos-a.x*yawSin);
        }
        V tilt(V a){return new V(a.x,a.y*tiltCos-a.z*tiltSin,a.y*tiltSin+a.z*tiltCos);}
        void box(String id,double x,double y,double z,double w,double h,double d){
            box(id,x,y,z,w,h,d,0);
        }
        void box(String id,double x,double y,double z,double w,double h,double d,double spin){
            var c=base.plus(rot(new V(x,y,z))).plus(CENTER);
            boxes.add(new Box(id,tilt(c),spin==0?right:tilt(rot(X.yaw(spin))),up,
                    spin==0?forward:tilt(rot(Z.yaw(spin))),w,h,d));
        }
        void vane(int sign,int index,double spread,double baseWidth){
            // A swept, three-step fan. All steps rotate about the same shoulder.
            double angle=-sign*(1.23-.92*spread);
            double radial=sign*RADIAL[index];
            double travel=TRAVEL[index];
            V p=new V(radial,0,travel).yaw(angle);
            box((sign>0?"starboard":"port")+index,sign*(baseWidth*.5-.78)+p.x,-.37-index*.12,2.5+p.z,
                VANE_W[index],VANE_H[index],VANE_D[index],angle);
        }
    }
    private static final V CENTER=new V(0,0,-32.5);
    private static final double[] RADIAL={1.85,5.10,7.85},TRAVEL={0,.4,.85};
    private static final double[] VANE_W={4.7,3.65,2.55},VANE_H={.98,.82,.64},VANE_D={5.1,4.3,2.45};
    private static final double[] WIDTH={7.8,7.28,6.7,6.1,5.5,4.92,4.28,3.56,2.80,2.12,1.50};
    private static final double[] HEIGHT={6.9,6.5,6.08,5.7,5.20,4.8,4.36,3.78,3.15,2.55,1.92};
    private static double clamp(double v){return Math.max(0,Math.min(1,v));}
    /** phase: radians, spread/burst: 0..1, tilt: radians; grounded = lower to display surface only. */
    public static List<Box> pose(double phase,double spread,double burst,double tilt,boolean grounded){
        if(!Double.isFinite(phase+spread+burst+tilt))throw new IllegalArgumentException("pose");
        spread=clamp(spread);burst=clamp(burst);
        Body b=new Body(tilt);
        b.box("skull",0,.2,-3.70,8.12,6.28,8.32);
        b.box("snout",0,.16,-9.3,6.88,4.32,4.2);
        b.box("lip",0,.03,-11.9,5.48,2.77,1.77);
        b.box("jaw",0,-2.17,-8.43,6.34,1.32,7.78);
        b.box("chin",0,-2.85,-4.70,5.20,1.0,6.35);
        for(int s:new int[]{-1,1}) {
            String side=s<0?"L":"R";
            b.box("eye"+side,s*4.0,1.20,-6.02,.63,2.14,2.33);
            b.box("brow"+side,s*3.84,2.4,-5.65,.85,.6,3.58);
            b.box("operculum"+side,s*4.04,-.16,-1.45,.57,3.79,2.2);
            b.box("nostril"+side,s*2.16,2.31,-9.83,1.0,.44,1.35);
        }
        for(int i=0;i<WIDTH.length;i++){
            double t=(i+1)/11.0, len=i<9?7:6;
            b.orient((.083+.52*t)*Math.sin(phase-.65*i)*(1-.68*burst),
                    (.016+.053*t)*Math.cos(phase-.47*i)+Math.sin(t*Math.PI)*(.17*spread-.08*burst));
            double w=WIDTH[i],h=HEIGHT[i];
            b.box("trunk"+i,0,0,len*.5,w,h,len+.94);
            if(i==0) for(int s:new int[]{-1,1})for(int j=0;j<3;j++)b.vane(s,j,spread,w);
            if(i>=1){
                double a=(i<3?.92:i<7?1.30:i<9?1.72:2.1);
                b.box("crest"+i,0,h*.5+a*.5-.37,len*.5,Math.max(.52,1.55-.09*i),a,len+.83);
            }
            if(i>=5){
                double a=.62+.26*(i-5);
                b.box("keel"+i,0,-h*.5-a*.5+.28,len*.5,1.28-.07*i,a,len+.75);
            }
            if(i==10){
                b.box("pennant",0,.18,len+1.22,.65,3.59,3.45);
                b.box("pennantTip",0,.37,len+3.47,.45,1.92,1.78);
            }
            b.base=b.base.plus(b.rot(new V(0,0,len)));
        }
        if(grounded){
            double low=Double.POSITIVE_INFINITY;
            for(Box m:b.boxes)
                low=Math.min(low,m.center.y-(Math.abs(m.x.y)*m.w+Math.abs(m.y.y)*m.h+Math.abs(m.z.y)*m.d)*.5);
            V raise=Y.times(-low);
            b.boxes.replaceAll(box->box.move(raise,0));
        }
        return List.copyOf(b.boxes);
    }
    public record UV(int u,int v,int w,int h){
        public float s(int k){return (u+(k<2?.03f:w-.03f))/ATLAS;}
        public float t(int k){return (v+(k==0||k==3?.03f:h-.03f))/ATLAS;}
    }
    public static final List<UV> ATLAS_MAP=map();
    private static List<UV> map(){
        int u=1,v=1,row=0; List<UV> list=new ArrayList<>();
        for(Box b:pose(0,0,0,0,false))for(int f=0;f<6;f++){
            int w=b.uSize(f),h=b.vSize(f);
            if(u+w+1>ATLAS){u=1;v+=row+2;row=0;}
            if(v+h+1>ATLAS)throw new IllegalStateException("UV overflow");
            list.add(new UV(u,v,w,h));u+=w+2;row=Math.max(row,h);
        }
        return List.copyOf(list);
    }
}
