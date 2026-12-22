package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Ground-relative boxes and articulated cheek locks. All coordinates are in fur texels, +Y up. */
final class RosebandKitGeometry {
    static final double UNIT=.02875;
    static final int ATLAS=128;
    record V(double x,double y,double z){
        V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        V sub(V b){return new V(x-b.x,y-b.y,z-b.z);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        V unit(){double r=Math.sqrt(x*x+y*y+z*z);return new V(x/r,y/r,z/r);}
        V roll(double a){return new V(x*Math.cos(a)-y*Math.sin(a),x*Math.sin(a)+y*Math.cos(a),z);}
        V pitch(double a){return new V(x,y*Math.cos(a)-z*Math.sin(a),y*Math.sin(a)+z*Math.cos(a));}
    }
    record Face(V a,V b,V c,V d,int u,int v,int w,int h,String kind){}
    private final ArrayList<Face> faces=new ArrayList<>();
    private final double tilt,hop,tail,reach;
    private final V pivot=new V(0,7.45,-6.53);
    private RosebandKitGeometry(double tilt,double hop,double tail,double reach){
        this.tilt=tilt;this.hop=hop;this.tail=tail;this.reach=reach;
    }
    static List<Face> sample(double tilt,double hop,double tail,double reach){
        var rig=new RosebandKitGeometry(tilt,hop,tail,reach);rig.shape();return List.copyOf(rig.faces);
    }
    private V skull(V v){return v.sub(pivot).roll(tilt).add(pivot);}
    private V toWorld(V v){return new V(v.x*UNIT,v.y*UNIT,(v.z-4.15)*UNIT);}
    private void box(int color,String kind,double x,double y,double z,double w,double h,double d){
        box(color,kind,x,y,z,w,h,d,false,0);
    }
    private void box(int color,String kind,double x,double y,double z,double w,double h,double d,boolean head,double pitch){
        V[] corners=new V[8];
        for(int i=0;i<8;i++){
            var p=new V((i%2-.5)*w,(i/2%2-.5)*h,(i/4-.5)*d).pitch(pitch).add(new V(x,y,z));
            corners[i]=toWorld(head?skull(p):p);
        }
        int[][] quads={{0,2,3,1},{5,7,6,4},{4,6,2,0},{1,3,7,5},{2,6,7,3},{4,0,1,5}};
        for(int i=0;i<quads.length;i++){
            int[] q=quads[i];
            int u=16*(color%8),v=16*(color/8);
            int a=(int)Math.max(1,Math.round(i==2||i==3?d:w)),b=(int)Math.max(1,Math.round(i>=4?d:h));
            int du=color==1?1:Math.abs((int)(y*3+z))%(16-a);
            int dv=color==1?1:Math.abs((int)(x*4+z))%(16-b);
            if(color==1){a=7;b=5;}
            faces.add(new Face(corners[q[0]],corners[q[1]],corners[q[2]],corners[q[3]],u+du,v+dv,a,b,kind));
        }
    }
    private void lock(int s){
        var root=skull(new V(s*3.25,7.16,-7.33));
        double floor=.05+.34*hop,drop=root.y-floor;
        double bend=s*.83+.41*tilt;
        for(int j=0;j<6;j++){
            double q=(j+.5)/6;
            double len=drop/6;
            double x=root.x+bend*Math.sin(q*2.35)+s*.7*q;
            double z=root.z+q*(1.8+1.55*reach);
            double w=1.61-q*q*.53;
            int mat=j==1 || j==4?5:j==2?4:0;
            box(mat,"lock",x,root.y-q*drop,z,w,len+.044,1.44-.39*q);
            if(j==2 || j==3)box(4,"fringe",x+s*.54,root.y-q*drop-.16,z+.41,.66,len+.08,.78);
        }
        box(4,"drag",root.x+bend*.77+s*.7,.19+floor,root.z+2+1.58*reach,.82,.38,1.74+reach*.42);
    }
    private void shape(){
        box(0,"torso",0,5.42,.51,5.84,4.69,11.21);
        box(0,"back",0,7.23,.2,4.46,1.84,9.77);
        box(4,"breast",0,4.57,-3.66,5.22,3.68,3.48);
        box(0,"rump",0,5.5,4.28,5.2,4.54,5.1);
        for(int i=0;i<3;i++){
            double z=-2.05+2.84*i;
            box(2,"band",0,7.5,z,4.58,1.42,1.07);
            for(int s:new int[]{-1,1})box(2,"band",s*2.79,6.43-i*.12,z+.22,.4,2.48+i*.17,1.13);
        }
        box(4,"collar",0,6.13,-4.32,5.31,3.84,2.92);
        box(0,"head",0,7.52,-6.5,6.1,5.05,5.48,true,0);
        box(4,"muzzle",0,6.44,-9.32,3.81,2.32,2.31,true,0);
        box(3,"nose",0,7.01,-10.51,1.44,.82,.61,true,0);
        for(int s:new int[]{-1,1}){
            box(1,"eye",s*1.98,8.16,-9.22,1.23,1.7,.45,true,0);
            box(4,"tuft",s*2.87,6.67,-7.02,1.24,2.33,3.28,true,0);
            box(0,"ear",s*1.88,10.64,-6.23,2.11,2.34,1.93,true,-.08);
            box(2,"ear",s*2.06,10.76,-7.18,1.04,1.83,.27,true,-.08);
            box(4,"ear",s*2.39,12.13,-6.05,1.27,1.41,1.48,true,-.08);
            box(4,"ear",s*2.62,12.91,-5.95,.76,.93,.89,true,-.08);
            box(4,"ear",s*2.99,10.63,-5.9,.57,1.05,1.24,true,.15);
            lock(s);
            for(int n=0;n<2;n++){
                int sign=n==0?1:-1;
                double z=n==0?-3.1:4.24;
                double rise=hop*(n==0?.94:.71);
                box(0,"leg",s*1.9,3.31,z,1.91,3.56,n==0?2.08:2.96,false,-sign*.19*hop);
                box(4,"ankle",s*1.92,1.61+rise*.48,z-sign*hop*.36,1.39,2.18-rise*.5,1.55,false,-sign*.43*hop);
                box(6,"paw",s*1.92,.53+rise,z-.33-sign*hop*.59,1.63,1.06,2.18);
            }
        }
        double swing=tail*1.27;
        box(0,"root",.14,5.65,7.02,2.85,2.73,3.27,false,-.19);
        box(4,"tail",.96+swing*.26,6.27,9.48,3.93,3.86,3.97,false,-.23);
        box(0,"tail",1.83+swing*.6,6.87,12.41,5.15,4.77,4.28,false,-.09);
        box(4,"brush",2.68+swing*.81,8.14,13.28,3.26,2.72,4.5,false,.13);
        box(4,"brush",2.32+swing*.74,5.42,13.83,3.58,2.4,4.74,false,-.15);
        box(2,"tail",2.16+swing*.72,6.91,13.1,5.25,4.89,1.46,false,-.11);
        box(4,"tail",2.62+swing*.9,6.73,15.14,4.19,4.02,3.23,false,.17);
        box(4,"tip",3.14+swing,6.34,17.09,2.61,2.68,2.36,false,.22);
        box(0,"tip",3.52+swing,5.96,18.35,1.36,1.44,1.54,false,.26);
    }
}
