package cn.miststar;

import java.util.*;

/** MC cuboids, Y up and +Z forward. The closed waist never grows a pelvis or legs. */
final class PairedArmRig {
    static final double UNIT=.049;
    record V(double x,double y,double z){
        V add(V q){return new V(x+q.x,y+q.y,z+q.z);}
        V sub(V q){return new V(x-q.x,y-q.y,z-q.z);}
        V mul(double k){return new V(x*k,y*k,z*k);}
        double dot(V q){return x*q.x+y*q.y+z*q.z;}
        V cross(V q){return new V(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        double len(){return Math.sqrt(dot(this));}
        V unit(){return mul(1/Math.max(1e-8,len()));}
    }
    record Face(V a,V b,V c,V d,V normal,int u,int v,int w,int h){}
    record Grip(V shoulder,V elbow,V wrist,boolean anchored){}
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final int[][] SIDES={{0,2,3,1},{1,3,7,5},{5,7,6,4},{4,6,2,0},{4,0,1,5},{2,6,7,3}};
    final List<Face> faces=new ArrayList<>();
    final List<Grip> grips=new ArrayList<>();
    private void solid(int tile,V a,V b,V c,V d) {
        V[] points={a,a.add(b),a.add(c),a.add(b).add(c),a.add(d),a.add(d).add(b),a.add(d).add(c),a.add(d).add(b).add(c)};
        for(int[] side:SIDES) {
            V p=points[side[0]],up=points[side[1]].sub(p),right=points[side[3]].sub(p);
            V n=up.cross(right).unit();
            if(n.dot(p.sub(a.add(b.add(c).add(d).mul(.5))))<0)n=n.mul(-1);
            int w=Math.clamp(Math.round(right.len()*30),1,15),h=Math.clamp(Math.round(up.len()*30),1,15);
            faces.add(new Face(p,points[side[1]],points[side[2]],points[side[3]],n,16*(tile%4),16*(tile/4),w,h));
        }
    }
    private void box(int m,double x,double y,double z,double w,double h,double d){
        solid(m,new V(x-w*.5,y,z-d*.5),X.mul(w),Y.mul(h),Z.mul(d));
    }
    private void arm(int m,V a,V b,double radius){
        V delta=b.sub(a),side=X.cross(delta).unit(),up=side.cross(delta).unit();
        solid(m,a.sub(side.add(up).mul(radius*.5)).sub(delta.mul(.018)),side.mul(radius),up.mul(radius),delta.mul(1.036));
    }
    static double dip(double f){return .047*Math.sin(f*Math.PI);}
    static PairedArmRig sample(int step){
        var model=new PairedArmRig();
        model.draw(step);
        return model;
    }
    // -3 knuckle support, -2 warning, -1 hanging, 0..10 continuous handoff.
    private void draw(int step){
        double t=Math.max(0,step)*.1;
        boolean ground=step==-3,alert=step==-2;
        double y=ground?.093:.05-dip(t);
        double z=.025*Math.sin(t*2*Math.PI);
        box(0,0,y+.115,z,.252,.29,.192);
        box(1,0,y+.061,z,.185,.135,.157);
        box(2,0,y,z,.133,.087,.118);
        box(3,0,y+.037,z+.071,.094,.058,.047);
        box(2,0,y+.237,z+.089,.151,.156,.055);
        box(4,0,y+.378,z+.041,.231,.16,.164);
        box(0,0,y+.526,z+.018,.174,.027,.119);
        box(5,0,y+.387,z+.137,.139,.067,.071);
        box(6,0,y+.429,z+.173,.069,.026,.017);
        box(6,0,y+.399,z+.174,.095,alert?.031:.009,.007);
        for(int side:new int[]{-1,1}){
            box(1,.121*side,y+.404,z+.008,.042,.081,.059);
            box(7,.122*side,y+.422,z+.041,.037,.047,.016);
            box(6,.058*side,y+.457,z+.123,.054,.045,.025);
            box(8,.06*side,y+.462,z+.138,.025,.03,.009);
            box(2,.063*side,y+.504,z+.119,.081,.022,.031);
            box(0,.09*side,y+.095,z-.012,.059,.096,.11);
            box(3,.091*side,y+.338,z-.082,.091,.083,.079);
            box(9,.081*side,y+.188,z+.069,.035,.089,.072);
            V shoulder=new V(side*.103,y+.345,z);
            boolean anchored=!ground;
            double p=.211*side,h=.871,r=.042;
            if(ground){p=.222*side;h=.059;r=.115;}
            else if(alert && side==1){p=.139;h=.628;r=.301;anchored=false;}
            else if(step>=0){
                double f=side<0?t:1-t;
                double reach=Math.clamp((f-.50)/.37,0,1);
                anchored=reach==0;
                r=side*(.706*f-.008)*(1-reach)+.04*reach;
                h-=.202*Math.sin(reach*Math.PI);
                p+=.019*side*Math.sin(reach*Math.PI);
            }
            V wrist=new V(p,h,r);
            V axis=wrist.sub(shoulder);
            V unit=axis.unit();
            V outward=new V(side*.70,-.08,-.70);
            V normal=outward.sub(unit.mul(unit.dot(outward))).unit();
            double upper=7.21*UNIT,lower=7.48*UNIT;
            double a=(upper*upper-lower*lower+axis.dot(axis))/(2*axis.len());
            V elbow=shoulder.add(unit.mul(a)).add(normal.mul(Math.sqrt(Math.max(0,upper*upper-a*a))));
            grips.add(new Grip(shoulder,elbow,wrist,anchored));
            arm(0,shoulder,elbow,.125);
            arm(1,elbow,wrist,.098);
            box(0,elbow.x,elbow.y-.056,elbow.z,.112,.111,.106);
            box(3,p,h-.047,r,.112,.093,.093);
            for(int j=-1;j<=1;j++){
                double top=ground?0:alert && !anchored?h-.025:h+.027;
                box(5,p+.032*j,top,r+.036,.029,ground?.06:.034,.051);
                box(6,p+.032*j,top+.006,r+.063,.026,.019,.012);
            }
            box(5,p-.061*side,h-.018,r+.016,.036,.044,.045);
        }
    }
}
